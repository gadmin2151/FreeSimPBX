package io.github.sparkcyf.voicesipagent.sip

import io.github.sparkcyf.voicesipagent.sip.media.AudioCodec
import io.github.sparkcyf.voicesipagent.sip.media.Sdp
import io.github.sparkcyf.voicesipagent.voice.CallLeg
import io.github.sparkcyf.voicesipagent.voice.HangupCause
import io.github.sparkcyf.voicesipagent.voice.LegState
import io.github.sparkcyf.voicesipagent.voice.Party
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLContext

class ManagedRegistrarTest {
    private val host = "127.0.0.1"
    private val operatorA = "1001"
    private val operatorB = "1002"
    private val passwordA = "test-operator-a-secret"
    private val passwordB = "test-operator-b-secret"
    private val sharedPassword = "test-legacy-secret"
    private val accounts = mapOf(operatorA to passwordA, operatorB to passwordB)
    private val log = object : SipLog {
        override fun info(msg: String) {}
        override fun warn(msg: String, t: Throwable?) {}
    }

    @Test
    fun selectedRingGroupDoesNotSendCallsToOtherRegisteredExtensions() = withRegistrar(accounts) { registrar, port ->
        val a = client(port, operatorA, passwordA)
        val b = client(port, operatorB, passwordB)
        val arrivalsA = AtomicInteger()
        val legB = AtomicReference<CallLeg>()
        a.setIncomingCallHandler { arrivalsA.incrementAndGet(); it.ring() }
        b.setIncomingCallHandler { legB.set(it); it.ring() }
        try {
            a.start()
            b.start()
            await("both extensions register") { registrar.registeredExtensions == setOf(operatorA, operatorB) }
            registrar.setInboundExtensions(setOf(operatorB))
            assertTrue(registrar.hasInboundDestination())
            val outbound = registrar.dial("support", Party("+15550101"))
            await("selected extension rings") { legB.get() != null }
            legB.get().answer()
            await("selected extension answers") { outbound.state == LegState.CONNECTED }
            assertEquals(0, arrivalsA.get())
            outbound.hangup()
            await("selected call ends") { outbound.state == LegState.ENDED }

            registrar.setInboundExtensions(emptySet())
            assertTrue(!registrar.hasInboundDestination())
            assertEquals(HangupCause.UNAVAILABLE, registrar.dial("support", Party(null)).endCause)
            assertEquals(setOf(operatorA, operatorB), registrar.registeredExtensions)
        } finally {
            a.stop(500)
            b.stop(500)
        }
    }

    @Test
    fun twoAccountsAtOneIpRingAndUnregisterIndependently() = withRegistrar(accounts) { registrar, port ->
        val a = client(port, operatorA, passwordA)
        val b = client(port, operatorB, passwordB)
        val aLeg = AtomicReference<CallLeg>()
        val bLeg = AtomicReference<CallLeg>()
        a.setIncomingCallHandler { aLeg.set(it); it.ring() }
        b.setIncomingCallHandler { bLeg.set(it); it.ring() }
        try {
            a.start()
            b.start()
            await("both softphones register") { a.status.ready && b.status.ready && registrar.registeredPhones == 2 }

            val call = registrar.dial("support", Party("+15550101"))
            await("both softphones ring") { aLeg.get() != null && bLeg.get() != null }
            assertEquals("+15550101", bLeg.get().remote.number)
            bLeg.get().answer()
            await("first answer wins") { call.state == LegState.CONNECTED && aLeg.get().state == LegState.ENDED }
            assertEquals(HangupCause.ANSWERED_ELSEWHERE, aLeg.get().endCause)
            bLeg.get().hangup()
            await("winner ends the call") { call.state == LegState.ENDED }

            a.stop()
            await("only first account unregisters") { registrar.registeredPhones == 1 }
            bLeg.set(null)
            registrar.dial("support", Party("+15550102"))
            await("second account still receives calls") { bLeg.get()?.remote?.number == "+15550102" }
        } finally {
            a.stop(500)
            b.stop(500)
        }
    }

    @Test
    fun validAccountCanPlaceCallThroughRegistrar() = withRegistrar(accounts) { registrar, port ->
        val sipLeg = AtomicReference<CallLeg>()
        registrar.setIncomingCallHandler { sipLeg.set(it); it.answer() }
        val phone = client(port, operatorA, passwordA)
        try {
            phone.start()
            await("softphone registers") { phone.status.ready }
            val call = phone.dial("+15550123", Party(null))
            await("registered softphone can call") { call.state == LegState.CONNECTED }
            assertEquals("+15550123", sipLeg.get().target)
            call.hangup()
        } finally {
            phone.stop(500)
        }
    }

    @Test
    fun registrationBindsAccountRealmAndRequestUri() = withRegistrar(accounts) { registrar, port ->
        withUdpClient(port) { socket ->
            reject(socket, "REGISTER", operatorA, operatorB)
            reject(socket, "REGISTER", operatorA, operatorA, wrongRealm = true)
            reject(socket, "REGISTER", operatorA, operatorA, wrongUri = true)
            assertEquals(0, registrar.registeredPhones)
        }
    }

    @Test
    fun authorizationCannotPlaceCallAsAnotherAccount() = withRegistrar(accounts) { registrar, port ->
        val calls = AtomicInteger()
        registrar.setIncomingCallHandler { calls.incrementAndGet(); it.answer() }
        val phone = client(port, operatorA, passwordA)
        try {
            phone.start()
            await("source IP already has a registration") { phone.status.ready }
            withUdpClient(port) { socket ->
                reject(socket, "INVITE", operatorB, "+15550123")
                reject(socket, "INVITE", operatorA, "+15550123", wrongUri = true)
            }
            assertEquals(0, calls.get())
        } finally {
            phone.stop(500)
        }
    }

    @Test
    fun emptyManagedRegistrarDoesNotFallBackToSharedPassword() = withRegistrar(emptyMap()) { registrar, port ->
        withUdpClient(port) { socket ->
            reject(socket, "REGISTER", operatorA, operatorA, password = sharedPassword)
            assertEquals(0, registrar.registeredPhones)
        }
    }

    @Test
    fun revokingAccountRemovesOnlyItsRegistrationAndRefusesOldPassword() = withRegistrar(accounts) { registrar, port ->
        val a = client(port, operatorA, passwordA)
        val b = client(port, operatorB, passwordB)
        val incoming = AtomicReference<CallLeg>()
        b.setIncomingCallHandler { incoming.set(it); it.ring() }
        try {
            a.start()
            b.start()
            await("both softphones register") { a.status.ready && b.status.ready && registrar.registeredPhones == 2 }

            registrar.updateRegistrarAccounts(mapOf(operatorB to passwordB))
            await("revoked account loses registration") { registrar.registeredPhones == 1 }
            withUdpClient(port) { socket -> reject(socket, "REGISTER", operatorA, operatorA) }

            registrar.dial("support", Party("+15550103"))
            await("other account receives calls") { incoming.get()?.remote?.number == "+15550103" }
        } finally {
            a.stop(500)
            b.stop(500)
        }
    }

    @Test
    fun udpInviteAdvertisesUdpListenerWhenRegistrarAlsoOffersTls() =
        withRegistrar(accounts, TlsSettings(SSLContext.getDefault(), 0)) { registrar, port ->
            withUdpClient(port) { socket ->
                val callId = UUID.randomUUID().toString()
                val uri = "sip:$host"
                val challenge = exchange(socket, "REGISTER", uri, operatorA, operatorA, callId, 1, "")
                assertEquals(401, challenge.code)
                val digest = checkNotNull(DigestAuth.parseChallenge(checkNotNull(challenge.headers["WWW-Authenticate"])))
                val auth = DigestAuth.authorize(digest, "REGISTER", uri, operatorA, passwordA)
                assertEquals(200, exchange(socket, "REGISTER", uri, operatorA, operatorA, callId, 2, "", auth).code)

                registrar.dial("support", Party("+15550104"))
                val invite = receiveSip(socket) as SipRequest
                assertEquals("INVITE", invite.method)
                assertEquals("UDP", invite.topVia?.transport)
                assertEquals(port, invite.topVia?.port)
                val contact = NameAddr.parse(checkNotNull(invite.headers["Contact"]))?.sipUri
                assertEquals(port, contact?.port)
            }
        }

    private fun withRegistrar(users: Map<String, String>, tls: TlsSettings? = null, block: (SipUserAgent, Int) -> Unit) {
        val registrar = SipUserAgent(SipConfig(
            SipAccount(server = "", username = "gateway", password = ""),
            serverMode = true,
            registrarPassword = sharedPassword,
            useRegistrarAccounts = true,
            registrarAccounts = users,
            tls = tls,
        ), log)
        registrar.start()
        try {
            await("registrar opens UDP listener") { registrar.udpPort != null }
            block(registrar, checkNotNull(registrar.udpPort))
        } finally {
            registrar.stop(500)
        }
    }

    private fun client(port: Int, name: String, password: String): SipUserAgent =
        SipUserAgent(SipConfig(SipAccount(host, port, name, password)), log)

    private fun withUdpClient(port: Int, block: (DatagramSocket) -> Unit) {
        DatagramSocket(0, InetAddress.getByName(host)).use { socket ->
            socket.soTimeout = 2_000
            socket.connect(InetSocketAddress(host, port))
            block(socket)
        }
    }

    private fun reject(
        socket: DatagramSocket,
        method: String,
        from: String,
        to: String,
        wrongRealm: Boolean = false,
        wrongUri: Boolean = false,
        password: String = passwordA,
    ) {
        val callId = UUID.randomUUID().toString()
        val requestUri = if (method == "REGISTER") "sip:$host" else "sip:$to@$host"
        val body = if (method == "INVITE") Sdp.build(1, 1, host, 40000, listOf(0 to AudioCodec.PCMU), 101) else ""
        val challengeResponse = exchange(socket, method, requestUri, from, to, callId, 1, body)
        assertTrue("unauthenticated $method response ${challengeResponse.code}", challengeResponse.code in 400..499)
        if (challengeResponse.code != 401) return
        val challengeHeader = checkNotNull(challengeResponse.headers["WWW-Authenticate"])
        val challenge = checkNotNull(DigestAuth.parseChallenge(challengeHeader))
        val digestChallenge = if (wrongRealm) DigestAuth.Challenge(challenge.params + ("realm" to "unrelated-realm")) else challenge
        val digestUri = if (wrongUri) "sip:unrelated@$host" else requestUri
        val authorization = DigestAuth.authorize(digestChallenge, method, digestUri, operatorA, password)
        val refusal = exchange(socket, method, requestUri, from, to, callId, 2, body, authorization)
        assertTrue("mismatched $method response ${refusal.code}", refusal.code in 400..499)
    }

    private fun exchange(
        socket: DatagramSocket,
        method: String,
        requestUri: String,
        from: String,
        to: String,
        callId: String,
        cseq: Int,
        body: String,
        authorization: String? = null,
    ): SipResponse {
        val headers = SipHeaders().apply {
            add("Via", "SIP/2.0/UDP $host:${socket.localPort};branch=z9hG4bK${callId}_$cseq;rport")
            add("From", "<sip:$from@$host>;tag=test")
            add("To", "<sip:$to@$host>")
            add("Contact", "<sip:$from@$host:${socket.localPort}>")
            add("Call-ID", callId)
            add("CSeq", "$cseq $method")
            add("Max-Forwards", "70")
            if (body.isNotEmpty()) add("Content-Type", "application/sdp")
            if (authorization != null) add("Authorization", authorization)
        }
        val request = SipRequest(method, requestUri, headers).apply { this.body = body.toByteArray() }
        val bytes = request.encode()
        socket.send(DatagramPacket(bytes, bytes.size))
        while (true) {
            val response = receiveSip(socket) as? SipResponse ?: continue
            if (response.callId == callId && response.cseq?.seq == cseq.toLong() && response.code >= 200) return response
        }
    }

    private fun receiveSip(socket: DatagramSocket): SipMessage {
        val buffer = ByteArray(4096)
        val packet = DatagramPacket(buffer, buffer.size)
        socket.receive(packet)
        return checkNotNull(SipParser.parse(buffer, packet.length))
    }

    private fun await(description: String, condition: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(4)
        while (!condition() && System.nanoTime() < deadline) Thread.sleep(10)
        assertTrue(description, condition())
    }
}
