package io.github.sparkcyf.voicesipagent.app

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import io.github.muntashirakon.adb.AdbAuthenticationFailedException
import io.github.muntashirakon.adb.AdbConnection
import io.github.muntashirakon.adb.AdbPairingRequiredException
import io.github.muntashirakon.adb.LocalPairingConnection
import java.io.IOException
import java.net.Socket
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import javax.security.auth.x500.X500Principal

/** Bootstraps only this app's voice service through Android's user-authorized Wireless debugging. */
internal object LocalVoiceStarter {
    private const val LOOPBACK = "127.0.0.1"
    private const val KEY_ALIAS = "free-sim-pbx-local-voice-rsa-v1"
    private const val ADB_NAME = "Free SIM PBX"
    private const val APPLICATION_ID = "md.idomus.sipsimgateway"
    private const val HELPER = "io.github.sparkcyf.voicesipagent.privileged.shell.LocalVoiceServiceMain"
    private const val PAIRING_TIMEOUT_MS = 15_000L
    private const val START_TIMEOUT_MS = 20_000L
    private val installedApk = Regex("/data/app/[A-Za-z0-9_./~+=\\-]+/base\\.apk")
    private val launchNonce = Regex("[A-Za-z0-9_-]{43}")
    private val requests = Mutex()

    internal fun isSafeInstalledPath(path: String): Boolean = installedApk.matches(path)

    fun hasPairing(context: Context): Boolean = preferences(context).getBoolean("paired", false)

    suspend fun discoverPort(context: Context) = LocalVoiceDiscovery.find(context)

    suspend fun discoverPairingPort(context: Context) = LocalVoiceDiscovery.find(context, pairing = true)

    suspend fun pair(context: Context, pairingPort: Int, code: String) = requests.withLock {
        requirePort(pairingPort)
        require(code.length == 6 && code.all { it in '0'..'9' })
        val completed = withTimeoutOrNull(PAIRING_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val socket = Socket()
                continuation.invokeOnCancellation { runCatching { socket.close() } }
                Dispatchers.IO.dispatch(continuation.context) {
                    val result = runCatching {
                        socket.use {
                            val codeBytes = code.toByteArray(Charsets.US_ASCII)
                            try {
                                LocalPairingConnection.pair(socket, pairingPort, codeBytes, identity(), ADB_NAME)
                                preferences(context).edit().putBoolean("paired", true).apply()
                            } finally {
                                codeBytes.fill(0)
                            }
                        }
                    }
                    continuation.resumeWith(result)
                }
            }
        }
        if (completed == null) throw IOException("Wireless debugging pairing timed out")
    }

    suspend fun start(context: Context, port: Int) = requests.withLock {
        requirePort(port)
        check(hasPairing(context)) { "Pair Wireless debugging before starting voice access" }
        if (LocalVoiceServiceRegistry.service.value != null) return@withLock
        val apk = context.applicationInfo.sourceDir
        if (context.packageName != APPLICATION_ID || !isSafeInstalledPath(apk)) {
            AppLog.w("Call service startup could not verify the installed APK path")
            throw IOException("Could not verify the installed voice service APK path")
        }
        val nonce = LocalVoiceServiceRegistry.prepareStart()
        check(launchNonce.matches(nonce))
        try {
            val completed = withTimeoutOrNull(START_TIMEOUT_MS) {
                runInterruptible(Dispatchers.IO) { launch(context, port, apk, nonce) }
                LocalVoiceServiceRegistry.service.first { it != null }
            }
            if (completed == null) {
                AppLog.w("Call service startup timed out")
                throw IOException("Voice access did not report ready in time")
            }
        } finally {
            LocalVoiceServiceRegistry.cancelStart(nonce)
        }
    }

    private fun launch(context: Context, port: Int, apk: String, nonce: String) {
        var stage = "connection"
        try {
            val identity = identity()
            val connection = AdbConnection.Builder(LOOPBACK, port)
                .setApi(Build.VERSION.SDK_INT)
                .setDeviceName(ADB_NAME)
                .setPrivateKey(identity.privateKey)
                .setCertificate(identity.certificate)
                .build()
            connection.use { adb ->
                if (!adb.connect(6, TimeUnit.SECONDS, true)) throw IOException("Wireless debugging connection timed out")
                stage = "helper launch"
                val marker = "free-sim-pbx-voice-started"
                val command = "CLASSPATH='$apk' nohup /system/bin/app_process /system/bin " +
                    "--nice-name=free-sim-pbx-voice $HELPER $APPLICATION_ID $nonce " +
                    ">/dev/null 2>&1 </dev/null & printf '$marker'"
                adb.open("shell:$command").use { stream ->
                    stage = "helper acknowledgement"
                    val acknowledgement = stream.openInputStream().readNBytes(marker.length)
                    if (!acknowledgement.contentEquals(marker.toByteArray(Charsets.US_ASCII))) {
                        throw IOException("Wireless debugging could not start voice access")
                    }
                }
            }
        } catch (error: Exception) {
            AppLog.w("Call service startup failed at $stage (${error.javaClass.simpleName})")
            if (error is AdbPairingRequiredException || error is AdbAuthenticationFailedException) {
                preferences(context).edit().remove("paired").apply()
            }
            throw error
        }
    }

    private fun requirePort(port: Int) = require(port in 1024..65535)

    private fun preferences(context: Context) = context.getSharedPreferences(KEY_ALIAS, Context.MODE_PRIVATE)

    private fun identity(): KeyStore.PrivateKeyEntry {
        val keystore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!keystore.containsAlias(KEY_ALIAS)) {
            val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore")
            generator.initialize(
                KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(2048)
                    // TLS supplies an already encoded RSA signature block to the platform key.
                    .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PSS, KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setCertificateSubject(X500Principal("CN=$ADB_NAME"))
                    .build(),
            )
            generator.generateKeyPair()
        }
        return keystore.getEntry(KEY_ALIAS, null) as KeyStore.PrivateKeyEntry
    }
}
