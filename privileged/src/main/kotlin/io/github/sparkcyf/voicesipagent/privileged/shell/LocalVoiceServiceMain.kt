package io.github.sparkcyf.voicesipagent.privileged.shell

import android.Manifest
import android.app.ActivityManager
import android.content.AttributionSource
import android.content.Context
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.util.Log
import io.github.sparkcyf.voicesipagent.privileged.LocalVoiceServiceProtocol as Protocol
import java.lang.reflect.InvocationTargetException
import kotlin.system.exitProcess

/** Entry point invoked by app_process after the user authorizes Android debugging. */
object LocalVoiceServiceMain {
    @JvmStatic
    fun main(args: Array<String>) {
        if (Process.myUid() != Protocol.SHELL_UID || args.size != 2 || !Protocol.validNonce(args[1])) {
            exitProcess(1)
        }

        var service: PrivilegedService? = null
        var stage = "context"
        try {
            val (packageName, nonce) = args
            if (Looper.myLooper() == null) Looper.prepareMainLooper()
            val system = systemContext()
            val owner = system.createPackageContext(packageName, Context.CONTEXT_RESTRICTED)
            check(owner.applicationInfo.uid >= Process.FIRST_APPLICATION_UID &&
                UserHandle.getUserHandleForUid(owner.applicationInfo.uid) == Process.myUserHandle() &&
                owner.applicationInfo.packageName == packageName &&
                owner.applicationInfo.sourceDir == System.getenv("CLASSPATH")) { "Invalid helper owner APK" }

            stage = "provider"
            val authority = Protocol.authority(packageName)
            val provider = checkNotNull(system.packageManager.resolveContentProvider(authority, 0)) { "Voice provider missing" }
            check(provider.packageName == packageName && provider.applicationInfo.uid == owner.applicationInfo.uid &&
                provider.readPermission == Manifest.permission.DUMP && provider.writePermission == Manifest.permission.DUMP) {
                "Invalid voice provider"
            }

            val helper = PrivilegedService(owner)
            service = helper
            val params = Bundle().apply {
                putInt(Protocol.OWNER_UID, owner.applicationInfo.uid)
                putBinder(Protocol.SERVICE, helper.asBinder())
            }
            stage = "handoff"
            val reply = attach(authority, nonce, params)
            val lease = checkNotNull(reply?.getBinder(Protocol.APP_LEASE)) { "App did not accept the helper" }
            lease.linkToDeath({
                Binder.clearCallingIdentity()
                runCatching { helper.destroy() }
                exitProcess(0)
            }, 0)
            if (lease.isBinderAlive) Looper.loop()
        } catch (e: Exception) {
            // Never write the handoff nonce to logcat. Remote exceptions can include request data.
            val cause = (e as? InvocationTargetException)?.targetException ?: e
            Log.w(TAG, "The app could not start its voice helper ($stage, ${cause.javaClass.simpleName})")
        } finally {
            // Also closes an audio lease if the app dies before linkToDeath is registered.
            runCatching { service?.closeCallAudio() }
        }
        exitProcess(1)
    }

    private fun systemContext(): Context {
        val activityThread = Class.forName("android.app.ActivityThread")
        val thread = activityThread.getMethod("currentActivityThread").invoke(null)
            ?: activityThread.getMethod("systemMain").invoke(null)
        return activityThread.getMethod("getSystemContext").invoke(thread) as Context
    }

    private fun attach(authority: String, nonce: String, params: Bundle): Bundle? {
        // A shell app_process has no registered application thread. Android's own `content`
        // shell tool acquires providers through the permission-gated external entry point.
        val manager = ActivityManager::class.java.getMethod("getService").invoke(null)
        val managerType = Class.forName("android.app.IActivityManager")
        val token = Binder()
        val holder = checkNotNull(managerType.getMethod("getContentProviderExternal", String::class.java,
            Int::class.javaPrimitiveType, IBinder::class.java, String::class.java)
            .invoke(manager, authority, PRIMARY_USER, token, TAG)) { "Voice provider unavailable" }
        try {
            val provider = checkNotNull(holder.javaClass.getField("provider").get(holder)) { "Voice provider absent" }
            val source = AttributionSource.Builder(Protocol.SHELL_UID).setPackageName(ShellEnv.SHELL_PACKAGE).build()
            return Class.forName("android.content.IContentProvider")
                .getMethod("call", AttributionSource::class.java, String::class.java, String::class.java,
                    String::class.java, Bundle::class.java)
                .invoke(provider, source, authority, Protocol.ATTACH, nonce, params) as Bundle?
        } finally {
            runCatching {
                managerType.getMethod("removeContentProviderExternalAsUser", String::class.java,
                    IBinder::class.java, Int::class.javaPrimitiveType)
                    .invoke(manager, authority, token, PRIMARY_USER)
            }
        }
    }

    private const val TAG = "FreeSimPbxVoiceHelper"
    private const val PRIMARY_USER = 0
}
