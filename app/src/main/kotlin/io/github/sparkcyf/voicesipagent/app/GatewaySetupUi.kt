package io.github.sparkcyf.voicesipagent.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.sparkcyf.voicesipagent.privileged.CallAccess
import io.github.sparkcyf.voicesipagent.privileged.ShizukuConnector.State
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun GatewaySetupScreen(
    rt: GatewayRuntime,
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
            item { AccessSetupCard(rt, settings.takeover && health.phonePermissionGranted, health.shizuku) }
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
private fun AccessSetupCard(rt: GatewayRuntime, enabled: Boolean, state: State) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ready = state == State.CONNECTED
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var showPairing by rememberSaveable { mutableStateOf(!LocalVoiceStarter.hasPairing(context)) }
    var showManualPairingPort by rememberSaveable { mutableStateOf(false) }
    var pairingPort by rememberSaveable { mutableStateOf("") }
    var pairingCode by remember { mutableStateOf("") }
    var connectionPort by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var showManualPort by rememberSaveable { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<SetupFeedback?>(null) }

    fun startService(port: Int?) {
        if (busy) return
        busy = true
        feedback = SetupFeedback(R.string.gateway_setup_starting)
        scope.launch {
            try {
                val resolved = port ?: LocalVoiceStarter.discoverPort(context)
                if (resolved == null) {
                    showManualPort = true
                    feedback = SetupFeedback(R.string.gateway_setup_port_missing, error = true)
                    return@launch
                }
                LocalVoiceStarter.start(context, resolved)
                rt.retrySetup()
                val connected = withTimeoutOrNull(10_000) { rt.health.first { it.shizuku == State.CONNECTED } }
                feedback = if (connected == null) SetupFeedback(R.string.gateway_setup_start_unconfirmed, error = true) else null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (LocalVoiceStarter.hasPairing(context)) {
                    showManualPort = true
                    feedback = SetupFeedback(R.string.gateway_setup_start_failed, error = true)
                } else {
                    showPairing = true
                    feedback = SetupFeedback(R.string.gateway_setup_pairing_expired, error = true)
                }
            } finally {
                busy = false
            }
        }
    }

    GroupCard(stringResource(R.string.shizuku_helper)) {
        StatusRow(Icons.Rounded.Shield, stringResource(R.string.gateway_setup_service_status), stringResource(shizukuStatus(state)), ready,
            neutralWhenNotOk = !enabled)
        SetupContent {
            if (ready) {
                Text(stringResource(R.string.gateway_setup_service_ready), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(stringResource(R.string.gateway_setup_debugging_short), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        showHelp = true
                        openDeveloperOptions(context)
                    }) {
                        Text(stringResource(R.string.gateway_setup_developer_settings))
                    }
                    TextButton(onClick = { showHelp = !showHelp }) {
                        Text(stringResource(if (showHelp) R.string.gateway_setup_hide_help else R.string.gateway_setup_show_help))
                    }
                }
                if (showHelp) {
                    Text(stringResource(R.string.gateway_setup_enable_dev), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        if (!openAndroidSettings(context, Settings.ACTION_DEVICE_INFO_SETTINGS)) showSettingsError(context)
                    }) {
                        Text(stringResource(R.string.gateway_setup_about_phone))
                    }
                    Text(stringResource(R.string.gateway_setup_split_screen), style = MaterialTheme.typography.bodySmall)
                }
                if (!enabled) {
                    Text(stringResource(R.string.gateway_setup_enable_first), style = MaterialTheme.typography.bodyMedium)
                } else if (showPairing) {
                    Text(stringResource(R.string.gateway_setup_pair_title), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.gateway_setup_pair_steps), style = MaterialTheme.typography.bodyMedium)
                    val port = if (showManualPairingPort) validPort(pairingPort) else null
                    OutlinedTextField(
                        pairingCode, { if (it.length <= 6 && it.all { digit -> digit in '0'..'9' }) pairingCode = it },
                        label = { Text(stringResource(R.string.gateway_setup_pair_code)) },
                        singleLine = true, enabled = !busy, visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth(),
                    )
                    if (showManualPairingPort) {
                        Text(stringResource(R.string.gateway_setup_pair_port_help), style = MaterialTheme.typography.bodyMedium)
                        OutlinedTextField(
                            pairingPort, { if (it.length <= 5 && it.all { digit -> digit in '0'..'9' }) pairingPort = it },
                            label = { Text(stringResource(R.string.gateway_setup_pair_port)) },
                            singleLine = true, enabled = !busy, isError = pairingPort.isNotEmpty() && port == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Button(enabled = !busy && (!showManualPairingPort || port != null) && pairingCode.length == 6, onClick = {
                        if (busy) return@Button
                        val oneTimeCode = pairingCode
                        pairingCode = ""
                        busy = true
                        feedback = SetupFeedback(R.string.gateway_setup_pairing)
                        scope.launch {
                            try {
                                val requestedPort = port ?: LocalVoiceStarter.discoverPairingPort(context)
                                if (requestedPort == null) {
                                    showManualPairingPort = true
                                    pairingCode = oneTimeCode
                                    feedback = SetupFeedback(R.string.gateway_setup_pair_port_missing, error = true)
                                    return@launch
                                }
                                LocalVoiceStarter.pair(context, requestedPort, oneTimeCode)
                                pairingPort = ""
                                showManualPairingPort = false
                                showPairing = false
                                feedback = SetupFeedback(R.string.gateway_setup_paired)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                feedback = SetupFeedback(R.string.gateway_setup_pair_failed, error = true)
                            } finally {
                                busy = false
                            }
                        }
                    }) { Text(stringResource(R.string.gateway_setup_pair)) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { showManualPairingPort = !showManualPairingPort }, enabled = !busy) {
                            Text(stringResource(if (showManualPairingPort) R.string.gateway_setup_auto_port else R.string.gateway_setup_enter_pair_port))
                        }
                        if (LocalVoiceStarter.hasPairing(context)) {
                            TextButton(onClick = {
                                pairingCode = ""
                                feedback = null
                                showPairing = false
                            }, enabled = !busy) { Text(stringResource(R.string.gateway_setup_already_paired)) }
                        }
                    }
                } else {
                    Text(stringResource(R.string.gateway_setup_start_title), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.gateway_setup_restart_hint), style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = { startService(null) }, enabled = !busy) { Text(stringResource(R.string.gateway_setup_start_service)) }
                    if (showManualPort) {
                        Text(stringResource(R.string.gateway_setup_connect_help), style = MaterialTheme.typography.bodyMedium)
                        val port = validPort(connectionPort)
                        OutlinedTextField(
                            connectionPort, { if (it.length <= 5 && it.all { digit -> digit in '0'..'9' }) connectionPort = it },
                            label = { Text(stringResource(R.string.gateway_setup_connect_port)) },
                            singleLine = true, enabled = !busy, isError = connectionPort.isNotEmpty() && port == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(onClick = { port?.let(::startService) }, enabled = port != null && !busy) {
                            Text(stringResource(R.string.gateway_setup_manual_start))
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!showManualPort) TextButton(onClick = { showManualPort = true }, enabled = !busy) {
                            Text(stringResource(R.string.gateway_setup_enter_port))
                        }
                        TextButton(onClick = { feedback = null; showPairing = true }, enabled = !busy) {
                            Text(stringResource(R.string.gateway_setup_pair_again))
                        }
                    }
                }
                feedback?.let { result ->
                    Text(stringResource(result.message), style = MaterialTheme.typography.bodyMedium,
                        color = if (result.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

private data class SetupFeedback(val message: Int, val error: Boolean = false)

private fun validPort(value: String): Int? = value.toIntOrNull()?.takeIf { it in 1024..65535 }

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

private fun openAndroidSettings(context: Context, action: String): Boolean {
    val intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (context.activity()?.isInMultiWindowMode == true) {
        val adjacent = Intent(intent).addFlags(Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT)
        if (runCatching { context.startActivity(adjacent) }.isSuccess) return true
    }
    return runCatching { context.startActivity(intent) }.isSuccess
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

private fun openDeveloperOptions(context: Context) {
    if (!openAndroidSettings(context, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) &&
        !openAndroidSettings(context, Settings.ACTION_DEVICE_INFO_SETTINGS)) {
        showSettingsError(context)
    }
}

private fun showSettingsError(context: Context) {
    Toast.makeText(context, R.string.gateway_setup_open_failed, Toast.LENGTH_LONG).show()
}
