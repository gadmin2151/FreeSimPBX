package io.github.sparkcyf.voicesipagent.app

import androidx.compose.ui.res.stringResource
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Safe to display over the lockscreen: no configuration, caller numbers, or diagnostic logs. */
class GatewayDialerActivity : DialerRoleActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val runtime = GatewayRuntime.get(this)
        setContent {
            val health by runtime.health.collectAsState()
            val settings by runtime.settingsFlow.collectAsState()
            val localCalls by GatewayDialerService.localCalls.collectAsState()
            LaunchedEffect(health.holdsDialer, health.calls, health.cellularReady, health.sip.ready) {
                GatewayDialerService.refreshLocalCalls()
            }
            LaunchedEffect(health.holdsDialer, health.calls, localCalls) {
                setShowWhenLocked(health.holdsDialer && (health.calls.count > 0 || localCalls.isNotEmpty()))
                setTurnScreenOn(health.holdsDialer && (health.calls.incoming || localCalls.any { it.state == LocalCallState.Ringing }))
            }
            GatewayTheme {
                Scaffold(containerColor = MaterialTheme.colorScheme.background) { inset ->
                    Column(Modifier.fillMaxSize().padding(inset).verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
                        if (localCalls.isNotEmpty()) {
                            localCalls.forEach { call -> key(call.id) { LocalCallCard(call) } }
                            return@Column
                        }
                        Text(if (health.session == null) stringResource(R.string.no_gateway_session) else stringResource(R.string.gateway_active))
                        // Avoid putting server names or low-level failure details on a locked screen.
                        Text(when {
                            health.takeoverOffPending -> stringResource(R.string.gateway_turning_off)
                            health.takeoverOnPending -> stringResource(R.string.gateway_turning_on)
                            health.dialerChangePending -> stringResource(R.string.wait_dialer_change)
                            !health.takeover -> stringResource(R.string.gateway_off_choose_dialer)
                            health.cellularReady -> stringResource(R.string.gateway_ready_pbx)
                            else -> stringResource(R.string.gateway_unavailable)
                        })
                        Button(onClick = { setTakeoverFromUi(!settings.takeover) }, enabled = !health.dialerChangeRunning) {
                            Text(if (settings.takeover) stringResource(R.string.turn_takeover_off) else stringResource(R.string.turn_takeover_on))
                        }
                        Text(stringResource(R.string.restore_dialer_help))
                        if (health.holdsDialer) Button(onClick = ::switchDialer, enabled = !health.dialerChangeRunning) { Text(stringResource(R.string.restore_dialer)) }
                        OutlinedButton(onClick = ::chooseDialerInSettings, enabled = !health.dialerChangeRunning) { Text(stringResource(R.string.choose_dialer)) }
                        if (health.dialerChangePending) OutlinedButton(onClick = ::cancelDialerChange) { Text(stringResource(R.string.cancel_dialer_change)) }
                        if (!health.holdsDialer && health.dialerRoleAvailable) {
                            OutlinedButton(onClick = { setTakeoverFromUi(true) }, enabled = !health.dialerChangeRunning) { Text(stringResource(R.string.enable_takeover)) }
                        }
                        OutlinedButton(onClick = ::openConfiguration) { Text(stringResource(R.string.open_config)) }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        GatewayDialerService.refreshLocalCalls()
    }
}

@Composable
private fun LocalCallCard(call: LocalDialerCall) {
    val status = when (call.state) {
        LocalCallState.Ringing -> R.string.local_call_ringing
        LocalCallState.Connecting -> R.string.local_call_connecting
        LocalCallState.Active -> R.string.local_call_active
        LocalCallState.Held -> R.string.local_call_held
        LocalCallState.Ending -> R.string.local_call_ending
    }
    GroupCard(stringResource(R.string.local_call_title)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(status), style = MaterialTheme.typography.titleMedium)
            when (call.state) {
                LocalCallState.Ringing -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { GatewayDialerService.actOnLocalCall(call.id, LocalCallAction.Answer) }) {
                        Text(stringResource(R.string.local_call_answer))
                    }
                    OutlinedButton(onClick = { GatewayDialerService.actOnLocalCall(call.id, LocalCallAction.Reject) }) {
                        Text(stringResource(R.string.local_call_reject))
                    }
                }
                LocalCallState.Connecting, LocalCallState.Active, LocalCallState.Held ->
                    OutlinedButton(onClick = { GatewayDialerService.actOnLocalCall(call.id, LocalCallAction.End) }) {
                        Text(stringResource(R.string.local_call_end))
                    }
                LocalCallState.Ending -> Unit
            }
        }
    }
}
