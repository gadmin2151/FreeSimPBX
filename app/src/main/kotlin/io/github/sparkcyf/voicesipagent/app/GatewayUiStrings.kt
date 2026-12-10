package io.github.sparkcyf.voicesipagent.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import io.github.sparkcyf.voicesipagent.privileged.CallAccess
import io.github.sparkcyf.voicesipagent.privileged.ShizukuConnector.State

internal fun hasPhonePermissions(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED &&
        context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED

internal fun shizukuStatus(state: State): Int = when (state) {
    State.STOPPED -> R.string.gateway_helper_idle
    State.SHIZUKU_NOT_RUNNING -> R.string.shizuku_not_running
    State.PERMISSION_REQUIRED -> R.string.gateway_shizuku_permission
    State.PERMISSION_DENIED -> R.string.gateway_shizuku_denied
    State.BINDING -> R.string.gateway_helper_connecting
    State.CONNECTED -> R.string.running
    State.ERROR -> R.string.gateway_helper_error
}

internal fun shizukuHint(state: State): Int = when (state) {
    State.PERMISSION_REQUIRED, State.PERMISSION_DENIED -> R.string.gateway_shizuku_grant_hint
    State.BINDING -> R.string.gateway_shizuku_binding_hint
    State.ERROR -> R.string.gateway_shizuku_retry_hint
    else -> R.string.shizuku_needed
}

internal fun sipStatus(health: HealthState, settings: GatewaySettings): Int = when {
    !settings.takeover -> R.string.gateway_disabled
    health.sip.ready && settings.serverMode -> R.string.gateway_client_registered
    health.sip.ready -> R.string.gateway_pbx_registered
    !settings.sipConfigured -> R.string.gateway_sip_not_configured
    health.sip.detail.startsWith("start failed:") || health.sip.detail == "no enabled SIP transport" -> R.string.gateway_sip_start_error
    health.sip.detail.startsWith("registration failed:") -> R.string.gateway_sip_registration_error
    settings.serverMode -> R.string.gateway_wait_client
    else -> R.string.gateway_wait_external_pbx
}

internal fun callStatus(context: Context, health: HealthState, settings: GatewaySettings): Int = when {
    !settings.takeover -> R.string.gateway_disabled
    health.dialerChangeRunning -> R.string.runtime_changing_dialer
    health.dialerChangePending && !health.dialerChangeAcquire -> R.string.runtime_wait_restore
    health.dialerChangePending -> R.string.runtime_wait_default
    health.callAccessReady -> R.string.ready
    !hasPhonePermissions(context) -> R.string.gateway_phone_permission_missing
    health.effectiveCallAccess == CallAccess.DIALER && !health.holdsDialer -> R.string.gateway_dialer_required
    health.shizuku != State.CONNECTED -> R.string.gateway_wait_helper
    else -> R.string.gateway_call_access_check
}

internal fun audioStatus(health: HealthState, settings: GatewaySettings): Int = when {
    !settings.takeover -> R.string.gateway_disabled
    health.audioReady -> R.string.ready
    health.shizuku != State.CONNECTED -> R.string.gateway_wait_helper
    health.privileged == null -> R.string.setting_up
    else -> R.string.gateway_audio_check_method
}

internal fun accessMethod(mode: Int): Int = when (mode) {
    CallAccess.DIALER -> R.string.gateway_call_dialer
    CallAccess.COMPANION -> R.string.gateway_call_companion
    else -> R.string.gateway_auto
}
