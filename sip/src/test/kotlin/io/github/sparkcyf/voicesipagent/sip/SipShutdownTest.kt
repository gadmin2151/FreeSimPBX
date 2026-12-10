package io.github.sparkcyf.voicesipagent.sip

import org.junit.Assert.*
import org.junit.Test
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLContext

class SipShutdownTest {
    private val log = object : SipLog {
        override fun info(msg: String) {}
        override fun warn(msg: String, t: Throwable?) {}
    }

    @Test fun serverStopReleasesBothPortsBeforeReturning() {
        val udpPort = DatagramSocket(0).use { it.localPort }
        val tlsPort = ServerSocket(0).use { it.localPort }
        val config = serverConfig(udpPort, tlsPort)
        repeat(12) {
            val ua = SipUserAgent(config, log)
            try {
                startAndAwait(ua, "waiting for phone to register")
                assertEquals(udpPort, ua.udpPort)
                assertEquals(tlsPort, ua.tlsPort)
            } finally {
                ua.stop()
            }
            assertNull(ua.udpPort)
            assertNull(ua.tlsPort)
            assertEquals("stopped", ua.status.detail)
            DatagramSocket(udpPort).use { udp ->
                ServerSocket().use { tls ->
                    // Use the same TIME_WAIT policy as the gateway's TLS listener.
                    tls.reuseAddress = true
                    tls.bind(InetSocketAddress(tlsPort))
                    assertEquals(udpPort, udp.localPort)
                    assertEquals(tlsPort, tls.localPort)
                }
            }
        }
    }

    @Test fun failedTlsBindClosesUdpAndAgentCanRetry() {
        val udpPort = DatagramSocket(0).use { it.localPort }
        val blocker = ServerSocket(0)
        val tlsPort = blocker.localPort
        val ua = SipUserAgent(serverConfig(udpPort, tlsPort), log)
        try {
            blocker.use {
                startAndAwait(ua, "cannot bind TLS port $tlsPort:")
                assertFalse(ua.status.ready)
                assertNull(ua.udpPort)
                assertNull(ua.tlsPort)
                DatagramSocket(udpPort).use { socket -> assertEquals(udpPort, socket.localPort) }
            }
            startAndAwait(ua, "waiting for phone to register")
            assertEquals(udpPort, ua.udpPort)
            assertEquals(tlsPort, ua.tlsPort)
        } finally {
            ua.stop()
        }
    }

    @Test fun failedUdpBindNamesThePortWithoutOpeningTls() {
        DatagramSocket(0).use { blocker ->
            val tlsPort = ServerSocket(0).use { it.localPort }
            val ua = SipUserAgent(serverConfig(blocker.localPort, tlsPort), log)
            try {
                startAndAwait(ua, "cannot bind UDP port ${blocker.localPort}:")
                assertNull(ua.udpPort)
                assertNull(ua.tlsPort)
                ServerSocket(tlsPort).use { assertEquals(tlsPort, it.localPort) }
            } finally {
                ua.stop()
            }
        }
    }

    @Test fun unregisterTimeoutStillClosesSocketAndCancelsLongTransactionTimers() {
        DatagramSocket(0).use { peer ->
            val ua = SipUserAgent(SipConfig(SipAccount("127.0.0.1", peer.localPort, "test", "test"), localPort = 0), log)
            val ready = CountDownLatch(1)
            val thread = AtomicReference<Thread>()
            ua.addStatusListener { _, status ->
                if (status.detail == "registering") { thread.set(Thread.currentThread()); ready.countDown() }
            }
            try {
                ua.start()
                assertTrue(ready.await(2, TimeUnit.SECONDS))
                val port = ua.transport.localPort
                val lateTask = AtomicInteger()
                ua.schedule(60_000) { lateTask.incrementAndGet() }
                // The local peer deliberately never answers either REGISTER.
                ua.stop(timeoutMs = 50)
                thread.get().join(2000)
                assertFalse(thread.get().isAlive)
                assertFalse(ua.status.ready)
                assertEquals("stopped", ua.status.detail)
                assertEquals(0, lateTask.get())
                DatagramSocket(port).use { assertEquals(port, it.localPort) }
            } finally {
                if (thread.get()?.isAlive == true) ua.stop(timeoutMs = 50)
            }
        }
    }

    private fun serverConfig(udpPort: Int, tlsPort: Int) = SipConfig(
        SipAccount("", username = "gateway", password = ""),
        localPort = udpPort,
        serverMode = true,
        tls = TlsSettings(SSLContext.getDefault(), tlsPort),
    )

    private fun startAndAwait(ua: SipUserAgent, expected: String) {
        val reached = CountDownLatch(1)
        ua.addStatusListener { _, status -> if (status.detail.startsWith(expected)) reached.countDown() }
        ua.start()
        assertTrue("Expected $expected, saw ${ua.status.detail}", reached.await(2, TimeUnit.SECONDS))
    }
}
