package io.github.sparkcyf.voicesipagent.app

import androidx.compose.ui.res.stringResource
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PhoneForwarded
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import android.widget.Toast
import android.graphics.Bitmap
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.rounded.MobileOff
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.sparkcyf.voicesipagent.gateway.BusyPolicy
import io.github.sparkcyf.voicesipagent.privileged.ShizukuConnector
import kotlinx.coroutines.delay
import java.net.Inet4Address
import java.net.NetworkInterface

private val Evergreen = Color(0xFF124D34)
private val Leaf = Color(0xFF77BA38)
private val Warn = Color(0xFFF29900)

private val LightGatewayColors = lightColorScheme(
    primary = Evergreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9EFD9),
    onPrimaryContainer = Color(0xFF103B2B),
    secondary = Color(0xFF4A702C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5F3D6),
    onSecondaryContainer = Color(0xFF254210),
    background = Color(0xFFF1F6F1),
    onBackground = Color(0xFF142820),
    surface = Color(0xFFFAFDF9),
    onSurface = Color(0xFF142820),
    surfaceVariant = Color(0xFFE5EDE5),
    onSurfaceVariant = Color(0xFF46584C),
    surfaceContainerLow = Color(0xFFFAFDF9),
    surfaceContainer = Color(0xFFEDF3ED),
    outline = Color(0xFF68796B),
    outlineVariant = Color(0xFFCBD8CB),
)

private val DarkGatewayColors = darkColorScheme(
    primary = Color(0xFFA9DA7B),
    onPrimary = Color(0xFF1F3613),
    primaryContainer = Color(0xFF29523A),
    onPrimaryContainer = Color(0xFFE0F4D9),
    secondary = Color(0xFFB6CDAC),
    onSecondary = Color(0xFF233A1F),
    secondaryContainer = Color(0xFF2E4732),
    onSecondaryContainer = Color(0xFFD8EDD0),
    background = Color(0xFF141D17),
    onBackground = Color(0xFFE3EBE1),
    surface = Color(0xFF18231B),
    onSurface = Color(0xFFE3EBE1),
    surfaceVariant = Color(0xFF2A382C),
    onSurfaceVariant = Color(0xFFB7C8B7),
    surfaceContainerLow = Color(0xFF1D2921),
    surfaceContainer = Color(0xFF202D25),
    outline = Color(0xFF9BAC9B),
    outlineVariant = Color(0xFF3E5243),
)

@Composable
fun GatewayTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkGatewayColors else LightGatewayColors, content = content)
}

/** IPv4 addresses the main phone can register to, labelled by interface type. */
private fun localAddresses(): List<Pair<Int, String>> = runCatching {
    NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.flatMap { nif ->
        nif.inetAddresses.toList().filterIsInstance<Inet4Address>().map { addr ->
            val n = nif.name
            val label = when {
                n.startsWith("wlan") -> R.string.home_wifi
                n.startsWith("swlan") || n.startsWith("ap") || n.startsWith("wigig") -> R.string.phone_hotspot
                n.startsWith("rndis") || n.startsWith("usb") -> R.string.usb_tether
                else -> null
            }
            label?.let { it to addr.hostAddress.orEmpty() }
        }.filterNotNull()
    }
}.getOrDefault(emptyList())

internal enum class PbxTab(val title: Int, val icon: ImageVector) {
    Overview(R.string.pbx_overview, Icons.Rounded.Dashboard),
    Extensions(R.string.pbx_extensions, Icons.Rounded.Groups),
    Routes(R.string.pbx_routes, Icons.Rounded.AccountTree),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModernScreen(
    rt: GatewayRuntime,
    tab: PbxTab,
    onTab: (PbxTab) -> Unit,
    setTakeover: (Boolean) -> Unit,
    openAdvanced: () -> Unit,
) {
    val health by rt.health.collectAsState()
    val settings by rt.settingsFlow.collectAsState()
    var addresses by remember { mutableStateOf(localAddresses()) }
    LaunchedEffect(Unit) {
        while (true) {
            addresses = localAddresses()
            delay(5000)
        }
    }
    val tabState = rememberSaveableStateHolder()
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Image(painterResource(R.drawable.free_sim_pbx_mark), null, Modifier.size(36.dp))
                        Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis)
                    }
                },
                actions = {
                    IconButton(onClick = { rt.runSetup(); rt.restartSip() }) {
                        Icon(Icons.Rounded.Refresh, stringResource(R.string.refresh))
                    }
                    IconButton(onClick = openAdvanced) {
                        Icon(Icons.Rounded.Tune, stringResource(R.string.advanced_settings))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                PbxTab.entries.forEach { destination ->
                    NavigationBarItem(
                        selected = tab == destination,
                        onClick = { onTab(destination) },
                        icon = { Icon(destination.icon, null) },
                        label = { Text(stringResource(destination.title), maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        tabState.SaveableStateProvider(tab.name) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (tab) {
                    PbxTab.Overview -> overview(rt, health, settings, setTakeover)
                    PbxTab.Extensions -> {
                        item { PageHeading(R.string.pbx_extensions, R.string.pbx_extensions_intro) }
                        if (settings.serverMode) {
                            item { SipAccountsCard(rt, settings, addresses.firstOrNull()?.second) }
                            item { NetworkCard(addresses, settings.localSipPort) }
                            item { SecurityCard(rt, settings.registrarPassword) }
                        } else {
                            item {
                                GroupCard(stringResource(R.string.pbx_external_mode)) {
                                    Text(stringResource(R.string.pbx_extensions_external),
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                                    TextButton(onClick = openAdvanced, modifier = Modifier.padding(horizontal = 12.dp)) {
                                        Text(stringResource(R.string.advanced_settings))
                                    }
                                }
                            }
                        }
                    }
                    PbxTab.Routes -> {
                        item { PageHeading(R.string.pbx_routes) }
                        item { RoutingCard(rt, settings, health.settingsPending) }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.overview(rt: GatewayRuntime, health: HealthState, settings: GatewaySettings, setTakeover: (Boolean) -> Unit) {
    item { HeroCard(health, settings, setTakeover) }
    item { GatewayChecks(rt, health) }
    item { DeviceControls(rt, health, settings) }
    item { MmsCard(rt) }
    item {
        val log by AppLog.tail.collectAsState()
        ActivityCard(log)
    }
}

@Composable
private fun PageHeading(title: Int, detail: Int? = null) {
    Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        if (detail != null) {
            Text(stringResource(detail), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HeroCard(h: HealthState, settings: GatewaySettings, setTakeover: (Boolean) -> Unit) {
    val ready = settings.takeover && h.cellularReady && h.sip.ready
    val title = when {
        h.takeoverOffPending -> R.string.turning_off
        h.takeoverOnPending -> R.string.turning_on
        !settings.takeover -> R.string.pbx_bridge_off
        ready -> R.string.pbx_bridge_ready
        h.shizuku != ShizukuConnector.State.CONNECTED -> R.string.shizuku_not_running
        !h.sip.ready -> R.string.pbx_waiting_sip
        else -> R.string.setting_up
    }
    val detail = when {
        !settings.takeover -> stringResource(R.string.calls_stay)
        ready -> stringResource(R.string.pbx_bridge_ready_detail)
        h.shizuku != ShizukuConnector.State.CONNECTED -> stringResource(R.string.shizuku_needed)
        !h.sip.ready && settings.serverMode -> stringResource(R.string.pbx_waiting_sip_detail)
        else -> h.readinessDetail
    }
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF103827), Evergreen, Color(0xFF1C6547))))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(if (ready) Leaf else Color(0xFFCBDAA9)))
            Text(stringResource(if (settings.serverMode) R.string.pbx_local_mode else R.string.pbx_external_mode),
                style = MaterialTheme.typography.labelLarge, color = Color(0xFFD6ECCC))
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                color = Color.White)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFE0EFDF))
            if (h.session != null) {
                Text(stringResource(R.string.call_in_progress), style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFFDAFBB8), modifier = Modifier.padding(top = 6.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.pbx_relay_toggle), color = Color.White,
                style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Switch(checked = settings.takeover, onCheckedChange = setTakeover)
        }
    }
}

@Composable
private fun GatewayChecks(rt: GatewayRuntime, h: HealthState) {
    val battery by rt.battery.collectAsState()
    val b = battery
    val helperReady = h.shizuku == ShizukuConnector.State.CONNECTED
    GroupCard(stringResource(R.string.pbx_gateway_checks)) {
        StatusRow(Icons.Rounded.Shield, stringResource(R.string.shizuku_helper),
            if (helperReady) stringResource(R.string.running) else stringResource(R.string.not_running,
                h.shizukuDetail.ifBlank { h.shizuku.name }), helperReady)
        if (h.shizuku == ShizukuConnector.State.PERMISSION_REQUIRED || h.shizuku == ShizukuConnector.State.PERMISSION_DENIED) {
            FilledTonalButton(onClick = { rt.shizuku.requestPermission() }, modifier = Modifier.padding(start = 56.dp, bottom = 8.dp)) {
                Text(stringResource(R.string.allow_shizuku))
            }
        }
        StatusRow(Icons.Rounded.Smartphone, stringResource(R.string.pbx_sip_registration),
            if (h.sip.ready) stringResource(R.string.connected) else h.sip.detail.replaceFirstChar { it.uppercase() }, h.sip.ready)
        StatusRow(Icons.Rounded.GraphicEq, stringResource(R.string.call_audio),
            if (h.audioReady) stringResource(R.string.ready) else stringResource(R.string.not_ready), h.audioReady)
        val batteryIcon = when {
            b?.charging == true -> Icons.Rounded.BatteryChargingFull
            b != null && b.percent <= 20 -> Icons.Rounded.BatteryAlert
            else -> Icons.Rounded.BatteryFull
        }
        StatusRow(batteryIcon, stringResource(R.string.battery), b?.let {
            "${it.percent}%" + if (it.charging) stringResource(R.string.battery_charging) else stringResource(R.string.battery_unplugged)
        } ?: stringResource(R.string.unknown), b == null || b.charging || b.percent > 20, neutralWhenOk = true)
    }
}

@Composable
private fun DeviceControls(rt: GatewayRuntime, h: HealthState, settings: GatewaySettings) {
    val power by rt.companionPower.collectAsState()
    val quiet by rt.quietFlags.collectAsState()
    GroupCard(stringResource(R.string.pbx_phone_controls)) {
        SwitchRow(Icons.Rounded.BatterySaver, stringResource(R.string.companion_saver),
            if (power) stringResource(R.string.companion_saver_on) else stringResource(R.string.companion_saver_off),
            power, rt::setCompanionPower, enabled = h.shizuku == ShizukuConnector.State.CONNECTED)
        QuietRow(Icons.Rounded.NotificationsOff, stringResource(R.string.no_sounds), stringResource(R.string.no_sounds_details),
            quiet, 1, rt::setQuietFlags)
        QuietRow(Icons.Rounded.Vibration, stringResource(R.string.no_vibration), stringResource(R.string.no_vibration_details),
            quiet, 2, rt::setQuietFlags)
        QuietRow(Icons.Rounded.MobileOff, stringResource(R.string.screen_off), stringResource(R.string.screen_off_details),
            quiet, 4, rt::setQuietFlags)
        QuietRow(Icons.Rounded.MobileOff, stringResource(R.string.oled_saver), stringResource(R.string.oled_saver_details),
            quiet, 8, rt::setQuietFlags)
        SwitchRow(Icons.AutoMirrored.Rounded.VolumeOff, stringResource(R.string.silent_in_call),
            stringResource(R.string.silent_in_call_details), settings.muteEarpiece, rt::setMuteEarpiece)
    }
}

@Composable
private fun RoutingCard(rt: GatewayRuntime, settings: GatewaySettings, waiting: Boolean) {
    var target by rememberSaveable(settings.inboundTarget) { mutableStateOf(settings.inboundTarget) }
    var prefixes by rememberSaveable(settings.allowedPrefixes) { mutableStateOf(settings.allowedPrefixes) }
    var busy by rememberSaveable(settings.busyPolicy) { mutableStateOf(settings.busyPolicy) }
    val changed = target != settings.inboundTarget || prefixes != settings.allowedPrefixes || busy != settings.busyPolicy
    GroupCard(stringResource(R.string.pbx_inbound)) {
        Text(stringResource(if (settings.serverMode) R.string.pbx_local_inbound else R.string.pbx_external_inbound),
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        if (!settings.serverMode) {
            OutlinedTextField(target, { target = it }, singleLine = true,
                label = { Text(stringResource(R.string.pbx_inbound_target)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp))
        }
        Text(stringResource(R.string.pbx_busy_title), style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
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
        Text(stringResource(R.string.pbx_outbound_detail), style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        OutlinedTextField(prefixes, { prefixes = it }, singleLine = true,
            label = { Text(stringResource(R.string.pbx_allowed_prefixes)) },
            supportingText = { Text(stringResource(R.string.pbx_prefix_hint)) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp))
    }
    Button(
        onClick = { rt.applySettings(settings.copy(inboundTarget = target.trim(), allowedPrefixes = prefixes.trim(), busyPolicy = busy)) },
        enabled = changed && !waiting,
        modifier = Modifier.padding(top = 12.dp),
    ) {
        Text(stringResource(R.string.pbx_save_routes))
    }
    if (waiting) {
        Text(stringResource(R.string.pbx_routes_pending), style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
internal fun GroupCard(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 4.dp))
            content()
        }
    }
}

@Composable
private fun StatusRow(icon: ImageVector, title: String, detail: String, ok: Boolean, neutralWhenOk: Boolean = false) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        trailingContent = {
            if (!(ok && neutralWhenOk)) Box(Modifier.size(10.dp).clip(CircleShape).background(if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error))
        },
    )
}

@Composable
private fun QuietRow(icon: ImageVector, title: String, detail: String, flags: Int, bit: Int, set: (Int) -> Unit) {
    val on = flags and bit != 0
    ListItem(
        modifier = Modifier.clickable { set(if (on) flags and bit.inv() else flags or bit) }.padding(start = 24.dp),
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        headlineContent = { Text(title) },
        supportingContent = { Text(detail + stringResource(R.string.saver_enabled)) },
        trailingContent = { Checkbox(checked = on, onCheckedChange = { set(if (it) flags or bit else flags and bit.inv()) }) },
    )
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    ListItem(
        modifier = Modifier.clickable(enabled = enabled) { onChange(!checked) },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange, enabled = enabled) },
    )
}

@Composable
private fun NetworkCard(addresses: List<Pair<Int, String>>, port: Int) {
    val ctx = LocalContext.current
    GroupCard(stringResource(R.string.connect_to)) {
        if (addresses.isEmpty()) {
            StatusRow(Icons.Rounded.Wifi, stringResource(R.string.no_network), stringResource(R.string.no_network_details), false)
        }
        addresses.forEach { (label, ip) ->
            ListItem(
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                leadingContent = { Icon(if (label == R.string.phone_hotspot) Icons.Rounded.WifiTethering else Icons.Rounded.Wifi, null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                headlineContent = { Text(stringResource(label)) },
                supportingContent = { Text("$ip:$port", fontFamily = FontFamily.Monospace) },
                trailingContent = {
                    IconButton(onClick = {
                        ctx.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("gateway", "sip:$ip:$port;transport=udp"))
                    }) { Icon(Icons.Rounded.ContentCopy, stringResource(R.string.copy)) }
                },
            )
        }
    }
}

@Composable
private fun SecurityCard(rt: GatewayRuntime, current: String) {
    val ctx = LocalContext.current
    var showQr by remember { mutableStateOf(false) }
    var qrPassword by remember { mutableStateOf("") }
    var confirmReset by remember { mutableStateOf(false) }
    val fp = remember(current) { runCatching { rt.pairing.fingerprint() }.getOrDefault("") }
    GroupCard(stringResource(R.string.security)) {
        val ok = current.isNotEmpty()
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(if (ok) Icons.Rounded.Lock else Icons.Rounded.LockOpen, null, tint = if (ok) MaterialTheme.colorScheme.primary else Warn) },
            headlineContent = { Text(if (ok) stringResource(R.string.encrypted_link) else stringResource(R.string.not_paired)) },
            supportingContent = { Text(if (ok) stringResource(R.string.encrypted_details, fp.take(8))
                else stringResource(R.string.pair_to_start)) },
        )
        Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                qrPassword = if (current.isEmpty()) rt.resetPairing() else current
                showQr = true
            }) { Icon(Icons.Rounded.QrCode2, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.pair_phone)) }
            TextButton(onClick = { confirmReset = true }) { Text(stringResource(R.string.new_key)) }
        }
    }
    if (showQr) {
        val uri = remember(qrPassword) { rt.pairing.pairingUri(qrPassword) }
        val bmp = remember(uri) { qrBitmap(uri, 720) }
        AlertDialog(
            onDismissRequest = { showQr = false },
            icon = { Icon(Icons.Rounded.QrCode2, null) },
            title = { Text(stringResource(R.string.scan_with_simbridge)) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(bmp.asImageBitmap(), stringResource(R.string.pairing_code), Modifier.size(260.dp).clip(RoundedCornerShape(12.dp)))
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.pairing_steps) +
                        stringResource(R.string.pairing_password), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton({ showQr = false }) { Text(stringResource(R.string.done)) } },
            dismissButton = { TextButton({ copy(ctx, uri); Toast.makeText(ctx, ctx.getString(R.string.pair_link_copied), Toast.LENGTH_SHORT).show() }) { Text(stringResource(R.string.copy_link)) } },
        )
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        icon = { Icon(Icons.Rounded.Warning, null) },
        title = { Text(stringResource(R.string.new_key_confirm)) },
        text = { Text(stringResource(R.string.new_key_details)) },
        confirmButton = { TextButton({ qrPassword = rt.resetPairing(); confirmReset = false; showQr = true }) { Text(stringResource(R.string.new_key)) } },
        dismissButton = { TextButton({ confirmReset = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Picture and group messages need this app to be the SIM phone's SMS app. */
@Composable
private fun MmsCard(rt: GatewayRuntime) {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    val isDefault = remember(tick) { MmsGateway.isDefaultSmsApp(ctx) }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { tick++ }
    GroupCard(stringResource(R.string.mms_group)) {
        ListItem(
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(Icons.Rounded.QrCode2, null, tint = if (isDefault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) },
            headlineContent = { Text(if (isDefault) stringResource(R.string.on) else stringResource(R.string.off)) },
            supportingContent = { Text(if (isDefault) stringResource(R.string.mms_enabled)
                else stringResource(R.string.mms_disabled)) },
        )
        Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!isDefault) Button(onClick = {
                val rm = ctx.getSystemService(android.app.role.RoleManager::class.java)
                runCatching { launcher.launch(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_SMS)) }
                    .onFailure { rt.control.smsApp(true) }
            }) { Text(stringResource(R.string.make_sms_default)) }
            else TextButton(onClick = {
                runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
            }) { Text(stringResource(R.string.change_default_apps)) }
        }
    }
}

private fun qrBitmap(text: String, size: Int): Bitmap {
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size,
        mapOf(com.google.zxing.EncodeHintType.MARGIN to 1))
    val px = IntArray(size * size) { i -> if (m.get(i % size, i / size)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}

@Composable
private fun ActivityCard(log: List<String>) {
    var open by remember { mutableStateOf(false) }
    GroupCard(stringResource(R.string.recent_activity)) {
        ListItem(
            modifier = Modifier.clickable { open = !open },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(Icons.AutoMirrored.Rounded.ReceiptLong, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            headlineContent = { Text(log.lastOrNull()?.substringAfter(' ')?.take(60) ?: stringResource(R.string.no_activity)) },
            supportingContent = { Text(if (open) stringResource(R.string.hide_log) else stringResource(R.string.show_log)) },
            trailingContent = { Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null) },
        )
        AnimatedVisibility(open) {
            Text(log.takeLast(40).reversed().joinToString("\n"), fontFamily = FontFamily.Monospace, fontSize = 11.sp,
                lineHeight = 14.sp, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedScaffold(onBack: () -> Unit, content: @Composable (Modifier) -> Unit) {
    Scaffold(topBar = {
        TopAppBar(title = { Text(stringResource(R.string.advanced_settings), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.pbx_back)) } })
    }) { pad -> content(Modifier.padding(pad)) }
}

private fun copy(ctx: Context, text: String) =
    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("gateway", text))
