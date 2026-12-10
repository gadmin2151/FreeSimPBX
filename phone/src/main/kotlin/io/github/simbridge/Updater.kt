package io.github.simbridge

import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import io.github.sparkcyf.voicesipagent.voice.GitHubRelease
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Installs SimBridge updates from GitHub without a browser: download the release APK, check it
 * against SHA256SUMS.txt, and hand it to Android's package installer. Android asks once to allow
 * installs from SimBridge; after that, updates install on their own (Android 12+ lets the app
 * that installed itself update without a prompt).
 */
object Updater {
    enum class Phase { IDLE, DOWNLOADING, INSTALLING, NEEDS_TAP, FAILED }
    data class State(val phase: Phase = Phase.IDLE, val progress: Int = 0, val error: String? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    /** The APK this build updates from: the FOSS build stays FOSS. */
    private fun assetName(version: String) =
        if (BuildConfig.FLAVOR == "foss") "SimBridge-FOSS-$version.apk" else "SimBridge-$version.apk"

    /** Downloads and installs [version] in the background. Does nothing while one is running. */
    fun install(ctx: Context, version: String) {
        val p = _state.value.phase
        if (p == Phase.DOWNLOADING || p == Phase.INSTALLING) return
        val app = ctx.applicationContext
        _state.value = State(Phase.DOWNLOADING)
        Thread({
            runCatching {
                val rel = GitHubRelease.latest()
                if (rel.version != version && !GitHubRelease.newer(rel.version, version)) error("release $version not found")
                val apk = GitHubRelease.fetchVerified(rel, assetName(rel.version), File(app.cacheDir, "update/simbridge.apk")) {
                    _state.value = State(Phase.DOWNLOADING, it)
                }
                _state.value = State(Phase.INSTALLING, 100)
                Log.i("update: installing ${rel.version}")
                commit(app, apk)
            }.onFailure {
                Log.w("update: failed", it)
                _state.value = State(Phase.FAILED, error = it.message)
            }
        }, "updater").start()
    }

    private fun commit(ctx: Context, apk: File) {
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            if (Build.VERSION.SDK_INT >= 33) setPackageSource(PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            s.openWrite("simbridge.apk", 0, apk.length()).use { out -> apk.inputStream().use { it.copyTo(out) }; s.fsync(out) }
            val done = PendingIntent.getBroadcast(ctx, id, Intent(ctx, UpdateReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            s.commit(done.intentSender)
        }
    }

    internal fun result(ctx: Context, i: Intent) {
        when (val st = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // First update (or Android wants a confirmation): one tap, from a notification.
                @Suppress("DEPRECATION") val confirm = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                _state.value = State(Phase.NEEDS_TAP)
                val n = Notification.Builder(ctx, Notifier.CH_ALERTS)
                    .setSmallIcon(R.drawable.ic_link)
                    .setContentTitle(ctx.getString(R.string.upd_tap_title))
                    .setContentText(ctx.getString(R.string.upd_tap_text))
                    .setContentIntent(PendingIntent.getActivity(ctx, 17, confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
                    .setAutoCancel(true).build()
                runCatching { ctx.getSystemService(android.app.NotificationManager::class.java).notify(Notifier.ID_UPDATE, n) }
                // In the app right now: show Android's confirmation straight away.
                runCatching { ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            PackageInstaller.STATUS_SUCCESS -> { Log.i("update: installed"); _state.value = State() }
            else -> {
                val msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "status $st"
                Log.w("update: install failed: $msg")
                _state.value = State(Phase.FAILED, error = msg)
            }
        }
    }
}

/** Receives the package installer's answer for an update. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Updater.result(context, intent)
}
