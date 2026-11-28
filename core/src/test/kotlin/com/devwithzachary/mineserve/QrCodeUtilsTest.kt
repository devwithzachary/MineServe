package com.devwithzachary.mineserve

import com.devwithzachary.mineserve.util.QrCodeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QrCodeUtilsTest {

    @Test
    fun buildBedrockDeepLinkEncodesSpacesAsPercent20() {
        val link = QrCodeUtils.buildBedrockDeepLink("My Survival SMP", "play.example.com", 19132)
        assertEquals("minecraft://?addExternalServer=My%20Survival%20SMP|play.example.com:19132", link)
    }

    @Test
    fun encodeMatrixReturnsSquareMatrixForValidInputAndNullForBlank() {
        assertNull(QrCodeUtils.encodeMatrix("   "))
        val matrix = QrCodeUtils.encodeMatrix("minecraft://?addExternalServer=Test|127.0.0.1:25565")
        assertNotNull(matrix)
        assertTrue(matrix!!.width > 0)
        assertEquals(matrix.width, matrix.height)
    }

    @Test
    fun generateSvgUsesCurrentColorWithoutRawHex() {
        assertEquals("", QrCodeUtils.generateSvg(""))
        val svg = QrCodeUtils.generateSvg("minecraft://?addExternalServer=Test|192.168.1.10:25565")
        assertTrue(svg.startsWith("<svg "))
        assertTrue(svg.endsWith("</svg>"))
        assertTrue(svg.contains("fill=\"currentColor\""))
        assertFalse(svg.contains("#"))
    }

    @Test
    fun buildInviteTextIncludesAddressesAndBedrockLink() {
        val invite = QrCodeUtils.buildInviteText(
            serverName = "Skyblock Hub",
            serverType = "Paper",
            version = "1.21.4",
            host = "play.example.org",
            port = 25565,
            isPublic = true
        )
        assertTrue(invite.contains("Skyblock Hub"))
        assertTrue(invite.contains("Paper (1.21.4)"))
        assertTrue(invite.contains("play.example.org:25565"))
        assertTrue(invite.contains("play.example.org (Port: 25565)"))
        assertTrue(invite.contains("minecraft://?addExternalServer=Skyblock%20Hub|play.example.org:25565"))
    }
}
