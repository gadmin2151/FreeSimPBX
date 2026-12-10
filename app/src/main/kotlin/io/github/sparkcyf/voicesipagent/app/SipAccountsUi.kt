package io.github.sparkcyf.voicesipagent.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@Composable
internal fun SipAccountsCard(rt: GatewayRuntime, settings: GatewaySettings, host: String?) {
    val context = LocalContext.current
    val accounts = settings.registrarAccounts
    val health by rt.health.collectAsState()
    var udpEnabled by remember { mutableStateOf(rt.pairing.legacyUdp) }
    var newAccount by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    var action by remember { mutableStateOf<SipAccountAction?>(null) }

    GroupCard(stringResource(R.string.sip_accounts)) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            headlineContent = { Text(stringResource(R.string.enable_sip_udp)) },
            supportingContent = { Text(stringResource(R.string.enable_sip_udp_details)) },
            trailingContent = {
                Switch(udpEnabled, {
                    udpEnabled = it
                    rt.setLegacyUdp(it)
                })
            },
        )
        if (accounts.isEmpty()) {
            Text(
                stringResource(R.string.sip_accounts_empty),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
        accounts.keys.sorted().forEach { username ->
            ListItem(
                modifier = Modifier.clickable { selected = username },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                headlineContent = { Text(username) },
                supportingContent = { Text(stringResource(
                    if (username in health.registeredExtensions) R.string.extension_registered
                    else R.string.extension_offline)) },
            )
        }
        Button(onClick = { newAccount = true }, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.sip_add_account))
        }
        if (health.inboundSipReady && !health.sipEcho.active) {
            TextButton(
                onClick = { rt.testCall("100") },
                enabled = health.calls.count == 0 && health.session == null,
                modifier = Modifier.padding(horizontal = 12.dp),
            ) {
                Text(stringResource(R.string.extension_test_call))
            }
        }
        if (health.sipEcho.active) {
            TextButton(onClick = rt::cancelSipEcho, modifier = Modifier.padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.sip_echo_stop))
            }
        }
        val echoStatus = when (health.sipEcho) {
            SipEchoState.IDLE -> null
            SipEchoState.RINGING -> R.string.sip_echo_ringing
            SipEchoState.ECHOING -> R.string.sip_echo_active
            SipEchoState.FINISHED -> R.string.sip_echo_finished
            SipEchoState.NO_ANSWER -> R.string.sip_echo_no_answer
            SipEchoState.FAILED -> R.string.sip_echo_failed
            SipEchoState.CANCELLED -> R.string.sip_echo_cancelled
        }
        if (echoStatus != null) {
            Text(stringResource(echoStatus), style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
    }

    if (newAccount) {
        AddSipAccountDialog(accounts.keys, onDismiss = { newAccount = false }) { username ->
            rt.addSipAccount(username)
            newAccount = false
            selected = username
        }
    }
    selected?.let { username ->
        val password = accounts[username] ?: return@let
        val requestedAction = action
        if (requestedAction != null) {
            val title = if (requestedAction == SipAccountAction.Delete) R.string.sip_remove_account else R.string.sip_change_password
            val message = if (requestedAction == SipAccountAction.Delete) R.string.sip_remove_confirm else R.string.sip_password_confirm
            AlertDialog(
                onDismissRequest = { action = null },
                title = { Text(stringResource(title)) },
                text = { Text(stringResource(message, username)) },
                confirmButton = {
                    TextButton(onClick = {
                        when (requestedAction) {
                            SipAccountAction.Delete -> {
                                rt.deleteSipAccount(username)
                                selected = null
                            }
                            SipAccountAction.ChangePassword -> rt.changeSipAccountPassword(username)
                        }
                        action = null
                    }) { Text(stringResource(title)) }
                },
                dismissButton = { TextButton({ action = null }) { Text(stringResource(R.string.cancel)) } },
            )
        } else {
            AlertDialog(
                onDismissRequest = { selected = null },
                title = { Text(username) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val server = host ?: stringResource(R.string.this_phone_ip)
                        Text(stringResource(R.string.sip_account_endpoint, server, settings.localSipPort))
                        Text(stringResource(R.string.sip_account_username, username))
                        Text(stringResource(R.string.sip_account_password), style = MaterialTheme.typography.labelMedium)
                        Text(password, fontFamily = FontFamily.Monospace)
                        TextButton(onClick = { copySipPassword(context, password) }) {
                            Text(stringResource(R.string.sip_copy_password))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { action = SipAccountAction.ChangePassword }) {
                                Text(stringResource(R.string.sip_change_password))
                            }
                            TextButton(onClick = { action = SipAccountAction.Delete }) {
                                Text(stringResource(R.string.sip_remove_account), color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                },
                confirmButton = { TextButton({ selected = null }) { Text(stringResource(R.string.done)) } },
            )
        }
    }
}

private enum class SipAccountAction { ChangePassword, Delete }

@Composable
private fun AddSipAccountDialog(existing: Set<String>, onDismiss: () -> Unit, add: (String) -> Unit) {
    var input by remember { mutableStateOf("") }
    val username = input.trim()
    val used = username in existing
    val valid = isSipAccountName(username) && !used
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.sip_add_account)) },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.sip_username_label)) },
                singleLine = true,
                isError = username.isNotEmpty() && !valid,
                supportingText = {
                    Text(stringResource(if (used) R.string.sip_username_taken else R.string.sip_username_hint))
                },
            )
        },
        confirmButton = {
            TextButton(onClick = { add(username) }, enabled = valid) { Text(stringResource(R.string.sip_create_account)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun copySipPassword(context: Context, password: String) {
    val clip = ClipData.newPlainText(context.getString(R.string.sip_account_password), password)
    clip.description.extras = PersistableBundle().apply {
        putBoolean("android.content.extra.IS_SENSITIVE", true)
    }
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
}
