package com.devwithzachary.mineserve.desktop

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DesktopHostTelemetryTest {

    @Test
    fun `selectPreferredLanAddress skips docker and virtual bridges in favor of real LAN`() {
        val selected = DesktopHostTelemetry.selectPreferredLanAddress(
            listOf(
                "br-abc123" to "172.18.0.1",
                "docker0" to "172.17.0.1",
                "tailscale0" to "100.64.0.12",
                "enp3s0" to "192.168.1.42"
            )
        )
        assertEquals("192.168.1.42", selected)
    }

    @Test
    fun `selectPreferredLanAddress falls back to virtual interface only when no physical interface exists`() {
        val selected = DesktopHostTelemetry.selectPreferredLanAddress(
            listOf("docker0" to "172.17.0.1")
        )
        assertEquals("172.17.0.1", selected)
        assertNull(DesktopHostTelemetry.selectPreferredLanAddress(listOf("lo" to "127.0.0.1")))
    }
}
