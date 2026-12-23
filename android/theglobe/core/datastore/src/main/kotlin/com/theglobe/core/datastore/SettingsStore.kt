package com.theglobe.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.theglobe.core.model.AppSettings
import com.theglobe.core.model.BackupPayload
import com.theglobe.core.model.DashboardWidgetConfig
import com.theglobe.core.model.EncryptedBackupEnvelope
import com.theglobe.core.model.NotificationPreferences
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceType
import com.theglobe.core.model.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.globeDataStore: DataStore<Preferences> by preferencesDataStore(name = "theglobe_settings")

class SettingsStore(
    context: Context,
    private val secretVault: SecretVault,
    private val json: Json = DefaultJson,
) {
    private val dataStore = context.globeDataStore

    val settingsFlow: Flow<AppSettings> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_SETTINGS_JSON]
        if (raw.isNullOrBlank()) {
            AppSettings()
        } else {
            runCatching { json.decodeFromString<AppSettings>(raw) }.getOrElse { AppSettings() }
        }
    }

    val instancesFlow: Flow<List<ServiceInstance>> = dataStore.data.map { prefs ->
        val raw = prefs[KEY_INSTANCES_JSON]
        if (raw.isNullOrBlank()) {
            emptyList()
        } else {
            runCatching { json.decodeFromString<List<ServiceInstance>>(raw) }
                .getOrElse { emptyList() }
                .sortedBy { it.sortOrder }
        }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) = withContext(Dispatchers.IO) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_SETTINGS_JSON]?.let {
                runCatching { json.decodeFromString<AppSettings>(it) }.getOrNull()
            } ?: AppSettings()
            prefs[KEY_SETTINGS_JSON] = json.encodeToString(transform(current))
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) = updateSettings { it.copy(themeMode = mode) }
    suspend fun setDynamicColor(enabled: Boolean) = updateSettings { it.copy(dynamicColor = enabled) }
    suspend fun setBiometricLock(enabled: Boolean) = updateSettings { it.copy(biometricLockEnabled = enabled) }
    suspend fun setOnboardingCompleted(done: Boolean) = updateSettings { it.copy(onboardingCompleted = done) }
    suspend fun updateNotifications(prefs: NotificationPreferences) = updateSettings { it.copy(notifications = prefs) }
    suspend fun updateDashboardWidgets(widgets: List<DashboardWidgetConfig>) =
        updateSettings { it.copy(dashboardWidgets = widgets) }

    suspend fun toggleServiceDisabled(type: ServiceType, disabled: Boolean) = updateSettings { current ->
        val next = if (disabled) current.disabledServices + type else current.disabledServices - type
        current.copy(disabledServices = next)
    }

    suspend fun upsertInstance(instance: ServiceInstance) = withContext(Dispatchers.IO) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_INSTANCES_JSON]?.let {
                runCatching { json.decodeFromString<List<ServiceInstance>>(it) }.getOrNull()
            }?.toMutableList() ?: mutableListOf()
            val idx = current.indexOfFirst { it.id == instance.id }
            if (idx >= 0) current[idx] = instance else current.add(instance)
            prefs[KEY_INSTANCES_JSON] = json.encodeToString(current)
        }
    }

    suspend fun removeInstance(instanceId: String) = withContext(Dispatchers.IO) {
        dataStore.edit { prefs ->
            val current = prefs[KEY_INSTANCES_JSON]?.let {
                runCatching { json.decodeFromString<List<ServiceInstance>>(it) }.getOrNull()
            }?.filterNot { it.id == instanceId } ?: emptyList()
            prefs[KEY_INSTANCES_JSON] = json.encodeToString(current)
        }
        secretVault.removeSecrets(instanceId)
    }

    suspend fun replaceInstances(instances: List<ServiceInstance>) = withContext(Dispatchers.IO) {
        dataStore.edit { prefs ->
            prefs[KEY_INSTANCES_JSON] = json.encodeToString(instances)
        }
    }

    suspend fun exportEncryptedBackup(passphrase: String): String = withContext(Dispatchers.IO) {
        val payload = BackupPayload(
            settings = settingsFlow.first(),
            instances = instancesFlow.first(),
            secretsByInstanceId = secretVault.getAllSecrets(),
        )
        val envelope = BackupCrypto.encrypt(json.encodeToString(payload), passphrase)
        json.encodeToString(envelope)
    }

    suspend fun importEncryptedBackup(backupJson: String, passphrase: String): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                val envelope = json.decodeFromString<EncryptedBackupEnvelope>(backupJson)
                val decrypted = BackupCrypto.decrypt(envelope, passphrase)
                val payload = json.decodeFromString<BackupPayload>(decrypted)
                updateSettings { payload.settings }
                replaceInstances(payload.instances)
                secretVault.replaceAllSecrets(payload.secretsByInstanceId)
                payload.instances.size
            }
        }

    companion object {
        private val KEY_SETTINGS_JSON = stringPreferencesKey("settings_json")
        private val KEY_INSTANCES_JSON = stringPreferencesKey("instances_json")

        val DefaultJson = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            encodeDefaults = true
        }
    }
}
