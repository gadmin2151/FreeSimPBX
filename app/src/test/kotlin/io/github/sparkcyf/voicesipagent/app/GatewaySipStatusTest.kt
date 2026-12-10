package io.github.sparkcyf.voicesipagent.app

import io.github.sparkcyf.voicesipagent.voice.EndpointStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class GatewaySipStatusTest {
    @Test fun occupiedPortsAreReportedAsStartErrors() {
        val settings = GatewaySettings(takeover = true)
        for (detail in listOf("cannot bind UDP port 5062: Address already in use",
            "cannot bind TLS port 5063: Address already in use")) {
            val health = HealthState(sip = EndpointStatus(false, detail))
            assertEquals(R.string.gateway_sip_start_error, sipStatus(health, settings))
        }
        val listening = HealthState(sip = EndpointStatus(false, "waiting for phone to register"))
        assertEquals(R.string.gateway_wait_client, sipStatus(listening, settings))
    }
}
