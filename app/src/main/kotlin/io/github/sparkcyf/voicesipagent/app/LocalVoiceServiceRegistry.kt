package io.github.sparkcyf.voicesipagent.app

import android.os.Binder
import android.os.IBinder
import android.os.SystemClock
import android.util.Base64
import io.github.sparkcyf.voicesipagent.privileged.IPrivilegedService
import io.github.sparkcyf.voicesipagent.privileged.LocalVoiceServiceProtocol as Protocol
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal object LocalVoiceServiceRegistry {
    private data class Pending(val nonce: String, val expiresAt: Long)

    private data class Attachment(
        val binder: IBinder,
        val death: IBinder.DeathRecipient,
        val lease: IBinder,
    )

    private val lock = Any()
    private val random = SecureRandom()
    private val connected = MutableStateFlow<IPrivilegedService?>(null)
    val service: StateFlow<IPrivilegedService?> = connected.asStateFlow()
    private var pending: Pending? = null
    private var attachment: Attachment? = null

    fun prepareStart(): String = synchronized(lock) {
        check(attachment == null) { "The call access service is already running" }
        val bytes = ByteArray(32).also(random::nextBytes)
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING).also {
            pending = Pending(it, SystemClock.elapsedRealtime() + START_TIMEOUT_MS)
        }
    }

    fun cancelStart(nonce: String) {
        synchronized(lock) {
            if (pending?.nonce == nonce) pending = null
        }
    }

    fun stop() {
        val old = synchronized(lock) {
            pending = null
            detach()
        }
        // destroy() exits that process, so the call can return with DeadObjectException.
        runCatching { old?.destroy() }
    }

    fun attach(nonce: String, binder: IBinder): IBinder {
        val request = synchronized(lock) {
            val start = pending ?: throw SecurityException("Voice service start was not requested")
            if (start.nonce != nonce || start.expiresAt <= SystemClock.elapsedRealtime()) {
                throw SecurityException("Voice service start is invalid or expired")
            }
            start
        }

        val helper = IPrivilegedService.Stub.asInterface(binder)
        if (helper.uid != Protocol.SHELL_UID) throw SecurityException("Unexpected voice service UID")
        return synchronized(lock) {
            if (pending !== request || request.expiresAt <= SystemClock.elapsedRealtime() || attachment != null) {
                throw SecurityException("Voice service start is no longer pending")
            }
            val death = IBinder.DeathRecipient {
                synchronized(lock) {
                    if (attachment?.binder === binder) detach()
                }
            }
            val lease = Binder()
            binder.linkToDeath(death, 0)
            attachment = Attachment(binder, death, lease)
            pending = null
            connected.value = helper
            lease
        }
    }

    private fun detach(): IPrivilegedService? {
        val old = connected.value
        val attached = attachment
        attachment = null
        connected.value = null
        if (attached != null) runCatching { attached.binder.unlinkToDeath(attached.death, 0) }
        return old
    }

    private const val START_TIMEOUT_MS = 90_000L
}
