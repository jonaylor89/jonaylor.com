package com.theglobe.core.datastore

import com.theglobe.core.model.AppSettings
import com.theglobe.core.model.BackupPayload
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceSecrets
import com.theglobe.core.model.ServiceType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class BackupCryptoTest {
    private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    @Test
    fun `encrypt and decrypt round-trips backup payload with secrets`() {
        val payload = BackupPayload(
            settings = AppSettings(biometricLockEnabled = true),
            instances = listOf(
                ServiceInstance(
                    id = "sonarr-1",
                    name = "Sonarr 4K",
                    type = ServiceType.SONARR,
                    lanUrl = "http://192.168.1.50:8989",
                    remoteUrl = "http://media.tailnet.ts.net:8989",
                ),
            ),
            secretsByInstanceId = mapOf(
                "sonarr-1" to ServiceSecrets(
                    apiKey = "super-secret-api-key-999",
                    customHeaders = mapOf("X-Tailscale-Tag" to "media"),
                ),
            ),
        )
        val raw = json.encodeToString(payload)
        val envelope = BackupCrypto.encrypt(raw, "shakespeare-1599", exportedAtEpochMs = 1_700_000_000_000L)

        assertNotEquals(raw, envelope.ciphertextBase64)
        val decrypted = BackupCrypto.decrypt(envelope, "shakespeare-1599")
        val restored = json.decodeFromString<BackupPayload>(decrypted)
        assertEquals(payload, restored)
    }

    @Test
    fun `wrong passphrase fails AES-GCM authentication`() {
        val envelope = BackupCrypto.encrypt("{\"ok\":true}", "correct-horse")
        assertThrows(Exception::class.java) {
            BackupCrypto.decrypt(envelope, "wrong-battery")
        }
    }
}
