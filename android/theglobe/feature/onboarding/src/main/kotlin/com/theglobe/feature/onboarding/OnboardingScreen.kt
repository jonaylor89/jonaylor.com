package com.theglobe.feature.onboarding

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Wifi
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.theglobe.core.model.ConnectionTestResult
import com.theglobe.core.model.ServiceHealthStatus
import com.theglobe.core.model.ServiceInstance
import com.theglobe.core.model.ServiceSecrets
import com.theglobe.core.model.ServiceType
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import java.util.UUID

data class OnboardingUiState(
    val selectedType: ServiceType = ServiceType.SONARR,
    val name: String = "Sonarr",
    val lanUrl: String = "",
    val remoteUrl: String = "",
    val apiKey: String = "",
    val lanSsids: String = "",
    val showAdvanced: Boolean = false,
    val useBasicAuth: Boolean = false,
    val basicAuthUser: String = "",
    val basicAuthPass: String = "",
    val customHeaderKey: String = "",
    val customHeaderValue: String = "",
    val isTesting: Boolean = false,
    val testResult: ConnectionTestResult? = null,
    val configuredInstances: ImmutableList<ServiceInstance> = persistentListOf(),
)

class OnboardingViewModel(
    private val repository: GlobeRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.settingsStore.instancesFlow.collect { list ->
                _state.update { it.copy(configuredInstances = list.toImmutableList()) }
            }
        }
    }

    fun selectType(type: ServiceType) {
        _state.update {
            it.copy(
                selectedType = type,
                name = type.displayName,
                testResult = null,
            )
        }
    }

    fun updateName(v: String) = _state.update { it.copy(name = v) }
    fun updateLanUrl(v: String) = _state.update { it.copy(lanUrl = v, testResult = null) }
    fun updateRemoteUrl(v: String) = _state.update { it.copy(remoteUrl = v, testResult = null) }
    fun updateApiKey(v: String) = _state.update { it.copy(apiKey = v, testResult = null) }
    fun updateLanSsids(v: String) = _state.update { it.copy(lanSsids = v) }
    fun toggleAdvanced() = _state.update { it.copy(showAdvanced = !it.showAdvanced) }
    fun updateUseBasicAuth(v: Boolean) = _state.update { it.copy(useBasicAuth = v) }
    fun updateBasicUser(v: String) = _state.update { it.copy(basicAuthUser = v) }
    fun updateBasicPass(v: String) = _state.update { it.copy(basicAuthPass = v) }
    fun updateCustomHeaderKey(v: String) = _state.update { it.copy(customHeaderKey = v) }
    fun updateCustomHeaderValue(v: String) = _state.update { it.copy(customHeaderValue = v) }

    fun testConnection() {
        val s = _state.value
        val candidate = buildInstance(s)
        val secrets = buildSecrets(s)
        viewModelScope.launch {
            _state.update { it.copy(isTesting = true, testResult = null) }
            val result = repository.testConnection(candidate, secrets)
            _state.update { it.copy(isTesting = false, testResult = result) }
        }
    }

    fun saveInstance() {
        val s = _state.value
        if (s.lanUrl.isBlank() && s.remoteUrl.isBlank()) return
        val instance = buildInstance(s).copy(
            detectedVersion = s.testResult?.detectedVersion.orEmpty(),
            healthStatus = if (s.testResult?.success == true) ServiceHealthStatus.HEALTHY else ServiceHealthStatus.UNKNOWN,
            sortOrder = s.configuredInstances.size,
        )
        val secrets = buildSecrets(s)
        viewModelScope.launch {
            repository.saveInstance(instance, secrets)
            _state.update {
                it.copy(
                    apiKey = "",
                    testResult = null,
                )
            }
        }
    }

    fun removeInstance(id: String) {
        viewModelScope.launch { repository.deleteInstance(id) }
    }

    fun completeOnboarding(onDone: () -> Unit) {
        viewModelScope.launch {
            repository.settingsStore.setOnboardingCompleted(true)
            onDone()
        }
    }

    private fun buildInstance(s: OnboardingUiState): ServiceInstance = ServiceInstance(
        id = "${s.selectedType.name.lowercase()}-${UUID.randomUUID().toString().take(6)}",
        name = s.name.trim().ifBlank { s.selectedType.displayName },
        type = s.selectedType,
        lanUrl = s.lanUrl.trim(),
        remoteUrl = s.remoteUrl.trim(),
        lanSsids = s.lanSsids.split(",").map { it.trim() }.filter { it.isNotBlank() },
        useBasicAuth = s.useBasicAuth,
        basicAuthUsername = s.basicAuthUser.trim(),
        customHeaderKeys = listOfNotNull(s.customHeaderKey.trim().takeIf { it.isNotBlank() }),
    )

    private fun buildSecrets(s: OnboardingUiState): ServiceSecrets = ServiceSecrets(
        apiKey = s.apiKey.trim(),
        username = s.basicAuthUser.trim(),
        password = s.basicAuthPass,
        basicAuthPassword = s.basicAuthPass,
        customHeaders = if (s.customHeaderKey.isNotBlank()) {
            mapOf(s.customHeaderKey.trim() to s.customHeaderValue.trim())
        } else {
            emptyMap()
        },
    )
}

@Composable
fun OnboardingRoute(
    onComplete: () -> Unit,
    viewModel: OnboardingViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    OnboardingScreen(
        state = state,
        onSelectType = viewModel::selectType,
        onNameChange = viewModel::updateName,
        onLanUrlChange = viewModel::updateLanUrl,
        onRemoteUrlChange = viewModel::updateRemoteUrl,
        onApiKeyChange = viewModel::updateApiKey,
        onLanSsidsChange = viewModel::updateLanSsids,
        onToggleAdvanced = viewModel::toggleAdvanced,
        onUseBasicAuthChange = viewModel::updateUseBasicAuth,
        onBasicUserChange = viewModel::updateBasicUser,
        onBasicPassChange = viewModel::updateBasicPass,
        onCustomHeaderKeyChange = viewModel::updateCustomHeaderKey,
        onCustomHeaderValueChange = viewModel::updateCustomHeaderValue,
        onTestConnection = viewModel::testConnection,
        onSaveInstance = viewModel::saveInstance,
        onRemoveInstance = viewModel::removeInstance,
        onFinish = { viewModel.completeOnboarding(onComplete) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onSelectType: (ServiceType) -> Unit,
    onNameChange: (String) -> Unit,
    onLanUrlChange: (String) -> Unit,
    onRemoteUrlChange: (String) -> Unit,
    onApiKeyChange: (String) -> Unit,
    onLanSsidsChange: (String) -> Unit,
    onToggleAdvanced: () -> Unit,
    onUseBasicAuthChange: (Boolean) -> Unit,
    onBasicUserChange: (String) -> Unit,
    onBasicPassChange: (String) -> Unit,
    onCustomHeaderKeyChange: (String) -> Unit,
    onCustomHeaderValueChange: (String) -> Unit,
    onTestConnection: () -> Unit,
    onSaveInstance: () -> Unit,
    onRemoveInstance: (String) -> Unit,
    onFinish: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "hero") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = GlobeColors.GoldPrimary,
                        modifier = Modifier.size(38.dp),
                    )
                    Column {
                        Text("THE GLOBE", style = MaterialTheme.typography.labelSmall, color = GlobeColors.GoldPrimary)
                        Text("Connect Your Media Stack", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    }
                }
                Text(
                    "Direct, private control over your own servers. No cloud accounts, no telemetry — API keys are encrypted in Android Keystore.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "add-service") {
            GlobeCard {
                Text("Add a Service Instance", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Connect multiple instances per service (e.g. Radarr 4K + Radarr 1080p) with automatic LAN / Tailscale fallback.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ServiceType.entries, key = { it.name }) { type ->
                        FilterChip(
                            selected = state.selectedType == type,
                            onClick = { onSelectType(type) },
                            label = { Text(type.displayName) },
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    label = { Text("Instance Name (e.g. Radarr 4K)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.lanUrl,
                    onValueChange = onLanUrlChange,
                    label = { Text("Primary / Tailscale DNS URL") },
                    placeholder = { Text("http://server.tailnet.ts.net:${state.selectedType.defaultPort}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.remoteUrl,
                    onValueChange = onRemoteUrlChange,
                    label = { Text("Fallback / Direct IP URL (optional)") },
                    placeholder = { Text("http://100.x.y.z:${state.selectedType.defaultPort}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = state.apiKey,
                    onValueChange = onApiKeyChange,
                    label = { Text("API Key / Token") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(6.dp))
                TextButton(onClick = onToggleAdvanced, contentPadding = PaddingValues(0.dp)) {
                    Icon(
                        if (state.showAdvanced) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Reverse Proxy, Home SSID & Headers")
                }

                AnimatedVisibility(visible = state.showAdvanced) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = state.lanSsids,
                            onValueChange = onLanSsidsChange,
                            label = { Text("Home Wi-Fi SSIDs (comma-separated)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("HTTP Basic Auth", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = state.useBasicAuth, onCheckedChange = onUseBasicAuthChange)
                        }
                        if (state.useBasicAuth) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = state.basicAuthUser,
                                    onValueChange = onBasicUserChange,
                                    label = { Text("Username") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedTextField(
                                    value = state.basicAuthPass,
                                    onValueChange = onBasicPassChange,
                                    label = { Text("Password") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = state.customHeaderKey,
                                onValueChange = onCustomHeaderKeyChange,
                                label = { Text("Custom Header Key") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = state.customHeaderValue,
                                onValueChange = onCustomHeaderValueChange,
                                label = { Text("Header Value") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                state.testResult?.let { result ->
                    Spacer(Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (result.success) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (result.success) GlobeColors.Success else GlobeColors.Error,
                        )
                        Text(
                            text = if (result.success) {
                                "Connected via ${result.routeUsed.name} · ${result.appName} v${result.detectedVersion} (${result.latencyMs} ms)"
                            } else {
                                result.error?.userMessage ?: "Connection failed"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (result.success) GlobeColors.Success else GlobeColors.Error,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onTestConnection,
                        enabled = !state.isTesting,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (state.isTesting) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("Test")
                    }
                    Button(
                        onClick = onSaveInstance,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Instance")
                    }
                }
            }
        }

        if (state.configuredInstances.isNotEmpty()) {
            item(key = "configured-header") {
                Text("Configured Instances (${state.configuredInstances.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(state.configuredInstances, key = { it.id }) { inst ->
                GlobeCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                ServiceBadge(inst.type)
                                Text(inst.name, style = MaterialTheme.typography.titleSmall)
                                if (inst.detectedVersion.isNotBlank()) {
                                    StatusPill("v${inst.detectedVersion}", GlobeColors.Success)
                                }
                            }
                            Text(
                                inst.lanUrl.ifBlank { inst.remoteUrl },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { onRemoveInstance(inst.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove ${inst.name}")
                        }
                    }
                }
            }
            item(key = "enter-cta") {
                Button(onClick = onFinish, modifier = Modifier.fillMaxWidth()) {
                    Text("Continue to The Globe")
                }
            }
        }
    }
}

val onboardingModule = module {
    viewModel { OnboardingViewModel(get()) }
}
