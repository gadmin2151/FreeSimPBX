package io.github.sparkcyf.voicesipagent.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.sparkcyf.voicesipagent.privileged.CallAccess
import io.github.sparkcyf.voicesipagent.privileged.ShizukuConnector.State

private const val ACCESS_APP_ID = "moe.shizuku.privileged.api"
private const val ACCESS_DOWNLOAD = "https://shizuku.rikka.app/download/"
private const val ACCESS_GUIDE = "https://shizuku.rikka.app/guide/setup/#start-via-wireless-debugging"

@Suppress("DEPRECATION")
internal fun isAccessServiceInstalled(context: Context): Boolean = runCatching {
    context.packageManager.getPackageInfo(ACCESS_APP_ID, 0)
}.isSuccess

@Composable
internal fun GatewaySetupScreen(
    rt: GatewayRuntime,
    managerInstalled: Boolean,
    back: () -> Unit,
    requestPhoneAccess: () -> Unit,
    enableGateway: () -> Unit,
    requestDialer: () -> Unit,
    openSettings: () -> Unit,
    openExtensions: () -> Unit,
) {
    val settings by rt.settingsFlow.collectAsState()
    val health by rt.health.collectAsState()
    GatewaySubpage(R.string.gateway_setup_title, back) { pageModifier ->
        LazyColumn(
            modifier = pageModifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { PhoneSetupCard(settings, health, requestPhoneAccess, enableGateway, requestDialer) }
            item { AccessSetupCard(rt, settings.takeover, health.shizuku, managerInstalled) }
            item { SipSetupCard(health, settings, openSettings, openExtensions) }
        }
    }
}

@Composable
private fun PhoneSetupCard(s: GatewaySettings, h: HealthState, authorize: () -> Unit, enable: () -> Unit, dialer: () -> Unit) {
    GroupCard(stringResource(R.string.gateway_setup_phone)) {
        StatusRow(Icons.Rounded.Phone, stringResource(R.string.gateway_phone_permission),
            stringResource(if (h.phonePermissionGranted) R.string.gateway_phone_permission_granted else R.string.gateway_phone_permission_needed),
            h.phonePermissionGranted)
        SetupContent {
            when {
                !h.phonePermissionGranted -> Button(onClick = authorize) { Text(stringResource(R.string.gateway_request_phone_access)) }
                !s.takeover -> Button(onClick = enable) { Text(stringResource(R.string.turn_takeover_on)) }
                h.effectiveCallAccess == CallAccess.DIALER && !h.holdsDialer && h.dialerRoleAvailable ->
                    Button(onClick = dialer, enabled = !h.dialerChangeRunning) { Text(stringResource(R.string.gateway_dialer_setup_action)) }
                else -> Text(stringResource(R.string.gateway_setup_enabled), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun AccessSetupCard(rt: GatewayRuntime, enabled: Boolean, state: State, installed: Boolean) {
    val context = LocalContext.current
    val ready = state == State.CONNECTED
    val status = when {
        !installed && !ready -> R.string.gateway_setup_not_installed
        !enabled && !ready -> R.string.gateway_setup_installed
        else -> shizukuStatus(state)
    }
    GroupCard(stringResource(R.string.shizuku_helper)) {
        StatusRow(Icons.Rounded.Shield, stringResource(R.string.gateway_setup_service_status), stringResource(status), ready,
            neutralWhenNotOk = installed && !enabled)
        SetupContent {
            when {
                ready -> Text(stringResource(R.string.gateway_setup_service_ready), style = MaterialTheme.typography.bodyMedium)
                !installed -> {
                    Text(stringResource(R.string.gateway_setup_install_hint))
                    Button(onClick = { installAccessApp(context) }) { Text(stringResource(R.string.gateway_setup_install)) }
                }
                enabled && state == State.PERMISSION_REQUIRED -> {
                    Text(stringResource(R.string.gateway_shizuku_grant_hint))
                    Button(onClick = { rt.shizuku.requestPermission() }) { Text(stringResource(R.string.allow_shizuku)) }
                }
                enabled && state == State.PERMISSION_DENIED -> {
                    Text(stringResource(R.string.gateway_helper_denied_hint))
                    Button(onClick = { openAccessApp(context) }) { Text(stringResource(R.string.gateway_open_shizuku)) }
                }
                enabled && state == State.BINDING -> Text(stringResource(R.string.gateway_shizuku_binding_hint))
                else -> {
                    Text(stringResource(R.string.gateway_setup_start_steps))
                    if (enabled && state == State.ERROR) Text(stringResource(R.string.gateway_shizuku_retry_hint))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { openAccessApp(context) }) { Text(stringResource(R.string.gateway_open_shizuku)) }
                        OutlinedButton(onClick = { openDeveloperOptions(context) }) { Text(stringResource(R.string.gateway_setup_developer_settings)) }
                    }
                    TextButton(onClick = { openExternal(context, Intent(Intent.ACTION_VIEW, Uri.parse(ACCESS_GUIDE))) }) {
                        Text(stringResource(R.string.gateway_shizuku_guide))
                    }
                    if (enabled) TextButton(onClick = { rt.retrySetup() }) { Text(stringResource(R.string.gateway_retry_setup)) }
                }
            }
        }
    }
}

@Composable
private fun SipSetupCard(h: HealthState, s: GatewaySettings, openSettings: () -> Unit, openExtensions: () -> Unit) {
    val registrationStatus = sipStatus(h, s)
    val openLocalExtensions = s.serverMode && registrationStatus != R.string.gateway_sip_start_error
    GroupCard(stringResource(R.string.gateway_setup_audio_sip)) {
        StatusRow(Icons.Rounded.GraphicEq, stringResource(R.string.call_audio), stringResource(audioStatus(h, s)), h.audioReady)
        StatusRow(Icons.Rounded.Router, stringResource(R.string.pbx_sip_registration), stringResource(registrationStatus), h.sip.ready)
        if (s.serverMode && h.sip.ready && !h.inboundSipReady) {
            Text(stringResource(R.string.gateway_setup_route_missing), modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
        SetupContent {
            if (h.audioReady && h.inboundSipReady) {
                Text(stringResource(R.string.gateway_test_audio), style = MaterialTheme.typography.bodyMedium)
            } else if (h.shizuku == State.CONNECTED && !h.audioReady) {
                TextButton(onClick = openSettings) { Text(stringResource(R.string.gateway_setup_check_audio)) }
            }
            Text(stringResource(if (s.serverMode) R.string.gateway_setup_local_sip else R.string.gateway_external_pbx_detail),
                style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = if (openLocalExtensions) openExtensions else openSettings) {
                Text(stringResource(if (openLocalExtensions) R.string.gateway_setup_open_extensions else R.string.gateway_setup_open_pbx))
            }
        }
    }
}

@Composable
private fun SetupContent(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        content()
    }
}

private fun startExternal(context: Context, intent: Intent): Boolean =
    runCatching { context.startActivity(intent) }.isSuccess

private fun openExternal(context: Context, intent: Intent) {
    if (!startExternal(context, intent)) {
        Toast.makeText(context, R.string.gateway_setup_open_failed, Toast.LENGTH_LONG).show()
    }
}

private fun installAccessApp(context: Context) {
    val store = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$ACCESS_APP_ID"))
        .setPackage("com.android.vending")
    if (!startExternal(context, store)) openExternal(context, Intent(Intent.ACTION_VIEW, Uri.parse(ACCESS_DOWNLOAD)))
}

private fun openAccessApp(context: Context) {
    val manager = context.packageManager.getLaunchIntentForPackage(ACCESS_APP_ID)
    if (manager == null || !startExternal(context, manager)) {
        openExternal(context, Intent(Intent.ACTION_VIEW, Uri.parse(ACCESS_GUIDE)))
    }
}

private fun openDeveloperOptions(context: Context) {
    if (!startExternal(context, Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))) {
        openExternal(context, Intent(Settings.ACTION_DEVICE_INFO_SETTINGS))
    }
}
