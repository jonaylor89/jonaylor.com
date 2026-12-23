package com.theglobe.core.datastore

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.theglobe.core.model.ServiceSecrets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface SecretVault {
    suspend fun getSecrets(instanceId: String): ServiceSecrets
    suspend fun putSecrets(instanceId: String, secrets: ServiceSecrets)
    suspend fun removeSecrets(instanceId: String)
    suspend fun getAllSecrets(): Map<String, ServiceSecrets>
    suspend fun replaceAllSecrets(map: Map<String, ServiceSecrets>)
}

class InMemorySecretVault : SecretVault {
    private val mutex = Mutex()
    private val map = linkedMapOf<String, ServiceSecrets>()

    override suspend fun getSecrets(instanceId: String): ServiceSecrets = mutex.withLock {
        map[instanceId] ?: ServiceSecrets()
    }

    override suspend fun putSecrets(instanceId: String, secrets: ServiceSecrets) = mutex.withLock {
        map[instanceId] = secrets
    }

    override suspend fun removeSecrets(instanceId: String) = mutex.withLock {
        map.remove(instanceId)
        Unit
    }

    override suspend fun getAllSecrets(): Map<String, ServiceSecrets> = mutex.withLock {
        map.toMap()
    }

    override suspend fun replaceAllSecrets(map: Map<String, ServiceSecrets>) = mutex.withLock {
        this.map.clear()
        this.map.putAll(map)
    }
}

/**
 * Hardware-backed Android Keystore AES-256-GCM vault for storing service API keys,
 * proxy credentials, custom headers, and mTLS passphrases.
 *
 * All disk & cryptographic operations run strictly on [Dispatchers.IO] to keep
 * StrictMode completely clean.
 */
class AndroidKeystoreSecretVault(
    context: Context,
    private val json: Json = VaultJson,
) : SecretVault {
    private val vaultFile = File(context.filesDir, "globe_secrets.enc")
    private val mutex = Mutex()
    private var cached: MutableMap<String, ServiceSecrets>? = null

    override suspend fun getSecrets(instanceId: String): ServiceSecrets = mutex.withLock {
        loadOrInitLocked()[instanceId] ?: ServiceSecrets()
    }

    override suspend fun putSecrets(instanceId: String, secrets: ServiceSecrets) = mutex.withLock {
        val current = loadOrInitLocked()
        current[instanceId] = secrets
        persistLocked(current)
    }

    override suspend fun removeSecrets(instanceId: String) = mutex.withLock {
        val current = loadOrInitLocked()
        if (current.remove(instanceId) != null) {
            persistLocked(current)
        }
    }

    override suspend fun getAllSecrets(): Map<String, ServiceSecrets> = mutex.withLock {
        loadOrInitLocked().toMap()
    }

    override suspend fun replaceAllSecrets(map: Map<String, ServiceSecrets>) = mutex.withLock {
        val next = LinkedHashMap(map)
        cached = next
        persistLocked(next)
    }

    private suspend fun loadOrInitLocked(): MutableMap<String, ServiceSecrets> {
        cached?.let { return it }
        val loaded = withContext(Dispatchers.IO) {
            if (!vaultFile.exists()) {
                linkedMapOf()
            } else {
                runCatching {
                    val raw = vaultFile.readText(Charsets.UTF_8)
                    val parts = raw.split(':')
                    require(parts.size == 2) { "Corrupt vault envelope" }
                    val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                    val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
                    val cipher = Cipher.getInstance(TRANSFORMATION)
                    cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
                    val plaintext = String(cipher.doFinal(ciphertext), Charsets.UTF_8)
                    json.decodeFromString<Map<String, ServiceSecrets>>(plaintext).toMutableMap()
                }.getOrElse {
                    linkedMapOf()
                }
            }
        }
        cached = loaded
        return loaded
    }

    private suspend fun persistLocked(data: Map<String, ServiceSecrets>) = withContext(Dispatchers.IO) {
        val plaintext = json.encodeToString(data).toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)
        val encoded = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        val tmp = File(vaultFile.parentFile, "${vaultFile.name}.tmp")
        tmp.writeText(encoded, Charsets.UTF_8)
        if (!tmp.renameTo(vaultFile)) {
            vaultFile.writeText(encoded, Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "theglobe_master_secrets_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        val VaultJson = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            coerceInputValues = true
        }
    }
}

/**
 * Pure JVM password-based AES-256-GCM encryption for portable backup/restore exports.
 */
object BackupCrypto {
    private const val PBKDF2_ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12

    fun encrypt(
        payloadJson: String,
        passphrase: String,
        exportedAtEpochMs: Long = System.currentTimeMillis(),
    ): com.theglobe.core.model.EncryptedBackupEnvelope {
        require(passphrase.length >= 6) { "Passphrase must be at least 6 characters." }
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(payloadJson.toByteArray(Charsets.UTF_8))
        return com.theglobe.core.model.EncryptedBackupEnvelope(
            formatVersion = 1,
            exportedAtEpochMs = exportedAtEpochMs,
            saltBase64 = java.util.Base64.getEncoder().encodeToString(salt),
            ivBase64 = java.util.Base64.getEncoder().encodeToString(iv),
            ciphertextBase64 = java.util.Base64.getEncoder().encodeToString(ciphertext),
        )
    }

    fun decrypt(
        envelope: com.theglobe.core.model.EncryptedBackupEnvelope,
        passphrase: String,
    ): String {
        val salt = java.util.Base64.getDecoder().decode(envelope.saltBase64)
        val iv = java.util.Base64.getDecoder().decode(envelope.ivBase64)
        val ciphertext = java.util.Base64.getDecoder().decode(envelope.ciphertextBase64)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plaintext = cipher.doFinal(ciphertext)
        return String(plaintext, Charsets.UTF_8)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKey {
        val spec = javax.crypto.spec.PBEKeySpec(passphrase.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
        val factory = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val raw = factory.generateSecret(spec).encoded
        return javax.crypto.spec.SecretKeySpec(raw, "AES")
    }
}
