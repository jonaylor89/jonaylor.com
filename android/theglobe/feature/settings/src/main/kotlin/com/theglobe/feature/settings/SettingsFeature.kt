package com.theglobe.feature.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.theglobe.core.designsystem.GlobeCard
import com.theglobe.core.designsystem.GlobeColors
import com.theglobe.core.designsystem.ServiceBadge
import com.theglobe.core.designsystem.StatusPill
import com.theglobe.core.domain.GlobeRepository
import com.theglobe.core.model.AppSettings
import com.theglobe.core.model.ConnectionTestResult
import com.theglobe.core.model.NotificationPreferences
import com.theglobe.core.model.ServiceHealthStatus
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceSecrets
import com.theglobe.core.model.ServiceType
import com.theglobe.core.model.ThemeMode
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.androidx.compose.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

data class EditingInstanceDraft(
    val instance: ServiceInstance,
    val apiKey: String = "",
    val useBasicAuth: Boolean = false,
    val basicUser: String = "",
    val basicPass: String = "",
    val headerKey: String = "",
    val headerVal: String = "",
    val isTesting: Boolean = false,
    val testResult: ConnectionTestResult? = null,
)

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val instances: ImmutableList<ServiceInstance> = persistentListOf(),
    val editingDraft: EditingInstanceDraft? = null,
    val pendingBackupJson: String? = null,
    val banner: String? = null,
)

class SettingsViewModel(private val repository: GlobeRepository) : ViewModel() {
    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(repository.settingsFlow, repository.settingsStore.instancesFlow) { s, inst ->
                _state.value.copy(settings = s, instances = inst.toImmutableList())
            }.collect { _state.value = it }
        }
    }

    fun setTheme(mode: ThemeMode) { viewModelScope.launch { repository.settingsStore.setThemeMode(mode) } }
    fun setDynamicColor(v: Boolean) { viewModelScope.launch { repository.settingsStore.setDynamicColor(v) } }
    fun setBiometric(v: Boolean) { viewModelScope.launch { repository.settingsStore.setBiometricLock(v) } }
    fun toggleServiceDisabled(type: ServiceType, enabled: Boolean) {
        viewModelScope.launch { repository.settingsStore.toggleServiceDisabled(type, disabled = !enabled) }
    }
    fun updateNotifications(transform: (NotificationPreferences) -> NotificationPreferences) {
        viewModelScope.launch { repository.settingsStore.updateNotifications(transform(_state.value.settings.notifications)) }
    }
    fun removeInstance(id: String) { viewModelScope.launch { repository.deleteInstance(id) } }

    fun startEditInstance(inst: ServiceInstance) {
        viewModelScope.launch {
            val sec = repository.getSecretsForInstance(inst.id)
            val firstHeader = sec.customHeaders.entries.firstOrNull()
            _state.update {
                it.copy(
                    editingDraft = EditingInstanceDraft(
                        instance = inst,
                        apiKey = sec.apiKey,
                        useBasicAuth = inst.useBasicAuth,
                        basicUser = inst.basicAuthUsername.ifBlank { sec.username },
                        basicPass = sec.basicAuthPassword.ifBlank { sec.password },
                        headerKey = firstHeader?.key.orEmpty(),
                        headerVal = firstHeader?.value.orEmpty(),
                    ),
                )
            }
        }
    }

    fun updateDraft(transform: (EditingInstanceDraft) -> EditingInstanceDraft) {
        _state.update { it.copy(editingDraft = it.editingDraft?.let(transform)) }
    }

    fun dismissEdit() = _state.update { it.copy(editingDraft = null) }

    fun testEditingDraft() {
        val draft = _state.value.editingDraft ?: return
        viewModelScope.launch {
            _state.update { it.copy(editingDraft = draft.copy(isTesting = true, testResult = null)) }
            val result = repository.testConnection(draft.instance, draft.toSecrets())
            _state.update {
                it.copy(
                    editingDraft = it.editingDraft?.copy(
                        isTesting = false,
                        testResult = result,
                        instance = if (result.success) {
                            it.editingDraft.instance.copy(
                                detectedVersion = result.detectedVersion.ifBlank { it.editingDraft.instance.detectedVersion },
                                healthStatus = ServiceHealthStatus.HEALTHY,
                                activeRoute = result.routeUsed,
                            )
                        } else {
                            it.editingDraft.instance
                        },
                    ),
                )
            }
        }
    }

    fun saveEditingDraft() {
        val draft = _state.value.editingDraft ?: return
        viewModelScope.launch {
            val updatedInst = draft.instance.copy(
                useBasicAuth = draft.useBasicAuth,
                basicAuthUsername = draft.basicUser.trim(),
                customHeaderKeys = listOfNotNull(draft.headerKey.trim().takeIf { it.isNotBlank() }),
            )
            repository.saveInstance(updatedInst, draft.toSecrets())
            _state.update { it.copy(editingDraft = null, banner = "Saved ${updatedInst.name}") }
        }
    }

    fun prepareEncryptedExport(passphrase: String, onReady: (String) -> Unit) {
        viewModelScope.launch {
            runCatching { repository.settingsStore.exportEncryptedBackup(passphrase) }
                .onSuccess { json ->
                    _state.update { it.copy(pendingBackupJson = json) }
                    onReady(json)
                }
                .onFailure { e -> _state.update { it.copy(banner = e.message ?: "Export failed") } }
        }
    }

    fun markExportSaved(msg: String) = _state.update { it.copy(pendingBackupJson = null, banner = msg) }

    fun importBackup(json: String, passphrase: String) {
        viewModelScope.launch {
            repository.settingsStore.importEncryptedBackup(json, passphrase)
                .onSuccess { count -> _state.update { it.copy(banner = "Restored settings & $count instances") } }
                .onFailure { _state.update { it.copy(banner = "Restore failed: check passphrase or file") } }
        }
    }

    private fun EditingInstanceDraft.toSecrets(): ServiceSecrets = ServiceSecrets(
        apiKey = apiKey.trim(),
        username = basicUser.trim(),
        password = basicPass,
        basicAuthPassword = basicPass,
        customHeaders = if (headerKey.isNotBlank()) mapOf(headerKey.trim() to headerVal.trim()) else emptyMap(),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsRoute(
    onOpenAddInstance: () -> Unit,
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showExportDialog by remember { mutableStateOf(false) }
    var importedFileText by remember { mutableStateOf<String?>(null) }

    val saveFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        val payload = state.pendingBackupJson
        if (uri != null && payload != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                viewModel.markExportSaved("Encrypted backup saved to file")
            }.onFailure {
                viewModel.markExportSaved("Failed to write backup file")
            }
        }
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.onSuccess { text ->
                if (!text.isNullOrBlank()) importedFileText = text
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Settings", fontWeight = FontWeight.Bold) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.banner?.let { b ->
                item(key = "banner") {
                    GlobeCard(accentBorder = GlobeColors.Success) {
                        Text(b, style = MaterialTheme.typography.labelLarge, color = GlobeColors.Success)
                    }
                }
            }

            // Appearance
            item(key = "appearance") {
                GlobeCard {
                    Text("Appearance", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ThemeMode.entries, key = { it.name }) { mode ->
                            FilterChip(
                                selected = state.settings.themeMode == mode,
                                onClick = { viewModel.setTheme(mode) },
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dynamic Color (Material You)", style = MaterialTheme.typography.bodyMedium)
                            Text("Match system wallpaper accent palette", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = state.settings.dynamicColor, onCheckedChange = viewModel::setDynamicColor)
                    }
                }
            }

            // Instances (Add / Edit in-place / Delete)
            item(key = "instances") {
                GlobeCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Connected Services (${state.instances.size})", style = MaterialTheme.typography.titleMedium)
                        OutlinedButton(onClick = onOpenAddInstance) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    state.instances.forEach { inst ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    ServiceBadge(inst.type, label = inst.name)
                                    if (inst.detectedVersion.isNotBlank()) {
                                        StatusPill("v${inst.detectedVersion}", GlobeColors.Success)
                                    }
                                }
                                Text(
                                    inst.lanUrl.ifBlank { inst.remoteUrl },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row {
                                IconButton(onClick = { viewModel.startEditInstance(inst) }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Edit ${inst.name}")
                                }
                                IconButton(onClick = { viewModel.removeInstance(inst.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete ${inst.name}")
                                }
                            }
                        }
                    }
                }
            }

            // Security & Encrypted File Backup/Restore
            item(key = "security") {
                GlobeCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = GlobeColors.GoldPrimary, modifier = Modifier.size(18.dp))
                        Text("Security & Encrypted Backup", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Biometric App Lock", style = MaterialTheme.typography.bodyMedium)
                            Text("Require fingerprint or device PIN to open The Globe", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = state.settings.biometricLockEnabled, onCheckedChange = viewModel::setBiometric)
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { showExportDialog = true }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export File")
                        }
                        OutlinedButton(
                            onClick = { openFileLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore File")
                        }
                    }
                }
            }

            // Notifications
            item(key = "notifications") {
                val n = state.settings.notifications
                GlobeCard {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.Notifications, contentDescription = null, tint = GlobeColors.CyanSecondary, modifier = Modifier.size(18.dp))
                        Text("WorkManager Notifications", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    ToggleRow("Enable Local Alerts", n.enabled) { v -> viewModel.updateNotifications { it.copy(enabled = v) } }
                    ToggleRow("Release Grabbed", n.onGrabbed) { v -> viewModel.updateNotifications { it.copy(onGrabbed = v) } }
                    ToggleRow("Download Imported", n.onImported) { v -> viewModel.updateNotifications { it.copy(onImported = v) } }
                    ToggleRow("Failed Download", n.onFailedDownload) { v -> viewModel.updateNotifications { it.copy(onFailedDownload = v) } }
                    ToggleRow("Health Warnings", n.onHealthIssue) { v -> viewModel.updateNotifications { it.copy(onHealthIssue = v) } }
                    ToggleRow("New Seerr Request", n.onNewRequest) { v -> viewModel.updateNotifications { it.copy(onNewRequest = v) } }
                }
            }

            // Module toggles
            item(key = "modules") {
                GlobeCard {
                    Text("Enabled Service Modules", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    ServiceType.entries.forEach { type ->
                        val enabled = type !in state.settings.disabledServices
                        ToggleRow(type.displayName, enabled) { v -> viewModel.toggleServiceDisabled(type, v) }
                    }
                }
            }
        }
    }

    // Edit Instance Dialog
    state.editingDraft?.let { draft ->
        EditInstanceDialog(
            draft = draft,
            onUpdate = viewModel::updateDraft,
            onTest = viewModel::testEditingDraft,
            onSave = viewModel::saveEditingDraft,
            onDismiss = viewModel::dismissEdit,
        )
    }

    // Export Passphrase Dialog -> Android SAF Save File
    if (showExportDialog) {
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Export Encrypted Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Encrypted with PBKDF2-SHA256 + AES-256-GCM before saving to disk.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("Passphrase (min 6 chars)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = pass.length >= 6,
                    onClick = {
                        showExportDialog = false
                        viewModel.prepareEncryptedExport(pass) {
                            saveFileLauncher.launch("theglobe-backup.json")
                        }
                    },
                ) { Text("Choose Location") }
            },
            dismissButton = { TextButton(onClick = { showExportDialog = false }) { Text("Cancel") } },
        )
    }

    // Restore Passphrase Dialog after SAF File Picker
    importedFileText?.let { rawJson ->
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { importedFileText = null },
            title = { Text("Decrypt & Restore Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter the passphrase used to encrypt this backup file.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("Passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = pass.length >= 6,
                    onClick = {
                        viewModel.importBackup(rawJson, pass)
                        importedFileText = null
                    },
                ) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { importedFileText = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun EditInstanceDialog(
    draft: EditingInstanceDraft,
    onUpdate: ((EditingInstanceDraft) -> EditingInstanceDraft) -> Unit,
    onTest: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit ${draft.instance.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draft.instance.name,
                    onValueChange = { v -> onUpdate { it.copy(instance = it.instance.copy(name = v)) } },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.instance.lanUrl,
                    onValueChange = { v -> onUpdate { it.copy(instance = it.instance.copy(lanUrl = v), testResult = null) } },
                    label = { Text("Primary / Tailscale URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.instance.remoteUrl,
                    onValueChange = { v -> onUpdate { it.copy(instance = it.instance.copy(remoteUrl = v), testResult = null) } },
                    label = { Text("Fallback URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = draft.apiKey,
                    onValueChange = { v -> onUpdate { it.copy(apiKey = v, testResult = null) } },
                    label = { Text("API Key / Token") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ToggleRow("Enabled", draft.instance.enabled) { v ->
                    onUpdate { it.copy(instance = it.instance.copy(enabled = v)) }
                }
                ToggleRow("HTTP Basic Auth", draft.useBasicAuth) { v ->
                    onUpdate { it.copy(useBasicAuth = v) }
                }
                if (draft.useBasicAuth) {
                    OutlinedTextField(
                        value = draft.basicUser,
                        onValueChange = { v -> onUpdate { it.copy(basicUser = v) } },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = draft.basicPass,
                        onValueChange = { v -> onUpdate { it.copy(basicPass = v) } },
                        label = { Text("Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = draft.headerKey,
                        onValueChange = { v -> onUpdate { it.copy(headerKey = v) } },
                        label = { Text("Header Key") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = draft.headerVal,
                        onValueChange = { v -> onUpdate { it.copy(headerVal = v) } },
                        label = { Text("Header Value") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                draft.testResult?.let { r ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            if (r.success) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (r.success) GlobeColors.Success else GlobeColors.Error,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = if (r.success) "OK · v${r.detectedVersion} (${r.latencyMs}ms)" else r.error?.userMessage ?: "Failed",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (r.success) GlobeColors.Success else GlobeColors.Error,
                        )
                    }
                }
                OutlinedButton(onClick = onTest, enabled = !draft.isTesting, modifier = Modifier.fillMaxWidth()) {
                    if (draft.isTesting) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Test Connection")
                }
            }
        },
        confirmButton = { Button(onClick = onSave) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

val settingsModule = module {
    viewModel { SettingsViewModel(get()) }
}
