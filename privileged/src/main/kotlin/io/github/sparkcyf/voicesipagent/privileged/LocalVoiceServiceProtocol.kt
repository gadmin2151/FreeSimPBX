package io.github.sparkcyf.voicesipagent.privileged

/** Binder handoff between the app and its helper launched by Android's authorized shell. */
object LocalVoiceServiceProtocol {
    const val SHELL_UID = 2000
    const val ATTACH = "attach"
    const val OWNER_UID = "owner_uid"
    const val SERVICE = "service"
    const val APP_LEASE = "app_lease"

    fun authority(applicationId: String) = "$applicationId.voice_access"

    fun validNonce(nonce: String) = NONCE.matches(nonce)

    private val NONCE = Regex("[A-Za-z0-9_-]{43}")
}
