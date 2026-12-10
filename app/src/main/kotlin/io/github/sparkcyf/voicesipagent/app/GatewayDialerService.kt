package io.github.sparkcyf.voicesipagent.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.role.RoleManager
import android.content.Intent
import android.telecom.Call
import android.telecom.VideoProfile
import io.github.sparkcyf.voicesipagent.telephony.CellularEndpoint
import io.github.sparkcyf.voicesipagent.telephony.GatewayInCallService
import io.github.sparkcyf.voicesipagent.telephony.telecomState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class LocalCallState { Ringing, Connecting, Active, Held, Ending }
internal enum class LocalCallAction { Answer, Reject, End }
internal data class LocalDialerCall(val id: Long, val state: LocalCallState)

/** The role-qualified UI service shares call ownership with companion mode. */
class GatewayDialerService : GatewayInCallService() {
    override val isDialerService = true
    private data class TrackedCall(val id: Long, val callback: Call.Callback)
    private val tracked = linkedMapOf<Call, TrackedCall>()

    override fun onCreate() {
        super.onCreate()
        activeService = this
        publishLocalCalls()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) = updateNotification()
            override fun onDetailsChanged(call: Call, details: Call.Details) = publishLocalCalls()
        }
        tracked[call] = TrackedCall(nextCallId++, callback)
        call.registerCallback(callback)
        updateNotification()
    }

    override fun onCallRemoved(call: Call) {
        tracked.remove(call)?.callback?.let(call::unregisterCallback)
        super.onCallRemoved(call)
        updateNotification()
    }

    override fun onBringToForeground(showDialpad: Boolean) {
        val live = calls.filter { it.telecomState != Call.STATE_DISCONNECTED }
        if (live.isNotEmpty() && live.all { CellularEndpoint.handlesCall(it) }) return
        runCatching {
            startActivity(Intent(this, GatewayDialerActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }.onFailure { AppLog.w("Could not show dialer recovery screen", it) }
    }

    private fun updateNotification() {
        publishLocalCalls()
        val nm = getSystemService(NotificationManager::class.java)
        val live = calls.filter { it.telecomState != Call.STATE_DISCONNECTED }
        if (live.isEmpty()) { nm.cancel(ID); return }
        val local = live.filterNot { CellularEndpoint.handlesCall(it) }
        val bridged = local.isEmpty()
        val incoming = (if (bridged) live else local).any { it.telecomState == Call.STATE_RINGING }
        val channel = if (bridged) QUIET_CHANNEL else CHANNEL
        if (bridged) nm.createNotificationChannel(NotificationChannel(QUIET_CHANNEL, getString(R.string.notification_relay_calls),
            NotificationManager.IMPORTANCE_MIN).apply { setSound(null, null); enableVibration(false); setShowBadge(false) })
        else nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.notification_cell_call), NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(this, ID, Intent(this, GatewayDialerActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_gateway)
            .setContentTitle(when {
                bridged && incoming -> getString(R.string.notification_ringing_main)
                bridged -> getString(R.string.notification_relay_main)
                incoming -> getString(R.string.notification_incoming_cell)
                else -> getString(R.string.notification_cell_active)
            })
            .setContentText(getString(R.string.notification_recovery))
            .setCategory(Notification.CATEGORY_CALL)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true).setContentIntent(open)
        if (incoming && !bridged) notification.setFullScreenIntent(open, true)
        runCatching { nm.notify(ID, notification.build()) }
            .onFailure { AppLog.w("Could not post call notification", it) }
    }

    override fun onDestroy() {
        if (activeService === this) {
            activeService = null
            shownCalls.value = emptyList()
        }
        tracked.forEach { (call, entry) -> call.unregisterCallback(entry.callback) }
        tracked.clear()
        getSystemService(NotificationManager::class.java).cancel(ID)
        super.onDestroy()
    }

    private fun holdsDialerRole() =
        runCatching { getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_DIALER) }.getOrDefault(false)

    private fun localState(call: Call): LocalCallState? {
        val details = call.details
        if (details.hasProperty(Call.Details.PROPERTY_SELF_MANAGED) ||
            details.hasProperty(Call.Details.PROPERTY_IS_EXTERNAL_CALL) ||
            !CellularEndpoint.canControlLocally(this, call)) return null
        return when (call.telecomState) {
            Call.STATE_RINGING -> LocalCallState.Ringing
            Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_SELECT_PHONE_ACCOUNT -> LocalCallState.Connecting
            Call.STATE_ACTIVE -> LocalCallState.Active
            Call.STATE_HOLDING -> LocalCallState.Held
            Call.STATE_DISCONNECTING -> LocalCallState.Ending
            else -> null
        }
    }

    private fun publishLocalCalls() {
        if (activeService !== this) return
        shownCalls.value = if (holdsDialerRole()) {
            tracked.mapNotNull { (call, entry) -> localState(call)?.let { LocalDialerCall(entry.id, it) } }
                .sortedBy { it.state != LocalCallState.Ringing }
        } else emptyList()
    }

    private fun controlLocalCall(id: Long, action: LocalCallAction) {
        val call = tracked.entries.firstOrNull { it.value.id == id }?.key
        // Call callbacks and UI actions run on the main thread. Resolve the original Call, then
        // check its current state, ownership and the Android role before handing anything to Telecom.
        if (call != null && holdsDialerRole() && call in calls) {
            val state = localState(call)
            runCatching {
                when (action) {
                    LocalCallAction.Answer -> if (state == LocalCallState.Ringing) call.answer(VideoProfile.STATE_AUDIO_ONLY)
                    LocalCallAction.Reject -> if (state == LocalCallState.Ringing) call.reject(false, null)
                    LocalCallAction.End -> if (state == LocalCallState.Active || state == LocalCallState.Held ||
                        state == LocalCallState.Connecting) call.disconnect()
                }
                Unit
            }.onFailure { AppLog.w("Local call action failed: ${it.javaClass.simpleName}") }
        }
        publishLocalCalls()
    }

    companion object {
        private var activeService: GatewayDialerService? = null
        private var nextCallId = 1L
        private val shownCalls = MutableStateFlow<List<LocalDialerCall>>(emptyList())
        internal val localCalls = shownCalls.asStateFlow()

        internal fun refreshLocalCalls() { activeService?.publishLocalCalls() }
        internal fun actOnLocalCall(id: Long, action: LocalCallAction) { activeService?.controlLocalCall(id, action) }

        private const val CHANNEL = "cellular_calls"
        private const val QUIET_CHANNEL = "relayed_calls"
        private const val ID = 2
    }
}
