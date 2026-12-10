package io.github.sparkcyf.voicesipagent.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.sparkcyf.voicesipagent.privileged.AudioMethod
import io.github.sparkcyf.voicesipagent.privileged.CallAccess
import io.github.sparkcyf.voicesipagent.privileged.ShizukuConnector

@Composable
internal fun GatewaySettingsScreen(
    rt: GatewayRuntime,
    roleMessage: String,
    back: () -> Unit,
    openAbout: () -> Unit,
    requestDialer: () -> Unit,
    restoreDialer: () -> Unit,
    chooseDialer: () -> Unit,
    cancelDialer: () -> Unit,
    requestPhoneAccess: () -> Unit,
    requestNotificationAccess: () -> Unit,
) {
    val settings by rt.settingsFlow.collectAsState()
    val health by rt.health.collectAsState()
    val context = LocalContext.current

    GatewaySubpage(R.string.gateway_settings_title, back) { pageModifier ->
        LazyColumn(
            modifier = pageModifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { PermissionsCard(health, requestPhoneAccess, requestNotificationAccess) }
            item { DiagnosticsCard(rt, settings, health, roleMessage, requestDialer) }
            item { SipSettingsCard(rt, settings, health.settingsPending) }
            item { CallMethodsCard(rt, settings, health, requestDialer, restoreDialer, chooseDialer, cancelDialer) }
            item {
                GroupCard(stringResource(R.string.gateway_general)) {
                    SettingsLink(stringResource(R.string.gateway_language), stringResource(R.string.gateway_language_detail)) {
                        context.openSettings(Settings.ACTION_APP_LOCALE_SETTINGS)
                    }
                    SettingsLink(stringResource(R.string.gateway_about), null, openAbout)
                }
            }
        }
    }
}

@Composable
internal fun GatewayAboutScreen(back: () -> Unit) {
    val context = LocalContext.current
    val version = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    GatewaySubpage(R.string.gateway_about, back) { pageModifier ->
        LazyColumn(
            modifier = pageModifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                GroupCard(stringResource(R.string.app_name)) {
                    SettingsContent {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Image(painterResource(R.drawable.free_sim_pbx_mark), null, Modifier.size(52.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(stringResource(R.string.gateway_version, version), style = MaterialTheme.typography.titleMedium)
                                Text(stringResource(R.string.gateway_about_detail), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        TextButton(onClick = { context.openUrl("https://github.com/gadmin2151/FreeSimPBX") }) {
                            Text(stringResource(R.string.gateway_source))
                        }
                    }
                }
            }
            item {
                GroupCard(stringResource(R.string.gateway_attribution)) {
                    SettingsContent {
                        Text(stringResource(R.string.gateway_attribution_detail))
                        Text(stringResource(R.string.gateway_license))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { context.openUrl("https://github.com/gadmin2151/FreeSimPBX/blob/main/LICENSE") }) {
                                Text(stringResource(R.string.gateway_license_link))
                            }
                            TextButton(onClick = { context.openUrl("https://github.com/gadmin2151/FreeSimPBX/blob/main/THIRD_PARTY_NOTICES.md") }) {
                                Text(stringResource(R.string.gateway_notices_link))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionsCard(h: HealthState, requestPhoneAccess: () -> Unit, requestNotificationAccess: () -> Unit) {
    GroupCard(stringResource(R.string.gateway_android_permissions)) {
        StatusRow(Icons.Rounded.Phone, stringResource(R.string.gateway_phone_permission),
            stringResource(if (h.phonePermissionGranted) R.string.gateway_phone_permission_granted else R.string.gateway_phone_permission_needed),
            h.phonePermissionGranted)
        if (!h.phonePermissionGranted) {
            TextButton(onClick = requestPhoneAccess, modifier = Modifier.padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.gateway_request_phone_access))
            }
        }
        StatusRow(Icons.Rounded.Notifications, stringResource(R.string.gateway_notification_permission),
            stringResource(if (h.notificationsEnabled) R.string.gateway_notifications_enabled else R.string.gateway_notifications_off),
            h.notificationsEnabled, neutralWhenNotOk = true)
        if (!h.notificationsEnabled) {
            TextButton(onClick = requestNotificationAccess, modifier = Modifier.padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.gateway_request_notifications))
            }
        }
    }
}

@Composable
private fun DiagnosticsCard(rt: GatewayRuntime, settings: GatewaySettings, h: HealthState, roleMessage: String, requestDialer: () -> Unit) {
    var showLog by rememberSaveable { mutableStateOf(false) }
    val shizukuReady = h.shizuku == ShizukuConnector.State.CONNECTED
    GroupCard(stringResource(R.string.gateway_diagnostics)) {
        StatusRow(Icons.Rounded.Shield, stringResource(R.string.shizuku_helper),
            stringResource(shizukuStatus(h.shizuku)), shizukuReady)
        if (!shizukuReady && h.shizuku != ShizukuConnector.State.STOPPED) {
            SettingsContent {
                Text(stringResource(shizukuHint(h.shizuku)), style = MaterialTheme.typography.bodyMedium)
                ShizukuAction(rt, h.shizuku)
            }
        }
        StatusRow(Icons.Rounded.Phone, stringResource(R.string.gateway_call_access),
            stringResource(callStatus(h, settings)), h.callAccessReady)
        if (settings.takeover && h.phonePermissionGranted && h.effectiveCallAccess == CallAccess.DIALER &&
            !h.holdsDialer && h.dialerRoleAvailable) {
            TextButton(onClick = requestDialer, enabled = !h.dialerChangeRunning, modifier = Modifier.padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.gateway_dialer_setup_action))
            }
        }
        StatusRow(Icons.Rounded.GraphicEq, stringResource(R.string.call_audio), stringResource(audioStatus(h, settings)), h.audioReady)
        StatusRow(Icons.Rounded.Router, stringResource(R.string.pbx_sip_registration), stringResource(sipStatus(h, settings)), h.sip.ready)
        SettingsContent {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { rt.retrySetup() }) { Text(stringResource(R.string.gateway_retry_setup)) }
                OutlinedButton(onClick = { rt.restartSip() }, enabled = settings.takeover) { Text(stringResource(R.string.gateway_restart_sip)) }
            }
            Text(stringResource(R.string.gateway_test_audio), style = MaterialTheme.typography.bodySmall)
            SettingsToggle(R.string.gateway_echo_test, R.string.gateway_echo_detail, h.loopbackTest, rt::setLoopbackTest)
            SettingsToggle(R.string.gateway_debug_log, R.string.gateway_debug_detail, settings.sipDebugLog, rt::setSipDebugLog)
            TextButton(onClick = { showLog = !showLog }) {
                Text(stringResource(if (showLog) R.string.gateway_hide_details else R.string.gateway_show_details))
            }
            if (showLog) {
                val log by AppLog.tail.collectAsState()
                val serviceName = stringResource(R.string.shizuku_helper)
                Text(
                    buildString {
                        appendLine("Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT}")
                        listOf(h.readinessDetail, h.shizukuDetail, h.privilegedDetail, h.sip.detail, roleMessage, h.lastSetupLog)
                            .filter(String::isNotBlank).forEach { appendLine(it) }
                        h.privileged?.entries?.forEach { (name, enabled) -> appendLine("$name=$enabled") }
                        log.takeLast(50).asReversed().forEach { appendLine(it) }
                    }.trimEnd().replace("Shizuku", serviceName, ignoreCase = true),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
internal fun ShizukuAction(rt: GatewayRuntime, state: ShizukuConnector.State) {
    val context = LocalContext.current
    if (state == ShizukuConnector.State.PERMISSION_REQUIRED) {
        Button(onClick = { rt.shizuku.requestPermission() }) { Text(stringResource(R.string.allow_shizuku)) }
    } else if (state == ShizukuConnector.State.SHIZUKU_NOT_RUNNING || state == ShizukuConnector.State.ERROR ||
        state == ShizukuConnector.State.PERMISSION_DENIED) {
        val intent = remember(context) { context.packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api") }
        OutlinedButton(onClick = {
            if (intent == null || !context.tryLaunch(intent)) context.openUrl("https://shizuku.rikka.app/guide/setup/")
        }) {
            Text(stringResource(if (intent == null) R.string.gateway_shizuku_guide else R.string.gateway_open_shizuku))
        }
    }
}

private data class SipSettingsDraft(
    val serverMode: Boolean,
    val localPort: String,
    val lease: String,
    val securePairing: Boolean,
    val tlsPort: String,
    val host: String,
    val serverPort: String,
    val username: String,
    val password: String,
    val domain: String,
) {
    constructor(s: GatewaySettings) : this(
        s.serverMode, s.localSipPort.toString(), s.registrarLeaseSec.toString(), s.securePairingEnabled,
        s.localTlsPort.toString(), s.server,
        s.port.toString(), s.username, s.password, s.domain,
    )
}

@Composable
private fun SipSettingsCard(rt: GatewayRuntime, settings: GatewaySettings, waiting: Boolean) {
    val initial = SipSettingsDraft(settings)
    var draft by remember(initial) { mutableStateOf(initial) }
    val localPort = draft.localPort.trim().toIntOrNull()?.takeIf { it in 1..65535 }
    val lease = draft.lease.trim().toIntOrNull()?.takeIf { it in 30..86400 }
    val tlsPort = draft.tlsPort.trim().toIntOrNull()?.takeIf { it in 1..65535 }
    val serverPort = draft.serverPort.trim().toIntOrNull()?.takeIf { it in 1..65535 }
    val valid = localPort != null && if (draft.serverMode) lease != null && (!draft.securePairing || tlsPort != null)
        else serverPort != null && draft.host.isNotBlank() && draft.username.isNotBlank() && draft.password.isNotEmpty()
    GroupCard(stringResource(R.string.gateway_sip_settings)) {
        SettingsContent {
            SettingsChoice(R.string.gateway_sip_mode, listOf(true to R.string.pbx_local_mode, false to R.string.pbx_external_mode),
                draft.serverMode, { draft = draft.copy(serverMode = it) })
            Text(stringResource(if (draft.serverMode) R.string.gateway_local_pbx_detail else R.string.gateway_external_pbx_detail),
                style = MaterialTheme.typography.bodyMedium)
            SettingsField(if (draft.serverMode) R.string.gateway_local_port else R.string.gateway_bind_port,
                draft.localPort, { draft = draft.copy(localPort = it) }, KeyboardType.Number,
                error = if (localPort == null) R.string.gateway_port_range else null)
            if (draft.serverMode) {
                SettingsField(R.string.gateway_lease, draft.lease, { draft = draft.copy(lease = it) }, KeyboardType.Number,
                    error = if (lease == null) R.string.gateway_lease_range else null)
                SettingsToggle(R.string.gateway_tls_enable, R.string.gateway_tls_detail, draft.securePairing,
                    { draft = draft.copy(securePairing = it) })
                if (draft.securePairing) {
                    SettingsField(R.string.gateway_tls_port, draft.tlsPort, { draft = draft.copy(tlsPort = it) }, KeyboardType.Number,
                        error = if (tlsPort == null) R.string.gateway_port_range else null)
                }
            } else {
                SettingsField(R.string.gateway_pbx_host, draft.host, { draft = draft.copy(host = it) }, KeyboardType.Uri)
                SettingsField(R.string.gateway_pbx_port, draft.serverPort, { draft = draft.copy(serverPort = it) }, KeyboardType.Number,
                    error = if (serverPort == null) R.string.gateway_port_range else null)
                SettingsField(R.string.gateway_sip_domain, draft.domain, { draft = draft.copy(domain = it) }, KeyboardType.Uri)
                SettingsField(R.string.gateway_sip_username, draft.username, { draft = draft.copy(username = it) })
                SettingsField(R.string.gateway_sip_password, draft.password, { draft = draft.copy(password = it) }, KeyboardType.Password)
            }
            Button(enabled = valid && draft != initial && !waiting, onClick = {
                val current = rt.settings
                rt.applySettings(current.copy(
                    serverMode = draft.serverMode,
                    localSipPort = localPort ?: current.localSipPort,
                    registrarLeaseSec = lease ?: current.registrarLeaseSec,
                    securePairingEnabled = draft.securePairing,
                    localTlsPort = tlsPort ?: current.localTlsPort,
                    server = draft.host.trim(),
                    port = serverPort ?: current.port,
                    username = draft.username.trim(),
                    password = draft.password,
                    domain = draft.domain.trim(),
                    sipTransport = if (draft.serverMode) current.sipTransport else SipTransport.UDP.id,
                ))
            }) { Text(stringResource(R.string.gateway_save_settings)) }
            if (waiting) Text(stringResource(R.string.pbx_routes_pending), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun CallMethodsCard(
    rt: GatewayRuntime,
    settings: GatewaySettings,
    h: HealthState,
    request: () -> Unit,
    restore: () -> Unit,
    choose: () -> Unit,
    cancel: () -> Unit,
) {
    GroupCard(stringResource(R.string.gateway_android_integration)) {
        SettingsContent {
            SettingsChoice(R.string.gateway_call_access, listOf(
                CallAccess.AUTO to R.string.gateway_auto,
                CallAccess.COMPANION to R.string.gateway_call_companion,
                CallAccess.DIALER to R.string.gateway_call_dialer,
            ), settings.callAccess, { rt.applySettings(rt.settings.copy(callAccess = it)) }, !h.settingsPending)
            Text(stringResource(R.string.gateway_effective_access, stringResource(accessMethod(h.effectiveCallAccess))),
                style = MaterialTheme.typography.bodySmall)
            SettingsToggle(R.string.gateway_keep_role, R.string.gateway_keep_role_hint, settings.keepDefaultDialer, rt::setKeepDefaultDialer)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (h.holdsDialer) {
                    OutlinedButton(onClick = restore, enabled = !h.dialerChangeRunning) { Text(stringResource(R.string.restore_dialer)) }
                } else if (h.dialerRoleAvailable) {
                    OutlinedButton(onClick = request, enabled = !h.dialerChangeRunning) { Text(stringResource(R.string.gateway_become_dialer)) }
                }
                TextButton(onClick = choose, enabled = !h.dialerChangeRunning) { Text(stringResource(R.string.choose_dialer)) }
                if (h.dialerChangePending) {
                    TextButton(onClick = cancel) { Text(stringResource(R.string.cancel_dialer_change)) }
                }
            }
            SettingsChoice(R.string.gateway_audio_method, listOf(
                AudioMethod.AUTO to R.string.gateway_auto,
                AudioMethod.LEGACY to R.string.gateway_audio_direct,
                AudioMethod.OFFICIAL to R.string.gateway_audio_redirect,
            ), settings.audioMethod, { rt.applySettings(rt.settings.copy(audioMethod = it)) }, !h.settingsPending)
            Text(stringResource(R.string.gateway_audio_method_hint), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SettingsContent(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = { content() })
}

@Composable
private fun SettingsLink(label: String, detail: String?, action: () -> Unit) {
    ListItem(modifier = Modifier.clickable(onClick = action),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent), headlineContent = { Text(label) },
        supportingContent = detail?.let { { Text(it) } })
}

@Composable
private fun <T> SettingsChoice(title: Int, values: List<Pair<T, Int>>, selected: T, choose: (T) -> Unit, enabled: Boolean = true) {
    Column(Modifier.selectableGroup()) {
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
        for ((value, label) in values) {
            Row(Modifier.fillMaxWidth().selectable(selected = selected == value, onClick = { choose(value) },
                enabled = enabled, role = Role.RadioButton).padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RadioButton(selected = selected == value, onClick = null, enabled = enabled)
                Text(stringResource(label))
            }
        }
    }
}

@Composable
private fun SettingsField(label: Int, value: String, onChange: (String) -> Unit, keyboard: KeyboardType = KeyboardType.Text, error: Int? = null) {
    OutlinedTextField(value, onChange, modifier = Modifier.fillMaxWidth(), singleLine = true,
        label = { Text(stringResource(label)) }, keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = if (keyboard == KeyboardType.Password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        isError = error != null, supportingText = error?.let { { Text(stringResource(it)) } })
}

@Composable
private fun SettingsToggle(label: Int, detail: Int, checked: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(detail), style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = change)
    }
}

private fun Context.tryLaunch(intent: Intent) = runCatching { startActivity(intent) }.isSuccess

private fun Context.openSettings(action: String) {
    tryLaunch(Intent(action, Uri.fromParts("package", packageName, null)))
}

private fun Context.openUrl(url: String) {
    tryLaunch(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
}
