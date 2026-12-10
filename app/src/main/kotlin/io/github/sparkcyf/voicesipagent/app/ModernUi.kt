package io.github.sparkcyf.voicesipagent.app

import androidx.compose.ui.res.stringResource
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.ErrorOutline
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
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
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
    openSetup: () -> Unit,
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
                    IconButton(onClick = { rt.retrySetup() }) {
                        Icon(Icons.Rounded.Refresh, stringResource(R.string.refresh))
                    }
                    IconButton(onClick = openAdvanced) {
                        Icon(Icons.Rounded.Tune, stringResource(R.string.gateway_settings_title))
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
                    PbxTab.Overview -> overview(rt, health, settings, setTakeover, openSetup)
                    PbxTab.Extensions -> {
                        item { PageHeading(R.string.pbx_extensions, R.string.pbx_extensions_intro) }
                        if (settings.serverMode) {
                            item { SipAccountsCard(rt, settings, addresses.firstOrNull()?.second) }
                            item { NetworkCard(addresses, settings.localSipPort) }
                            if (settings.securePairingEnabled) item { SecurityCard(rt, settings) }
                        } else {
                            item {
                                GroupCard(stringResource(R.string.pbx_external_mode)) {
                                    Text(stringResource(R.string.pbx_extensions_external),
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                                    TextButton(onClick = openAdvanced, modifier = Modifier.padding(horizontal = 12.dp)) {
                                        Text(stringResource(R.string.gateway_settings_title))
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

private fun LazyListScope.overview(rt: GatewayRuntime, health: HealthState, settings: GatewaySettings,
    setTakeover: (Boolean) -> Unit, openSetup: () -> Unit) {
    item { HeroCard(health, settings, setTakeover, openSetup) }
    item { GatewayChecks(rt, health, settings) }
    item { LocalAudioCard(rt, settings.muteEarpiece) }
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
private fun HeroCard(h: HealthState, settings: GatewaySettings, setTakeover: (Boolean) -> Unit, openSetup: () -> Unit) {
    val missingPhoneAccess = settings.takeover && !h.phonePermissionGranted
    val sipReady = h.sip.ready && (!settings.serverMode || h.inboundSipReady)
    val ready = settings.takeover && h.phonePermissionGranted && h.cellularReady && sipReady && !h.loopbackTest &&
        !h.takeoverOnPending && !h.takeoverOffPending
    val title = when {
        h.takeoverOffPending -> R.string.turning_off
        h.takeoverOnPending -> R.string.turning_on
        !settings.takeover -> R.string.pbx_bridge_off
        missingPhoneAccess -> R.string.gateway_phone_permission_missing
        ready -> R.string.pbx_bridge_ready
        h.shizuku != ShizukuConnector.State.CONNECTED -> shizukuStatus(h.shizuku)
        !h.callAccessReady -> callStatus(h, settings)
        !h.audioReady -> audioStatus(h, settings)
        h.loopbackTest -> R.string.gateway_echo_test
        !h.sip.ready -> R.string.pbx_waiting_sip
        !sipReady -> R.string.gateway_setup_route_unavailable
        else -> R.string.setting_up
    }
    val detail = when {
        h.takeoverOffPending || h.takeoverOnPending -> null
        !settings.takeover -> stringResource(R.string.calls_stay)
        missingPhoneAccess -> stringResource(R.string.gateway_phone_permission_hint)
        ready -> stringResource(R.string.pbx_bridge_ready_detail)
        h.shizuku == ShizukuConnector.State.BINDING -> stringResource(R.string.gateway_shizuku_binding_hint)
        h.shizuku != ShizukuConnector.State.CONNECTED -> stringResource(R.string.gateway_setup_embedded_hint)
        h.loopbackTest && h.audioReady && h.callAccessReady -> stringResource(R.string.gateway_echo_detail)
        !h.callAccessReady || !h.audioReady -> stringResource(R.string.gateway_check_settings)
        !h.sip.ready && settings.serverMode && sipStatus(h, settings) == R.string.gateway_wait_client ->
            stringResource(R.string.pbx_waiting_sip_detail)
        !h.sip.ready -> stringResource(sipStatus(h, settings))
        !sipReady -> stringResource(R.string.gateway_setup_route_missing)
        else -> null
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
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = Color(0xFFE0EFDF))
            if (h.session != null) {
                Text(stringResource(R.string.call_in_progress), style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFFDAFBB8), modifier = Modifier.padding(top = 6.dp))
            }
        }
        Button(onClick = openSetup, colors = ButtonDefaults.buttonColors(
            containerColor = Color(0xFFDEF2D4), contentColor = Evergreen,
        )) { Text(stringResource(R.string.gateway_setup_title)) }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.pbx_relay_toggle), color = Color.White,
                style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Switch(checked = settings.takeover, onCheckedChange = setTakeover)
        }
    }
}

@Composable
private fun GatewayChecks(rt: GatewayRuntime, h: HealthState, settings: GatewaySettings) {
    val battery by rt.battery.collectAsState()
    val b = battery
    val helperReady = h.shizuku == ShizukuConnector.State.CONNECTED
    GroupCard(stringResource(R.string.pbx_gateway_checks)) {
        StatusRow(Icons.Rounded.Shield, stringResource(R.string.shizuku_helper),
            stringResource(shizukuStatus(h.shizuku)), helperReady)
        StatusRow(Icons.AutoMirrored.Rounded.PhoneForwarded, stringResource(R.string.gateway_call_access),
            stringResource(callStatus(h, settings)), h.callAccessReady)
        StatusRow(Icons.Rounded.Smartphone, stringResource(R.string.pbx_sip_registration),
            stringResource(sipStatus(h, settings)), h.sip.ready)
        StatusRow(Icons.Rounded.GraphicEq, stringResource(R.string.call_audio),
            stringResource(audioStatus(h, settings)), h.audioReady)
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
private fun LocalAudioCard(rt: GatewayRuntime, muteEarpiece: Boolean) {
    GroupCard(stringResource(R.string.pbx_local_audio)) {
        ListItem(colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            leadingContent = { Icon(Icons.AutoMirrored.Rounded.VolumeOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            headlineContent = { Text(stringResource(R.string.silent_in_call)) },
            supportingContent = { Text(stringResource(R.string.silent_in_call_details)) },
            trailingContent = { Switch(checked = muteEarpiece, onCheckedChange = rt::setMuteEarpiece) },
        )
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
internal fun StatusRow(icon: ImageVector, title: String, detail: String, ok: Boolean,
    neutralWhenOk: Boolean = false, neutralWhenNotOk: Boolean = false) {
    ListItem(
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        trailingContent = {
            val showIndicator = if (ok) !neutralWhenOk else !neutralWhenNotOk
            if (showIndicator) Box(Modifier.size(10.dp).clip(CircleShape).background(if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error))
        },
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
private fun SecurityCard(rt: GatewayRuntime, settings: GatewaySettings) {
    val ctx = LocalContext.current
    val current = settings.registrarPassword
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
        val uri = remember(qrPassword, settings.localTlsPort) { rt.pairing.pairingUri(qrPassword, settings.localTlsPort) }
        val bmp = remember(uri) { qrBitmap(uri, 720) }
        AlertDialog(
            onDismissRequest = { showQr = false },
            icon = { Icon(Icons.Rounded.QrCode2, null) },
            title = { Text(stringResource(R.string.scan_with_simbridge)) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(bmp.asImageBitmap(), stringResource(R.string.pairing_code), Modifier.size(260.dp).clip(RoundedCornerShape(12.dp)))
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.pairing_steps) + "\n\n" +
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

private fun qrBitmap(text: String, size: Int): Bitmap {
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(text, com.google.zxing.BarcodeFormat.QR_CODE, size, size,
        mapOf(com.google.zxing.EncodeHintType.MARGIN to 1))
    val px = IntArray(size * size) { i -> if (m.get(i % size, i / size)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GatewaySubpage(title: Int, onBack: () -> Unit, content: @Composable (Modifier) -> Unit) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background, topBar = {
        TopAppBar(title = { Text(stringResource(title), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.pbx_back)) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface))
    }) { pad -> content(Modifier.padding(pad)) }
}

private fun copy(ctx: Context, text: String) =
    ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("gateway", text))
