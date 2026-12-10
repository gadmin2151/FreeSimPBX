package io.github.sparkcyf.voicesipagent.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.os.Bundle
import android.os.Build
import android.telecom.TelecomManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.app.role.RoleManager
import android.Manifest
import android.app.NotificationManager
import io.github.sparkcyf.voicesipagent.gateway.BridgeSession
import io.github.sparkcyf.voicesipagent.gateway.BusyPolicy
import io.github.sparkcyf.voicesipagent.gateway.CallBridge
import io.github.sparkcyf.voicesipagent.gateway.EchoEndpoint
import io.github.sparkcyf.voicesipagent.gateway.GatewayConfig
import io.github.sparkcyf.voicesipagent.privileged.HealthKeys
import io.github.sparkcyf.voicesipagent.privileged.AudioMethod
import io.github.sparkcyf.voicesipagent.privileged.CallAccess
import io.github.sparkcyf.voicesipagent.privileged.DialerRoleResult
import io.github.sparkcyf.voicesipagent.privileged.CallAccessRequirements
import io.github.sparkcyf.voicesipagent.privileged.ShizukuConnector
import io.github.sparkcyf.voicesipagent.sip.SipAccount
import io.github.sparkcyf.voicesipagent.sip.SipConfig
import io.github.sparkcyf.voicesipagent.sip.SipLog
import io.github.sparkcyf.voicesipagent.sip.SipUserAgent
import io.github.sparkcyf.voicesipagent.sip.TlsSettings
import io.github.sparkcyf.voicesipagent.sip.LanSourceFilter
import io.github.sparkcyf.voicesipagent.sip.SrtpMode
import io.github.sparkcyf.voicesipagent.sip.media.AudioCodec
import io.github.sparkcyf.voicesipagent.telephony.CellularEndpoint
import io.github.sparkcyf.voicesipagent.telephony.CallSnapshot
import io.github.sparkcyf.voicesipagent.telephony.GatewayInCallService
import io.github.sparkcyf.voicesipagent.voice.CallEndpoint
import io.github.sparkcyf.voicesipagent.voice.CallLeg
import io.github.sparkcyf.voicesipagent.voice.EndpointStatus
import io.github.sparkcyf.voicesipagent.voice.HangupCause
import io.github.sparkcyf.voicesipagent.voice.LegState
import io.github.sparkcyf.voicesipagent.voice.MediaPort
import io.github.sparkcyf.voicesipagent.voice.Party
import io.github.sparkcyf.voicesipagent.voice.PcmFormat
import io.github.sparkcyf.voicesipagent.voice.VoiceFormat
import io.github.sparkcyf.voicesipagent.voice.redactNumber
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.TimeUnit
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor

enum class SipEchoState {
    IDLE, RINGING, ECHOING, FINISHED, NO_ANSWER, FAILED, CANCELLED;

    val active get() = this == RINGING || this == ECHOING
}

data class HealthState(
    val shizuku: ShizukuConnector.State = ShizukuConnector.State.SHIZUKU_NOT_RUNNING,
    val shizukuDetail: String = "",
    /** Null until the privileged service has reported. */
    val privileged: Map<String, Boolean>? = null,
    val privilegedDetail: String = "",
    val sip: EndpointStatus = EndpointStatus(false, "not configured"),
    val inboundSipReady: Boolean = false,
    val sipEcho: SipEchoState = SipEchoState.IDLE,
    val registeredExtensions: Set<String> = emptySet(),
    val sipUdpPort: Int? = null,
    val sipTlsPort: Int? = null,
    val takeover: Boolean = true,
    /** Takeover was switched off during a call; it takes effect when that call ends. */
    val takeoverOffPending: Boolean = false,
    val takeoverOnPending: Boolean = false,
    val inCallServiceBound: Boolean = false,
    val loopbackTest: Boolean = false,
    val session: String? = null,
    val lastSetupLog: String = "",
    val holdsDialer: Boolean = false,
    val dialerRoleAvailable: Boolean = false,
    val effectiveCallAccess: Int = CallAccess.AUTO,
    val callAccessReady: Boolean = false,
    val phonePermissionGranted: Boolean = false,
    val notificationsEnabled: Boolean = false,
    val audioReady: Boolean = false,
    val cellularReady: Boolean = false,
    val readinessDetail: String = "Checking gateway setup",
    val calls: CallSnapshot = CallSnapshot(),
    val settingsPending: Boolean = false,
    val dialerChangePending: Boolean = false,
    val dialerChangeRunning: Boolean = false,
    val dialerChangeFailed: Boolean = false,
    val dialerChangeAcquire: Boolean = false,
) {
    val privilegedReady: Boolean
        get() = callAccessReady && audioReady && shizuku == ShizukuConnector.State.CONNECTED

    /** Takeover needs persistence even before setup; a retained dialer role needs a reminder. */
    val needsForegroundService: Boolean
        get() = takeover || holdsDialer || session != null || calls.owned > 0
}

/**
 * Owns every long-lived component and wires them together:
 * The built-in call access service supplies cellular readiness. Settings drive SIP and the call bridge.
 * The bridge's B side is the SIP UA normally, or [EchoEndpoint] in loopback-test mode.
 * Switching takeover off withdraws companion access and SIP, then restores the previous dialer
 * unless the user chose to retain the role. Role-qualified recovery components stay enabled.
 */
class GatewayRuntime private constructor(context: Context) {
    private val app = context.applicationContext
    private val worker = newWorker()
    @Volatile private var boostedSession: Any? = null
    private val settingsStore = SettingsStore(app)
    private val _settings = MutableStateFlow(settingsStore.load())
    val settingsFlow: StateFlow<GatewaySettings> = _settings
    val settings: GatewaySettings get() = _settings.value

    // Service entry points can run before the worker initializes. Use the actual saved switch and
    // role immediately so opening the app or receiving BOOT_COMPLETED cannot flash an idle notification.
    private val _health = MutableStateFlow(run {
        val holds = holdsDialer()
        HealthState(takeover = settings.takeover, holdsDialer = holds,
            phonePermissionGranted = phonePermissionGranted(), notificationsEnabled = notificationsEnabled(),
            effectiveCallAccess = CallAccess.effective(settings.callAccess, Build.VERSION.SDK_INT, holds))
    })
    val health: StateFlow<HealthState> = _health
    private val advertiser by lazy { GatewayAdvertiser(app) }
    val pairing by lazy { Pairing(app) }

    /** New key + password: unpairs all phones. Returns the new password. */
    fun resetPairing(): String {
        val pw = pairing.reset()
        setRegistrarPassword(pw)
        return pw
    }

    fun setLegacyUdp(on: Boolean) = worker.execute {
        if (pairing.legacyUdp == on) return@execute
        pairing.legacyUdp = on
        restartSip()
    }
    private val _dialerMessage = MutableStateFlow("")
    val dialerMessage: StateFlow<String> = _dialerMessage

    internal val shizuku = LocalVoiceConnector { AppLog.i(it) }
    // Cellular audio opens at the rate the phone link negotiated: 16 kHz for HD voice (L16), else 8 kHz.
    private fun audioFormat() = when {
        _health.value.loopbackTest -> PcmFormat.WIDEBAND
        (sip as? SipUserAgent)?.activeCallRate() == 16000 -> PcmFormat.WIDEBAND
        else -> PcmFormat.NARROWBAND
    }

    val cellular = CellularEndpoint(app,
        PrivilegedAudioOpener(shizuku, { settings.audioMethod }, { settings.muteEarpiece }, ::audioFormat),
        logger = { AppLog.i(it) },
    )
    /** Built-in SIP user agent. */
    @Volatile private var sip: CallEndpoint? = null
    private val sipAgent: SipUserAgent? get() = sip as? SipUserAgent
    private val _battery = MutableStateFlow(BatteryInfo.read(app))
    val battery: StateFlow<BatteryInfo.State?> = _battery
    private var bridge: CallBridge? = null
    private var echo: EchoEndpoint? = null
    private var sipEchoLeg: CallLeg? = null
    private var sipEchoThread: Thread? = null
    private val sipEchoListener: CallLeg.Listener = object : CallLeg.Listener {
        override fun onStateChanged(leg: CallLeg, state: LegState) = updateSipEcho(leg)
        override fun onMediaChanged(leg: CallLeg, media: MediaPort?) = updateSipEcho(leg)
    }
    private var started = false
    private var pendingSettings: GatewaySettings? = null
    private var restartPending = false
    private var loopbackPending: Boolean? = null
    private var setupPending = false
    private var foregroundRequested: Boolean? = null
    private var serviceToken: Any? = null
    private var foregroundRunning = false
    private val gatewayEnabled get() = foregroundRunning && _health.value.takeover
    private var pendingDialerChange: DialerChange? = null
    private var dialerRetry: ScheduledFuture<*>? = null
    private var healthCheck: ScheduledFuture<*>? = null
    @Volatile private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val dialerHandoffStore = DialerHandoffStore(app)
    private val dialerHandoff = DialerHandoff(app.packageName, dialerHandoffStore, object : DialerHandoff.Backend {
        private fun service() = shizuku.service ?: error("Call access service not connected. Use system dialer selection.")
        override fun state() = DialerRoleResult.fromBundle(service().dialerState()).let {
            it.state ?: error(it.message.ifEmpty { "Could not read the default dialer." })
        }
        override fun acquire(expectedHolder: String) = DialerRoleResult.fromBundle(service().becomeDefaultDialer(expectedHolder))
        override fun restore(previousHolder: String) = DialerRoleResult.fromBundle(service().restoreDefaultDialer(previousHolder))
    })
    private val takeoverControl = TakeoverControl(object : TakeoverControl.Host {
        override val enabled get() = _health.value.takeover
        override val active get() = hasActiveWork()
        override val needsDialer get() = _health.value.effectiveCallAccess == CallAccess.DIALER
        override val holdsDialer get() = _health.value.holdsDialer
        override val keepDialer get() = settings.keepDefaultDialer
        override fun saveEnabled(on: Boolean) {
            if (settings.takeover != on) {
                settingsStore.save(settings.copy(takeover = on).also { _settings.value = it })
            }
        }
        override fun cancelDialerChange() = clearDialerChange()
        override fun prepareDialerChange(acquire: Boolean) = prepareDialerChangeRequest(acquire)
        override fun showPending(on: Boolean?) {
            _health.update { it.copy(takeoverOffPending = on == false, takeoverOnPending = on == true) }
        }
        override fun applyEnabled() = applyTakeover()
    })

    private val sipLog = object : SipLog {
        override fun info(msg: String) = AppLog.i("sip: $msg")
        override fun warn(msg: String, t: Throwable?) = AppLog.w("sip: $msg", t)
    }
    fun start() = worker.execute {
        if (started) return@execute
        started = true
        watchBattery()
        cellular.onCallsChanged = { snapshot ->
            _health.update { it.copy(calls = snapshot, inCallServiceBound = CellularEndpoint.isInCallServiceBound) }
            worker.execute {
                if (snapshot.count > 0) finishSipEcho(SipEchoState.CANCELLED, HangupCause.NORMAL)
                syncForegroundService()
                if (!cellular.hasCalls && _health.value.session == null) applyDeferredChanges()
            }
        }
        AppLog.i("runtime starting ($settings)")
        cellular.inboundRouteAvailable = {
            _health.value.loopbackTest || sipAgent?.hasInboundDestination() == true
        }
        cellular.simResolver = object : io.github.sparkcyf.voicesipagent.telephony.CellularEndpoint.SimResolver {
            @android.annotation.SuppressLint("MissingPermission")
            override fun slotOf(handle: android.telecom.PhoneAccountHandle?): Int? {
                if (handle == null || !Sims.dual(app)) return null
                val sub = runCatching { app.getSystemService(android.telephony.TelephonyManager::class.java).getSubscriptionId(handle) }.getOrNull() ?: return null
                return Sims.slotForSubId(app, sub)
            }
            @android.annotation.SuppressLint("MissingPermission")
            override fun handleFor(slot: Int): android.telecom.PhoneAccountHandle? {
                val sub = Sims.subIdForSlot(app, slot) ?: return null
                val tm = app.getSystemService(android.telephony.TelephonyManager::class.java)
                return runCatching { app.getSystemService(android.telecom.TelecomManager::class.java).callCapablePhoneAccounts }
                    .getOrDefault(emptyList()).firstOrNull { h -> runCatching { tm.getSubscriptionId(h) }.getOrNull() == sub }
            }
        }
        shizuku.addListener { state, svc ->
            val detail = shizuku.detail
            worker.execute {
                if (shizuku.state != state || shizuku.service !== svc) return@execute
                _health.update { it.copy(shizuku = state, shizukuDetail = detail) }
                if (state == ShizukuConnector.State.CONNECTED && svc != null) {
                    if (pendingDialerChange?.acquire == true) attemptDialerChange()
                    runSetup()
                } else {
                    updatePrivileged(null, detail)
                }
            }
        }
        configureCallAccess()
        _health.update { it.copy(takeover = settings.takeover) }
        updateReadiness()
        if (!_health.value.takeover) shizuku.stop()
    }

    /** Track ownership before promotion so destruction also cancels a failed start. */
    internal fun onServiceCreated(service: Any) = worker.execute {
        serviceToken = service
        foregroundRunning = false
    }

    /** Called only after startForeground succeeds. All gateway work stays off the main thread. */
    internal fun onForegroundStarted(service: Any) = worker.execute {
        if (serviceToken !== service) return@execute
        foregroundRunning = true
        foregroundRequested = true
        startGateway()
        updateReadiness()
    }

    internal fun onForegroundStopped(service: Any) = worker.execute {
        if (serviceToken !== service) return@execute
        serviceToken = null
        foregroundRunning = false
        // Destruction releases resources, never changes roles or immediately restarts the service.
        // An explicit launch or a later switch-on can request it again.
        foregroundRequested = _health.value.needsForegroundService
        if (pendingDialerChange != null) clearDialerChange()
        stopGateway()
        configureCallAccess()
        updateReadiness()
    }

    private fun startGateway() {
        if (!gatewayEnabled || healthCheck != null) return
        configureCallAccess()
        startBackgroundTasks()
        startSip()
        rebuildBridge()
    }

    /** Stop producers before their dependencies; retain the helper for an explicit role handoff. */
    private fun stopGateway() {
        stopBackgroundTasks()
        runCatching { stopBridge() }.onFailure { AppLog.w("bridge cleanup failed", it) }
        runCatching { stopSip(releaseLibrary = true) }.onFailure { AppLog.w("SIP cleanup failed", it) }
        shizuku.service?.let { svc ->
            runCatching { svc.setupCallAccess(app.packageName, false, _health.value.effectiveCallAccess) }
                .onFailure { AppLog.w("companion cleanup failed", it) }
        }
        if (pendingDialerChange == null) runCatching { shizuku.stop() }
            .onFailure { AppLog.w("Call access service cleanup failed", it) }
        _health.update { it.copy(privileged = null, sip = EndpointStatus(false,
            if (it.takeover) "gateway stopped" else "takeover off")) }
    }

    private fun startBackgroundTasks() {
        if (healthCheck != null) return
        worker.allowCoreThreadTimeOut(false)
        shizuku.start()
        watchNetwork()
        // Telecom or helper restarts can disrupt call access. Recheck health and repair companion
        // setup while idle if access is unavailable; a missing override alone does not trigger setup.
        healthCheck = worker.scheduleWithFixedDelay(::periodicCheck, 60, 60, TimeUnit.SECONDS)
    }

    private fun stopBackgroundTasks() {
        healthCheck?.cancel(false)
        healthCheck = null
        dialerRetry?.cancel(false)
        dialerRetry = null
        val callback = networkCallback
        networkCallback = null
        if (callback != null) runCatching {
            app.getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(callback)
        }.onFailure { AppLog.w("network callback cleanup failed", it) }
        setupPending = false
        worker.allowCoreThreadTimeOut(true)
    }

    // ------------------------------------------------------------ privileged setup / health

    fun runSetup() = worker.execute {
        if (!gatewayEnabled) { setupPending = false; return@execute }
        if (hasActiveWork()) {
            setupPending = true
            _health.update { it.copy(settingsPending = true) }
            return@execute
        }
        setupPending = false
        val svc = shizuku.service ?: return@execute updatePrivileged(null, app.getString(R.string.runtime_shizuku_not_connected))
        try {
            refreshRoleState()
            val b = svc.setupCallAccess(app.packageName, _health.value.takeover, _health.value.effectiveCallAccess)
            _health.update { it.copy(lastSetupLog = b.getString("setup_log").orEmpty()) }
            applyHealthBundle(b)
        } catch (e: Exception) {
            AppLog.w("privileged setup failed", e)
            updatePrivileged(null, "setup failed: ${e.message}")
        }
    }

    private fun periodicCheck() {
        if (healthCheck == null) return
        refreshRoleState()
        val svc = shizuku.service ?: return updateReadiness()
        try {
            val b = svc.health(app.packageName)
            applyHealthBundle(b)
            if (_health.value.takeover && _health.value.effectiveCallAccess == CallAccess.COMPANION &&
                !_health.value.callAccessReady && !hasActiveWork()) {
                AppLog.i("health degraded; re-running setup")
                runSetup()
            }
        } catch (e: Exception) {
            AppLog.w("health check failed", e)
        }
        _health.update { it.copy(inCallServiceBound = CellularEndpoint.isInCallServiceBound) }
    }

    private fun applyHealthBundle(b: Bundle) {
        val map = HealthKeys.BOOLEAN_KEYS.associateWith { b.getBoolean(it) }
        updatePrivileged(map, b.getString(HealthKeys.AUDIO_DETAIL).orEmpty())
    }

    private fun updatePrivileged(map: Map<String, Boolean>?, detail: String) {
        _health.update { it.copy(privileged = map, privilegedDetail = detail) }
        updateReadiness()
        if (map != null) AppLog.i("privileged health: ${map.entries.joinToString { "${it.key}=${it.value}" }} $detail")
    }

    private fun holdsDialer() = app.getSystemService(TelecomManager::class.java).defaultDialerPackage == app.packageName

    private fun phonePermissionGranted() = phoneRuntimePermissions.all {
        app.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    private fun notificationsEnabled() = app.getSystemService(NotificationManager::class.java)?.areNotificationsEnabled() == true

    private fun refreshRoleState() {
        val holds = holdsDialer()
        val available = app.getSystemService(RoleManager::class.java).isRoleAvailable(RoleManager.ROLE_DIALER)
        _health.update { it.copy(holdsDialer = holds,
            dialerRoleAvailable = available,
            effectiveCallAccess = CallAccess.effective(settings.callAccess, Build.VERSION.SDK_INT, holds)) }
    }

    private fun configureCallAccess() {
        refreshRoleState()
        cellular.setPreferredDialerService(_health.value.holdsDialer)
        if (!cellular.hasCalls) CellularEndpoint.setCompanionComponentEnabled(app,
            gatewayEnabled && _health.value.effectiveCallAccess == CallAccess.COMPANION && Build.VERSION.SDK_INT >= 31)
        // The dialer activity/UI service remain enabled, including when takeover is off.
    }

    fun refreshCallAccess() = refreshCallAccess(retryForeground = false)

    /** A visible user action can retry a service start that Android previously declined. */
    fun retrySetup() = refreshCallAccess(retryForeground = true)

    private fun refreshCallAccess(retryForeground: Boolean) = worker.execute {
        configureCallAccess()
        updateReadiness(retryForeground = retryForeground)
        // Changing companion registration can change binding. Defer app-controlled setup while
        // Telecom has any call, including calls outside the bridge.
        if (gatewayEnabled) {
            if (retryForeground) shizuku.refresh()
            if (!hasActiveWork()) runSetup() else setupPending = true
        }
    }

    @Suppress("DEPRECATION")
    private fun componentEnabled(type: Class<*>, service: Boolean): Boolean = runCatching {
        val component = ComponentName(app, type)
        val pm = app.packageManager
        val info = if (service) pm.getServiceInfo(component, PackageManager.GET_META_DATA)
            else pm.getActivityInfo(component, 0)
        val setting = pm.getComponentEnabledSetting(component)
        val enabled = setting == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
            (setting == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && info.enabled)
        enabled && info.applicationInfo.enabled && (!service ||
            (info as android.content.pm.ServiceInfo).permission == Manifest.permission.BIND_INCALL_SERVICE)
    }.getOrDefault(false)

    private fun updateReadiness(retryForeground: Boolean = false) {
        refreshRoleState()
        val h = _health.value
        val p = h.privileged
        val callingPermissions = phonePermissionGranted()
        val notificationsEnabled = notificationsEnabled()
        val requirements = CallAccessRequirements(h.effectiveCallAccess, Build.VERSION.SDK_INT,
            h.holdsDialer, h.dialerRoleAvailable,
            componentEnabled(GatewayDialerActivity::class.java, false) && componentEnabled(GatewayDialerService::class.java, true),
            componentEnabled(GatewayInCallService::class.java, true),
            p?.get(HealthKeys.MANAGE_ONGOING_CALLS) == true, p?.get(HealthKeys.COMPANION_OVERRIDE) == true,
            callingPermissions)
        val access = requirements.ready
        val audio = when (settings.audioMethod) {
            AudioMethod.OFFICIAL -> p?.get(HealthKeys.REDIRECT_AUDIO) == true
            AudioMethod.LEGACY -> p?.get(HealthKeys.DIRECT_AUDIO) == true
            else -> p?.get(HealthKeys.DIRECT_AUDIO) == true || p?.get(HealthKeys.REDIRECT_AUDIO) == true
        }
        val detail = when {
            h.dialerChangeRunning -> app.getString(R.string.runtime_changing_dialer)
            h.takeoverOnPending -> app.getString(R.string.runtime_enabling)
            h.takeoverOffPending -> app.getString(R.string.runtime_disabling)
            h.dialerChangePending -> if (h.dialerChangeAcquire)
                app.getString(R.string.runtime_wait_default) else app.getString(R.string.runtime_wait_restore)
            !h.takeover -> if (h.holdsDialer) app.getString(R.string.runtime_off_default) else app.getString(R.string.runtime_off)
            !gatewayEnabled -> app.getString(R.string.runtime_not_running)
            !callingPermissions -> app.getString(R.string.voice_permissions_required)
            h.shizuku != ShizukuConnector.State.CONNECTED -> app.getString(R.string.runtime_shizuku_not_connected)
            !access -> requirements.problem!!
            !audio -> app.getString(R.string.runtime_audio_unavailable, h.privilegedDetail)
            !h.loopbackTest && !h.sip.ready -> app.getString(R.string.runtime_sip_unavailable, h.sip.detail)
            else -> app.getString(R.string.runtime_ready)
        }
        val ready = !h.dialerChangeRunning && gatewayEnabled && access && audio && h.shizuku == ShizukuConnector.State.CONNECTED &&
            (h.loopbackTest || h.sip.ready)
        _health.update {
            it.copy(callAccessReady = access, phonePermissionGranted = callingPermissions,
                notificationsEnabled = notificationsEnabled, audioReady = audio, cellularReady = ready, readinessDetail = detail,
                inboundSipReady = sipAgent?.hasInboundDestination() == true)
        }
        cellular.setReadiness(ready, detail)
        syncForegroundService(retryForeground)
    }

    private fun syncForegroundService(retryForeground: Boolean = false) {
        val h = _health.value
        val needed = h.needsForegroundService
        val explicitStart = retryForeground && needed && !foregroundRunning && serviceToken == null
        if (foregroundRequested == needed && !explicitStart) return
        if (GatewayService.sync(app, h)) foregroundRequested = needed
    }

    private fun hasActiveWork() = cellular.hasCalls || bridge?.session != null || _health.value.session != null

    fun showDialerMessage(message: String) { _dialerMessage.value = message }

    /** Called only from an explicit, unlocked UI action. */
    fun changeDefaultDialer(acquire: Boolean) = worker.execute {
        clearDialerChange()
        prepareDialerChangeRequest(acquire)
        attemptDialerChange()
    }

    private fun clearDialerChange() {
        dialerRetry?.cancel(false)
        dialerRetry = null
        pendingDialerChange = null
        _health.update { it.copy(dialerChangePending = false, dialerChangeFailed = false, dialerChangeAcquire = false) }
        _dialerMessage.value = ""
        if (!_health.value.takeover) shizuku.stop()
    }

    private fun prepareDialerChangeRequest(acquire: Boolean) {
        _health.update { it.copy(dialerChangeAcquire = acquire) }
        try {
            val prepared = if (acquire) {
                // Null can mean an empty role; the helper rechecks the holder before any change.
                val holder = app.getSystemService(TelecomManager::class.java).defaultDialerPackage.orEmpty()
                dialerHandoff.prepareAcquisition(PreviousDialer(android.os.Process.myUid() / 100_000, holder))
            } else dialerHandoff.prepare(false)
            pendingDialerChange = prepared.change
            prepared.result?.let(::finishDialerChange)
        } catch (e: Exception) {
            finishDialerChange(DialerRoleResult(DialerRoleResult.FAILED,
                app.getString(R.string.runtime_prepare_failed, e.message)))
        }
    }

    private fun finishDialerChange(result: DialerRoleResult) {
        clearDialerChange()
        _health.update { it.copy(dialerChangeFailed = result.status == DialerRoleResult.FAILED) }
        _dialerMessage.value = result.message
        AppLog.i("dialer change: ${result.status} ${result.message}")
        refreshCallAccess()
    }

    private fun attemptDialerChange() {
        val change = pendingDialerChange ?: return
        dialerRetry?.cancel(false)
        dialerRetry = null
        if (change.acquire && (!_health.value.takeover || shizuku.service == null)) {
            _health.update { it.copy(dialerChangePending = true) }
            _dialerMessage.value = app.getString(R.string.runtime_wait_shizuku)
            updateReadiness()
            return
        }
        if (hasActiveWork()) { deferDialerChange(); return }
        takeoverControl.applyIfIdle()
        _health.update { it.copy(dialerChangeRunning = true, dialerChangePending = false) }
        val result = try {
            updateReadiness()
            dialerHandoff.execute(change)
        } catch (e: Exception) {
            DialerRoleResult(DialerRoleResult.FAILED, app.getString(R.string.runtime_change_failed, e.message))
        } finally {
            _health.update { it.copy(dialerChangeRunning = false) }
        }
        if (result.deferred) deferDialerChange() else finishDialerChange(result)
        updateReadiness()
    }

    private fun deferDialerChange() {
        if (!_health.value.takeover) {
            finishDialerChange(DialerRoleResult(DialerRoleResult.FAILED,
                app.getString(R.string.runtime_change_while_off)))
            return
        }
        _health.update { it.copy(dialerChangePending = true) }
        _dialerMessage.value = app.getString(R.string.runtime_wait_calls)
        // Before acquisition our InCallService may not see the other dialer's calls. The helper
        // queries Telecom, including self-managed calls, on each retry and before each command.
        dialerRetry = worker.schedule({ dialerRetry = null; attemptDialerChange() }, 1, TimeUnit.SECONDS)
    }

    fun cancelDialerChange() = worker.execute {
        val wasPending = pendingDialerChange != null
        clearDialerChange()
        if (wasPending) _dialerMessage.value = app.getString(R.string.runtime_change_cancelled)
    }

    /** Public role-dialog fallback still saves a return destination before Android can kill us. */
    fun rememberDialerForSystemRequest(): Boolean {
        val previous = app.getSystemService(TelecomManager::class.java).defaultDialerPackage
            ?: return false.also { showDialerMessage("Could not read the previous dialer. Use system default-app settings.") }
        if (previous == app.packageName) return true
        val saved = dialerHandoffStore.save(PreviousDialer(android.os.Process.myUid() / 100_000, previous))
        if (!saved) showDialerMessage("Could not save the previous dialer; no role change was attempted.")
        return saved
    }

    private fun sipStatus(endpoint: CallEndpoint, status: EndpointStatus) = worker.execute {
        if (sip !== endpoint) return@execute
        val ua = endpoint as SipUserAgent
        val udp = ua.udpPort
        val tls = ua.tlsPort
        _health.update { it.copy(sip = status, registeredExtensions = ua.registeredExtensions, sipUdpPort = udp, sipTlsPort = tls) }
        if (settings.serverMode && tls != null) advertiser.start(tls, udp, pairing.gatewayId)
        else advertiser.stop()
        updateReadiness()
    }

    // ------------------------------------------------------------ SIP

    private fun startSip() {
        if (!gatewayEnabled) return
        stopSip()
        val s = settings
        if (!s.takeover) {
            _health.update { it.copy(sip = EndpointStatus(false, "takeover off")) }
            return
        }
        if (!s.sipConfigured) {
            _health.update { it.copy(sip = EndpointStatus(false, "not configured")) }
            return
        }
        val transport = SipTransport.of(s.sipTransport)
        val srtp = SrtpPolicy.of(s.srtp)
        if (srtp == null) {
            AppLog.w("unknown SRTP policy '${s.srtp}'")
            _health.update { it.copy(sip = EndpointStatus(false, "unknown srtp ${s.srtp}")) }
            return
        }
        if (!s.serverMode && (transport == null || transport != SipTransport.UDP)) {
            AppLog.w("SIP transport '${s.sipTransport}' not supported by the built-in stack (UDP only)")
            _health.update { it.copy(sip = EndpointStatus(false, "transport ${s.sipTransport} unsupported (UDP only)")) }
            return
        }
        try {
            val ep = SipUserAgent(
                SipConfig(
                    account = SipAccount(
                        server = s.server,
                        port = s.port,
                        username = s.username,
                        password = s.password,
                        domain = s.domain.ifBlank { s.server },
                        displayName = "gateway",
                    ),
                    userAgent = "Free SIM PBX",
                    registrarRealm = "Free SIM PBX",
                    localPort = s.localSipPort,
                    serverMode = s.serverMode,
                    registrarLeaseSec = s.registrarLeaseSec,
                    registrarPassword = s.registrarPassword,
                    useRegistrarAccounts = s.serverMode,
                    registrarAccounts = s.registrarAccounts,
                    inboundExtensions = s.inboundExtensions,
                    tls = if (s.serverMode && s.securePairingEnabled) {
                        TlsSettings(pairing.serverContext(), s.localTlsPort)
                    } else null,
                    udpEnabled = !s.serverMode || pairing.legacyUdp,
                    sourceFilter = if (s.serverMode) LanSourceFilter(LanSourceFilter::notMobile) else null,
                    srtp = if (s.serverMode && !pairing.legacyUdp) SrtpMode.REQUIRED else SrtpMode.OPTIONAL,
                    authEveryRequest = true,
                    codecs = if (s.serverMode && pairing.hdVoice) listOf(AudioCodec.L16_16K, AudioCodec.PCMU, AudioCodec.PCMA)
                        else listOf(AudioCodec.PCMU, AudioCodec.PCMA),
                ),
                sipLog,
            )
            ep.addStatusListener { ua, status -> sipStatus(ua, status) }
            sip = ep
            _health.update { it.copy(sip = EndpointStatus(false, "starting SIP")) }
            ep.start()
        } catch (e: Throwable) {
            AppLog.w("SIP start failed", e)
            _health.update { it.copy(sip = EndpointStatus(false, "start failed: ${e.message}")) }
        }
    }

    private fun stopSip(releaseLibrary: Boolean = false) {
        finishSipEcho(SipEchoState.CANCELLED, HangupCause.NORMAL)
        advertiser.stop()
        val previous = sip
        sip = null
        (previous as? SipUserAgent)?.stop()
        _health.update { it.copy(registeredExtensions = emptySet(), sipUdpPort = null, sipTlsPort = null, inboundSipReady = false) }
    }

    private fun refreshSipRegistration() {
        (sip as? SipUserAgent)?.refreshRegistration()
    }

    private fun watchNetwork() {
        if (networkCallback != null) return
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            private var lastAddrs: String? = null
            override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) {
                if (networkCallback !== this) return
                val addrs = lp.linkAddresses.joinToString { it.address.hostAddress.orEmpty() }
                if (addrs != lastAddrs) {
                    if (lastAddrs != null) {
                        AppLog.i("network addresses changed; re-registering")
                        worker.execute {
                            if (networkCallback === this && _health.value.takeover) refreshSipRegistration()
                        }
                    }
                    lastAddrs = addrs
                }
            }
        }
        networkCallback = callback
        cm.registerDefaultNetworkCallback(callback)
    }

    // ------------------------------------------------------------ bridge

    private fun stopBridge() {
        val previous = bridge
        bridge = null
        val previousEcho = echo
        echo = null
        _health.update { it.copy(session = null) }
        try { previous?.stop() } finally { previousEcho?.close() }
    }

    private fun rebuildBridge() {
        stopBridge()
        if (!gatewayEnabled) return
        val s = settings
        cellular.rejectSecondIncoming = s.busyPolicy == BusyPolicy.REJECT
        if (!s.takeover) {
            bridge = null
            AppLog.i("bridge idle: takeover off")
            return
        }
        val loopback = _health.value.loopbackTest
        val sideB: CallEndpoint? = if (loopback) EchoEndpoint(format = audioFormat()).also { echo = it } else sip
        if (sideB == null) {
            bridge = null
            AppLog.i("bridge idle: SIP not configured")
            return
        }
        // In server mode the SIP side dials whichever phone is registered, so the target only has
        // to be non-empty; "phone" is a readable placeholder when no DID/username is configured.
        val inboundTarget = s.inboundTarget.ifBlank { s.username.ifBlank { if (s.serverMode) "phone" else "" } }
        val b = CallBridge(
            sideA = cellular,
            sideB = sideB,
            routeAtoB = { inboundTarget },
            routeBtoA = { leg -> leg.target?.takeIf { it != s.username } },
            config = GatewayConfig(
                cellularInboundTarget = inboundTarget,
                busyPolicy = s.busyPolicy,
                allowedDialPrefixes = s.allowedPrefixes.split(',').map { it.trim() }.filter { it.isNotEmpty() },
            ),
            dialPolicyForA = { n -> if (cellular.isEmergencyNumber(n)) HangupCause.FORBIDDEN else null },
            log = { AppLog.i("bridge: $it") },
        )
        b.addListener { session ->
            // The SIM phone's Wi-Fi radio stays awake while a call is bridged (no power-save bursts).
            if (session.connectedAtMs != null && session.endedAtMs == null && boostedSession != session) {
                boostedSession = session; WifiBoost.acquire(app)
            } else if (session.endedAtMs != null && boostedSession == session) {
                boostedSession = null; WifiBoost.release()
            }
            val description = describe(session)
            worker.execute {
                if (bridge !== b) return@execute
                if (session.endedAtMs == null) finishSipEcho(SipEchoState.CANCELLED, HangupCause.NORMAL)
                _health.update { it.copy(session = description) }
                syncForegroundService()
                if (session.endedAtMs != null && !cellular.hasCalls) applyDeferredChanges()
            }
        }
        bridge = b
        b.start()
        AppLog.i("bridge ready: cellular <-> ${sideB.name}")
    }

    private fun describe(s: BridgeSession): String? {
        if (s.endedAtMs != null) return null
        val out = s.outbound
        return "${s.origin}: ${redactNumber(s.inbound.remote.number)} ${s.inbound.state} -> ${out?.kind} ${out?.state ?: LegState.NEW}"
    }

    // ------------------------------------------------------------ external controls

    fun applySettings(requested: GatewaySettings) = worker.execute { applySettingsOnWorker(requested) }

    fun applyRoutes(inboundTarget: String, extensions: Set<String>?, allowedPrefixes: String, busyPolicy: BusyPolicy) =
        worker.execute {
            applySettingsOnWorker((pendingSettings ?: settings).copy(
                inboundTarget = inboundTarget, inboundExtensions = extensions,
                allowedPrefixes = allowedPrefixes, busyPolicy = busyPolicy,
            ))
        }

    private fun applySettingsOnWorker(requested: GatewaySettings) {
        val current = settings
        val new = requested.copy(
            registrarAccounts = current.registrarAccounts,
            inboundExtensions = requested.inboundExtensions?.intersect(current.registrarAccounts.keys),
        )
        require(new.audioMethod in 0..2 && new.callAccess in 0..2) { "unknown platform setting" }
        if (hasActiveWork()) {
            pendingSettings = new
            _health.update { it.copy(settingsPending = true) }
            AppLog.i("settings will apply after current calls end")
            return
        }
        val old = current
        settingsStore.save(new)
        _settings.value = new
        AppLog.i("settings saved ($new)")
        val withoutSipRestart = old.copy(audioMethod = new.audioMethod, callAccess = new.callAccess,
            muteEarpiece = new.muteEarpiece, sipDebugLog = new.sipDebugLog,
            keepDefaultDialer = new.keepDefaultDialer, inboundTarget = new.inboundTarget,
            inboundExtensions = new.inboundExtensions, allowedPrefixes = new.allowedPrefixes,
            busyPolicy = new.busyPolicy) == new
        if (!withoutSipRestart) {
            startSip()
            rebuildBridge()
        } else {
            sipAgent?.setInboundExtensions(new.inboundExtensions)
            if (old.inboundTarget != new.inboundTarget || old.allowedPrefixes != new.allowedPrefixes ||
                old.busyPolicy != new.busyPolicy) rebuildBridge()
        }
        configureCallAccess()
        runSetup()
        updateReadiness()
    }

    fun addSipAccount(username: String) = editSipAccounts { accounts ->
        if (isSipAccountName(username) && username !in accounts) {
            accounts + (username to Pairing.newPassword())
        } else accounts
    }

    fun changeSipAccountPassword(username: String) = editSipAccounts { accounts ->
        if (username in accounts) accounts + (username to Pairing.newPassword()) else accounts
    }

    fun deleteSipAccount(username: String) = editSipAccounts { accounts -> accounts - username }

    private fun editSipAccounts(edit: (Map<String, String>) -> Map<String, String>) = worker.execute {
        val current = settings
        val accounts = edit(current.registrarAccounts)
        if (accounts == current.registrarAccounts) return@execute
        val selected = current.inboundExtensions?.intersect(accounts.keys)
        val updated = current.copy(registrarAccounts = accounts, inboundExtensions = selected)
        settingsStore.save(updated)
        sipAgent?.updateRegistrarAccounts(accounts)
        sipAgent?.setInboundExtensions(selected)
        _settings.value = updated
        updateReadiness()
        pendingSettings = pendingSettings?.let {
            it.copy(registrarAccounts = accounts, inboundExtensions = it.inboundExtensions?.intersect(accounts.keys))
        }
    }

    /** pjsip info-level logging; takes effect immediately, persisted for the next start. */
    fun setSipDebugLog(on: Boolean) = worker.execute {
        settingsStore.save(settings.copy(sipDebugLog = on).also { _settings.value = it })
        AppLog.i("SIP debug log ${if (on) "on" else "off"}")
    }

    /** Read at each call's audio setup, so no restart is needed. */
    fun setMuteEarpiece(on: Boolean) = worker.execute {
        settingsStore.save(settings.copy(muteEarpiece = on).also { _settings.value = it })
        AppLog.i("earpiece mute ${if (on) "on" else "off"} (from next call)")
    }

    /** UI-only preference; never touches SIP or the bridge. */
    fun setUiLanguage(lang: String) = worker.execute {
        if (lang == settings.uiLanguage) return@execute
        settingsStore.save(settings.copy(uiLanguage = lang).also { _settings.value = it })
    }

    /** Changes the next switch-off, without touching the current call or any queued handoff. */
    fun setKeepDefaultDialer(on: Boolean) = worker.execute {
        settingsStore.save(settings.copy(keepDefaultDialer = on).also { _settings.value = it })
        pendingSettings = pendingSettings?.copy(keepDefaultDialer = on)
    }

    /** The master switch. Switching off mid-call waits for that call to end. */
    fun setTakeover(on: Boolean) = worker.execute {
        refreshRoleState()
        takeoverControl.request(on)
        attemptDialerChange()
        updateReadiness(retryForeground = on)
    }

    private fun applyTakeover() {
        val on = settings.takeover
        _health.update { it.copy(takeover = on, takeoverOffPending = false, takeoverOnPending = false) }
        configureCallAccess()
        if (on) startGateway() else stopGateway()
        // Withdraws or restores the Telecom companion override.
        runSetup()
        updateReadiness()
        AppLog.i(if (on) "call takeover ON" else "call takeover OFF")
    }

    fun setLoopbackTest(on: Boolean) = worker.execute {
        if (hasActiveWork()) { loopbackPending = on; _health.update { it.copy(settingsPending = true) }; return@execute }
        if (_health.value.loopbackTest == on) return@execute
        _health.update { it.copy(loopbackTest = on) }
        AppLog.i("loopback test ${if (on) "ON: inbound cellular calls are answered and echoed" else "OFF"}")
        rebuildBridge()
        updateReadiness()
    }

    /**
     * Rings the registered inbound destinations as if [from] called the SIM. After answer,
     * echoes the SIP client's microphone with a short delay for up to 60 seconds.
     */
    fun testCall(from: String) = worker.execute {
        if (hasActiveWork() || sipEchoLeg != null) return@execute
        val s = sipAgent?.takeIf { it.hasInboundDestination() }
        if (s == null) {
            _health.update { it.copy(sipEcho = SipEchoState.FAILED) }
            return@execute
        }
        val target = if (settings.serverMode) "phone" else settings.inboundTarget.ifBlank { settings.username }
        val leg = s.dial(target, Party(from, "Free SIM PBX test call"))
        sipEchoLeg = leg
        _health.update { it.copy(sipEcho = SipEchoState.RINGING) }
        leg.addListener(sipEchoListener)
        updateSipEcho(leg)
    }

    fun cancelSipEcho() = worker.execute { finishSipEcho(SipEchoState.CANCELLED, HangupCause.NORMAL) }

    private fun updateSipEcho(leg: CallLeg): Unit = worker.execute {
        if (leg !== sipEchoLeg) return@execute
        if (leg.state == LegState.ENDED) {
            val result = when {
                _health.value.sipEcho == SipEchoState.ECHOING -> SipEchoState.FINISHED
                leg.endCause == HangupCause.NO_ANSWER -> SipEchoState.NO_ANSWER
                else -> SipEchoState.FAILED
            }
            finishSipEcho(result)
            return@execute
        }
        val media = leg.media ?: return@execute
        if (leg.state != LegState.CONNECTED || sipEchoThread != null) return@execute
        _health.update { it.copy(sipEcho = SipEchoState.ECHOING) }
        sipEchoThread = Thread({
            val line = ArrayDeque<ShortArray>()
            val frameNs = TimeUnit.MILLISECONDS.toNanos(VoiceFormat.FRAME_MS.toLong())
            val echoFrames = 400 / VoiceFormat.FRAME_MS
            var next = System.nanoTime()
            val end = next + TimeUnit.SECONDS.toNanos(60)
            val result = try {
                while (leg.state == LegState.CONNECTED && leg.media === media && System.nanoTime() < end) {
                    line.addLast(media.readFrame())
                    media.writeFrame(if (line.size > echoFrames) line.removeFirst() else media.format.silence())
                    next += frameNs
                    val wait = next - System.nanoTime()
                    if (wait > 0) TimeUnit.NANOSECONDS.sleep(wait)
                }
                SipEchoState.FINISHED
            } catch (_: InterruptedException) {
                return@Thread
            } catch (e: Exception) {
                AppLog.w("SIP echo failed", e)
                SipEchoState.FAILED
            }
            worker.execute { if (leg === sipEchoLeg) finishSipEcho(result, HangupCause.NORMAL) }
        }, "sip-echo").apply { isDaemon = true; start() }
    }

    private fun finishSipEcho(result: SipEchoState, cause: HangupCause? = null) {
        val leg = sipEchoLeg ?: return
        sipEchoLeg = null
        leg.removeListener(sipEchoListener)
        sipEchoThread?.interrupt()
        sipEchoThread = null
        if (cause != null && leg.state != LegState.ENDED) leg.hangup(cause)
        _health.update { it.copy(sipEcho = result) }
    }

    fun restartSip() = worker.execute {
        if (hasActiveWork()) { restartPending = true; _health.update { it.copy(settingsPending = true) }; return@execute }
        startSip()
        rebuildBridge()
        updateReadiness()
    }

    private fun applyDeferredChanges() {
        if (hasActiveWork()) return
        takeoverControl.applyIfIdle()
        if (pendingDialerChange != null) attemptDialerChange()
        val queued = pendingSettings
        pendingSettings = null
        val restart = restartPending
        restartPending = false
        val loopback = loopbackPending
        loopbackPending = null
        _health.update { it.copy(settingsPending = false) }
        if (queued != null) applySettings(queued.copy(takeover = settings.takeover))
        if (loopback != null) setLoopbackTest(loopback)
        if (restart) restartSip()
        configureCallAccess()
        updateReadiness()
        if (setupPending || queued != null || _health.value.privileged == null ||
            (_health.value.effectiveCallAccess == CallAccess.COMPANION && !_health.value.callAccessReady)) runSetup()
    }

    fun statusReport(): String {
        val h = _health.value
        return buildString {
            appendLine("takeover=${h.takeover} pendingOff=${h.takeoverOffPending} pendingOn=${h.takeoverOnPending} " +
                "keepDefaultDialer=${settings.keepDefaultDialer} muteEarpiece=${settings.muteEarpiece}")
            appendLine("shizuku=${h.shizuku} (${h.shizukuDetail})")
            appendLine("privileged=${h.privileged} ${h.privilegedDetail}")
            appendLine("sip=${h.sip.detail} ready=${h.sip.ready} stack=builtin " +
                "tlsPort=${h.sipTlsPort} udpPort=${h.sipUdpPort} registeredExtensions=${h.registeredExtensions.size} " +
                "hd=${pairing.hdVoice} debugLog=${settings.sipDebugLog}")
            appendLine("cellular=${cellular.status.detail} inCallServiceBound=${CellularEndpoint.isInCallServiceBound} " +
                "service=${CellularEndpoint.boundServiceDescription ?: "none"}")
            appendLine("sdk=${Build.VERSION.SDK_INT} callAccess=${settings.callAccess} effective=${h.effectiveCallAccess} " +
                "defaultDialer=${h.holdsDialer} audioMethod=${settings.audioMethod} audioReady=${h.audioReady}")
            appendLine("dialerChangePending=${h.dialerChangePending} running=${h.dialerChangeRunning} ${_dialerMessage.value}")
            appendLine("calls=${h.calls.summary} settingsPending=${h.settingsPending}")
            appendLine("loopback=${h.loopbackTest} session=${h.session}")
            shizuku.service?.let { appendLine("tap=${runCatching { it.audioStats() }.getOrDefault("?")}") }
        }
    }

    private fun watchBattery() {
        app.registerReceiver(object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context, intent: android.content.Intent) {
                _battery.value = BatteryInfo.read(context)
            }
        }, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
    }

    fun setRegistrarPassword(pw: String) = applySettings(settings.copy(registrarPassword = pw))

    companion object {
        @Volatile private var instance: GatewayRuntime? = null

        internal fun newWorker() = ScheduledThreadPoolExecutor(1) { task ->
            Thread(task, "gateway-runtime").apply { isDaemon = true }
        }.apply {
            removeOnCancelPolicy = true
            setKeepAliveTime(1, TimeUnit.SECONDS)
            allowCoreThreadTimeOut(true)
        }

        fun get(context: Context): GatewayRuntime =
            instance ?: synchronized(this) { instance ?: GatewayRuntime(context).also { instance = it } }
    }
}
