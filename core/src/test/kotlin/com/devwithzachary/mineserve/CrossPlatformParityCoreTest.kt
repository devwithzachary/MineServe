package com.devwithzachary.mineserve

import com.devwithzachary.mineserve.api.ModrinthApiClient
import com.devwithzachary.mineserve.api.ModrinthVersionFile
import com.devwithzachary.mineserve.api.ModrinthVersionInfo
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.net.portforward.PortForwardProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CrossPlatformParityCoreTest {

    @Test
    fun `modrinthLoader maps geyser and modded engines consistently`() {
        assertEquals("paper", ServerType.BEDROCK_GEYSER.modrinthLoader)
        assertEquals("paper", ServerType.PAPER.modrinthLoader)
        assertEquals("purpur", ServerType.PURPUR.modrinthLoader)
        assertEquals("folia", ServerType.FOLIA.modrinthLoader)
        assertEquals("fabric", ServerType.FABRIC.modrinthLoader)
        assertEquals("forge", ServerType.FORGE.modrinthLoader)
        assertEquals("neoforge", ServerType.NEOFORGE.modrinthLoader)
        assertEquals("velocity", ServerType.VELOCITY.modrinthLoader)
        assertEquals("bungeecord", ServerType.BUNGEECORD.modrinthLoader)
        assertNull(ServerType.VANILLA.modrinthLoader)
        assertNull(ServerType.BEDROCK_BDS.modrinthLoader)
    }

    @Test
    fun `defaultPortForwardProtocol matches server protocol requirements`() {
        assertEquals(PortForwardProtocol.UDP, ServerType.BEDROCK_BDS.defaultPortForwardProtocol)
        assertEquals(PortForwardProtocol.BOTH, ServerType.BEDROCK_GEYSER.defaultPortForwardProtocol)
        assertEquals(PortForwardProtocol.TCP, ServerType.PAPER.defaultPortForwardProtocol)
        assertEquals(PortForwardProtocol.TCP, ServerType.FABRIC.defaultPortForwardProtocol)
    }

    @Test
    fun `selectBestVersion prefers compatible Paper or Spigot build over newer Fabric build`() {
        val fabricNewer = ModrinthVersionInfo(
            id = "v-fabric",
            name = "1.21.4 Fabric",
            versionNumber = "2.0.0-fabric",
            gameVersions = listOf("1.21.4"),
            loaders = listOf("fabric"),
            files = listOf(ModrinthVersionFile("https://example.com/fabric.jar", "mod-fabric.jar", true, 1024L))
        )
        val spigotMatch = ModrinthVersionInfo(
            id = "v-spigot",
            name = "1.21.4 Spigot",
            versionNumber = "2.0.0-spigot",
            gameVersions = listOf("1.21.4"),
            loaders = listOf("spigot"),
            files = listOf(ModrinthVersionFile("https://example.com/spigot.jar", "plugin-spigot.jar", true, 1024L))
        )

        val selected = ModrinthApiClient.selectBestVersion(
            versions = listOf(fabricNewer, spigotMatch),
            loaderFilter = "paper",
            gameVersion = "1.21.4"
        )

        assertEquals("v-spigot", selected?.id)
    }
}
