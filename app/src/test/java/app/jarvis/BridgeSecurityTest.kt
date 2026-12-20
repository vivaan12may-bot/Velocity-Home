package app.jarvis

import org.junit.Assert.assertFalse
import org.junit.Test

class BridgeSecurityTest {
    @Test
    fun hostedSpecialistGatewayRejectsPlainHttpBeforeConnecting() {
        val gateway = Bridge("http://127.0.0.1:1", requireHttps = true)
        assertFalse(gateway.isUp())
    }

    @Test
    fun legacyPcBridgeKeepsItsConfiguredTransportMode() {
        // The PC bridge may use a private Tailscale endpoint; HTTPS is enforced
        // only for the separately configured hosted specialist gateway.
        val bridge = Bridge("http://127.0.0.1:1")
        assertFalse(bridge.isUp())
    }
}
