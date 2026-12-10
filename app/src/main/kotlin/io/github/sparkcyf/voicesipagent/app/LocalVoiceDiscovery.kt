package io.github.sparkcyf.voicesipagent.app

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.NetworkInterface
import java.util.Collections
import kotlin.coroutines.resume

/** Discovers a port on this phone only. The starter always connects to IPv4 loopback. */
internal object LocalVoiceDiscovery {
    private const val DISCOVERY_MS = 3_500L

    @Suppress("DEPRECATION")
    suspend fun find(context: Context, pairing: Boolean = false): Int? = withContext(Dispatchers.IO) {
        val nsd = context.getSystemService(NsdManager::class.java) ?: return@withContext null
        val localAddresses = runCatching {
            Collections.list(NetworkInterface.getNetworkInterfaces())
                .flatMap { Collections.list(it.inetAddresses) }.map { it.address }
        }.getOrDefault(emptyList())
        val type = if (pairing) "_adb-tls-pairing._tcp" else "_adb-tls-connect._tcp"
        val candidates = Channel<NsdServiceInfo>(capacity = 16)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) = Unit
            override fun onDiscoveryStopped(serviceType: String) { candidates.close() }
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) { candidates.close() }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) { candidates.close() }
            override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (serviceInfo.serviceType.trimEnd('.') == type) candidates.trySend(serviceInfo)
            }
        }

        try {
            if (runCatching { nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener) }.isFailure) {
                return@withContext null
            }
            withTimeoutOrNull(DISCOVERY_MS) {
                for (candidate in candidates) {
                    val service = resolve(nsd, candidate) ?: continue
                    val addresses = if (Build.VERSION.SDK_INT >= 34) service.hostAddresses else listOfNotNull(service.host)
                    if (service.port in 1024..65535 && addresses.any { host ->
                        host.isLoopbackAddress || localAddresses.any { it.contentEquals(host.address) }
                    }) return@withTimeoutOrNull service.port
                }
                null
            }
        } finally {
            candidates.cancel()
            runCatching { nsd.stopServiceDiscovery(listener) }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolve(nsd: NsdManager, candidate: NsdServiceInfo): NsdServiceInfo? =
        suspendCancellableCoroutine { continuation ->
            val listener = object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) { continuation.resume(null) }
                override fun onServiceResolved(serviceInfo: NsdServiceInfo) { continuation.resume(serviceInfo) }
            }
            try {
                nsd.resolveService(candidate, listener)
            } catch (_: RuntimeException) {
                continuation.resume(null)
            }
        }
}
