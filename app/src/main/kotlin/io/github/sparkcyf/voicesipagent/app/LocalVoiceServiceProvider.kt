package io.github.sparkcyf.voicesipagent.app

import android.Manifest
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import android.util.Log
import io.github.sparkcyf.voicesipagent.privileged.LocalVoiceServiceProtocol as Protocol

/** Receives only the voice helper Binder for the app's pending authorized start. */
class LocalVoiceServiceProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val app = requireNotNull(context)
        if (Binder.getCallingUid() != Protocol.SHELL_UID) throw SecurityException("Android shell required")
        app.enforceCallingPermission(Manifest.permission.DUMP, "Android shell permission required")
        val params = extras ?: throw SecurityException("Voice service parameters missing")
        if (method != Protocol.ATTACH || arg == null || !Protocol.validNonce(arg) ||
            params.getInt(Protocol.OWNER_UID, -1) != Process.myUid()) {
            throw SecurityException("Invalid voice service handoff")
        }
        val helper = params.getBinder(Protocol.SERVICE) ?: throw SecurityException("Voice service missing")
        val token = Binder.clearCallingIdentity()
        return try {
            Bundle().apply { putBinder(Protocol.APP_LEASE, LocalVoiceServiceRegistry.attach(arg, helper)) }
        } catch (rejected: SecurityException) {
            Log.w("FreeSimPbxVoiceProvider", "Voice helper authorization rejected")
            throw rejected
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = unsupported()

    override fun insert(uri: Uri, values: ContentValues?): Uri? = unsupported()

    override fun update(uri: Uri, values: ContentValues?, selection: String?,
        selectionArgs: Array<out String>?): Int = unsupported()

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = unsupported()

    override fun getType(uri: Uri): String? = unsupported()

    private fun unsupported(): Nothing = throw UnsupportedOperationException("Voice service handoff only")
}
