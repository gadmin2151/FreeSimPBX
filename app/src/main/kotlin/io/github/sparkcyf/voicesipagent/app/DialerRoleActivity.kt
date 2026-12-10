package io.github.sparkcyf.voicesipagent.app

import android.Manifest
import android.app.KeyguardManager
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import io.github.sparkcyf.voicesipagent.privileged.CallAccess
import rikka.shizuku.Shizuku

internal val phoneRuntimePermissions = listOf(Manifest.permission.CALL_PHONE, Manifest.permission.READ_PHONE_STATE)

/** Role acquisition is confined to explicit UI actions. */
abstract class DialerRoleActivity : ComponentActivity() {
    protected val roleMessage get() = GatewayRuntime.get(this).dialerMessage
    private fun message(value: String) = GatewayRuntime.get(this).showDialerMessage(value)
    private val roleRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val held = getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_DIALER)
        message(when {
            held -> getString(R.string.role_default_now)
            result.resultCode == RESULT_OK -> getString(R.string.role_not_selected)
            else -> getString(R.string.role_cancelled)
        })
        GatewayRuntime.get(this).refreshCallAccess()
    }
    private val permissionHistory by lazy { getSharedPreferences("permission_requests", MODE_PRIVATE) }
    private val enableRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        phoneRequestResult(it, enableOnGrant = true)
    }
    private val phoneRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        phoneRequestResult(it, enableOnGrant = false)
    }
    private val notificationRequest = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        rememberAnsweredPermissions(it)
        GatewayRuntime.get(this).retrySetup()
    }

    protected fun setTakeoverFromUi(on: Boolean) = afterUnlock {
        if (!on) {
            GatewayRuntime.get(this).setTakeover(false)
        } else {
            ensurePhoneAccess(enableOnGrant = true)
        }
    }

    protected fun requestPhoneAccess() = afterUnlock { ensurePhoneAccess(enableOnGrant = false) }

    protected fun requestNotificationAccess() = afterUnlock {
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (hasPermission(permission) || needsPermissionSettings(permission)) {
            val settings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            if (runCatching { startActivity(settings) }.isFailure) openPermissionSettings()
        } else {
            notificationRequest.launch(arrayOf(permission))
        }
    }

    private fun ensurePhoneAccess(enableOnGrant: Boolean) {
        val missing = phoneRuntimePermissions.filterNot(::hasPermission)
        when {
            missing.isEmpty() -> if (enableOnGrant) enableGateway() else GatewayRuntime.get(this).retrySetup()
            missing.all(::needsPermissionSettings) -> openPermissionSettings()
            enableOnGrant -> enableRequest.launch(missing.toTypedArray())
            else -> phoneRequest.launch(missing.toTypedArray())
        }
    }

    private fun phoneRequestResult(answer: Map<String, Boolean>, enableOnGrant: Boolean) {
        rememberAnsweredPermissions(answer)
        GatewayRuntime.get(this).retrySetup()
        if (phoneRuntimePermissions.all(::hasPermission)) {
            if (enableOnGrant) enableGateway()
        } else if (answer.isNotEmpty()) {
            val detail = getString(R.string.voice_permissions_required)
            message(detail)
            Toast.makeText(this, detail, Toast.LENGTH_LONG).show()
        }
    }

    private fun rememberAnsweredPermissions(answer: Map<String, Boolean>) {
        if (answer.isEmpty()) return
        val update = permissionHistory.edit()
        answer.forEach { (permission, granted) -> update.putBoolean(permission, !granted) }
        update.apply()
    }

    private fun needsPermissionSettings(permission: String): Boolean =
        permissionHistory.getBoolean(permission, false) && !shouldShowRequestPermissionRationale(permission)

    private fun openPermissionSettings() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }

    private fun hasPermission(permission: String) =
        checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun enableGateway() {
        val rt = GatewayRuntime.get(this)
        val role = getSystemService(RoleManager::class.java)
        val held = role.isRoleHeld(RoleManager.ROLE_DIALER)
        // Off stops our helper, but an authorized Shizuku server can restart it.
        val helperAvailable = rt.shizuku.service != null || runCatching {
            Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        val needsSystemRequest = !held && !helperAvailable &&
            CallAccess.effective(rt.settings.callAccess, Build.VERSION.SDK_INT, held) == CallAccess.DIALER
        rt.setTakeover(true)
        if (needsSystemRequest) requestDialer()
    }

    protected fun requestDialer() {
        afterUnlock {
            val role = getSystemService(RoleManager::class.java)
            when {
                !role.isRoleAvailable(RoleManager.ROLE_DIALER) -> message(getString(R.string.role_unavailable))
                role.isRoleHeld(RoleManager.ROLE_DIALER) -> GatewayRuntime.get(this).refreshCallAccess()
                GatewayRuntime.get(this).settings.takeover && GatewayRuntime.get(this).shizuku.service != null ->
                    GatewayRuntime.get(this).changeDefaultDialer(true)
                else -> {
                    val rt = GatewayRuntime.get(this)
                    rt.cancelDialerChange()
                    if (rt.rememberDialerForSystemRequest()) runCatching { roleRequest.launch(role.createRequestRoleIntent(RoleManager.ROLE_DIALER)) }
                        .onFailure { message(getString(R.string.role_open_failed)) }
                }
            }
        }
    }

    protected fun switchDialer() = afterUnlock {
        val rt = GatewayRuntime.get(this)
        if (rt.settings.takeover && rt.shizuku.service != null) rt.changeDefaultDialer(false) else chooseDialerInSettings()
    }

    protected fun cancelDialerChange() = afterUnlock { GatewayRuntime.get(this).cancelDialerChange() }

    protected fun chooseDialerInSettings() = afterUnlock {
        GatewayRuntime.get(this).cancelDialerChange()
        val opened = runCatching { startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }.isSuccess
        if (!opened && runCatching { startActivity(Intent(Settings.ACTION_SETTINGS)) }.isFailure) {
            message(getString(R.string.role_restore_in_settings))
        }
    }

    protected fun openConfiguration() = afterUnlock {
        startActivity(Intent(this, MainActivity::class.java))
    }

    private fun afterUnlock(action: () -> Unit) {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (!keyguard.isKeyguardLocked) { action(); return }
        keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() = action()
            override fun onDismissCancelled() { message(getString(R.string.role_unlock)) }
            override fun onDismissError() { message(getString(R.string.role_unlock)) }
        })
    }

    override fun onResume() {
        super.onResume()
        GatewayRuntime.get(this).retrySetup()
    }
}
