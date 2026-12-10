package io.github.sparkcyf.voicesipagent.app

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.sparkcyf.voicesipagent.gateway.BusyPolicy

private val dialPrefix = Regex("(?:\\+[0-9*#]*|[0-9*#]+)")

@Composable
internal fun RoutingCard(rt: GatewayRuntime, settings: GatewaySettings, waiting: Boolean) {
    val health by rt.health.collectAsState()
    var target by rememberSaveable(settings.inboundTarget) { mutableStateOf(settings.inboundTarget) }
    var prefixes by rememberSaveable(settings.allowedPrefixes) { mutableStateOf(settings.allowedPrefixes) }
    var busy by rememberSaveable(settings.busyPolicy) { mutableStateOf(settings.busyPolicy) }
    var ringAll by rememberSaveable(settings.inboundExtensions) { mutableStateOf(settings.inboundExtensions == null) }
    var recipients by rememberSaveable(settings.inboundExtensions) {
        mutableStateOf(ArrayList(settings.inboundExtensions.orEmpty()))
    }
    val selected = if (ringAll) null else recipients.toSet().intersect(settings.registrarAccounts.keys)
    val prefixList = prefixes.split(',').map(String::trim).filter(String::isNotEmpty)
    val prefixesValid = prefixList.all(dialPrefix::matches)
    val recipientsValid = !settings.serverMode || selected == null || selected.isNotEmpty()
    val changed = target != settings.inboundTarget || prefixes != settings.allowedPrefixes ||
        busy != settings.busyPolicy || selected != settings.inboundExtensions
    GroupCard(stringResource(R.string.pbx_inbound)) {
        if (settings.serverMode) {
            val colors = ListItemDefaults.colors(containerColor = Color.Transparent)
            ListItem(
                modifier = Modifier.clickable { ringAll = true },
                colors = colors,
                headlineContent = { Text(stringResource(R.string.route_ring_all)) },
                trailingContent = { RadioButton(selected = ringAll, onClick = null) },
            )
            ListItem(
                modifier = Modifier.clickable { ringAll = false },
                colors = colors,
                headlineContent = { Text(stringResource(R.string.route_ring_selected)) },
                trailingContent = { RadioButton(selected = !ringAll, onClick = null) },
            )
            if (!ringAll) {
                settings.registrarAccounts.keys.sorted().forEach { extension ->
                    val toggle = {
                        recipients = ArrayList(if (extension in recipients) recipients - extension else recipients + extension)
                    }
                    ListItem(
                        modifier = Modifier.clickable(onClick = toggle),
                        colors = colors,
                        headlineContent = { Text(extension) },
                        supportingContent = { Text(stringResource(
                            if (extension in health.registeredExtensions) R.string.extension_registered
                            else R.string.extension_offline)) },
                        trailingContent = { Checkbox(checked = extension in recipients, onCheckedChange = null) },
                    )
                }
                if (!recipientsValid) RouteText(R.string.route_choose_extensions)
            }
            RouteText(R.string.route_inbound_fallback)
        } else {
            RouteText(R.string.pbx_external_inbound)
            OutlinedTextField(
                target, { target = it }, singleLine = true,
                label = { Text(stringResource(R.string.pbx_inbound_target)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            )
        }
        Text(
            stringResource(R.string.pbx_busy_title), style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        BusyPolicy.entries.forEach { policy ->
            ListItem(
                modifier = Modifier.clickable { busy = policy },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                headlineContent = { Text(stringResource(if (policy == BusyPolicy.REJECT) R.string.pbx_busy_reject else R.string.pbx_busy_local)) },
                trailingContent = { RadioButton(selected = busy == policy, onClick = null) },
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    GroupCard(stringResource(R.string.pbx_outbound)) {
        RouteText(R.string.pbx_outbound_detail)
        OutlinedTextField(
            prefixes, { prefixes = it }, singleLine = true, isError = !prefixesValid,
            label = { Text(stringResource(R.string.pbx_allowed_prefixes)) },
            supportingText = { Text(stringResource(if (prefixesValid) R.string.pbx_prefix_hint else R.string.route_invalid_prefix)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
        )
    }
    Button(
        onClick = {
            rt.applyRoutes(
                inboundTarget = target.trim(),
                extensions = selected,
                allowedPrefixes = prefixList.distinct().joinToString(", "),
                busyPolicy = busy,
            )
        },
        enabled = changed && !waiting && prefixesValid && recipientsValid,
        modifier = Modifier.padding(top = 12.dp),
    ) {
        Text(stringResource(R.string.pbx_save_routes))
    }
    if (waiting) RouteText(R.string.pbx_routes_pending)
}

@Composable
private fun RouteText(message: Int) {
    Text(
        stringResource(message), style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )
}
