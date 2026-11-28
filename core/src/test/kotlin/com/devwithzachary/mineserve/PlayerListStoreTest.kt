package com.devwithzachary.mineserve

import com.devwithzachary.mineserve.repository.PlayerListStore
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerListStoreTest {

    @Test
    fun offlineAddAndRemovePersistsAllListsCaseInsensitively() {
        val dir = Files.createTempDirectory("player_list_store_test").toFile()
        try {
            assertTrue(PlayerListStore.addWhitelistPlayer(dir, "Steve"))
            assertTrue(PlayerListStore.addWhitelistPlayer(dir, "steve"))
            assertTrue(PlayerListStore.addOp(dir, "Alex", level = 4))
            assertTrue(PlayerListStore.addBannedPlayer(dir, "Griefer", "No griefing"))
            assertTrue(PlayerListStore.addBannedIp(dir, "192.168.1.50", "Spam"))

            val loaded = PlayerListStore.loadPlayerLists(dir)
            assertEquals(listOf("Steve"), loaded.whitelist.map { it.name })
            assertEquals(listOf("Alex"), loaded.ops.map { it.name })
            assertEquals(listOf("Griefer"), loaded.bannedPlayers.map { it.name })
            assertEquals(listOf("192.168.1.50"), loaded.bannedIps.map { it.ip })

            assertTrue(PlayerListStore.removeWhitelistPlayer(dir, "STEVE"))
            assertTrue(PlayerListStore.removeOp(dir, "ALEX"))
            assertTrue(PlayerListStore.removeBannedPlayer(dir, "griefer"))
            assertTrue(PlayerListStore.removeBannedIp(dir, "192.168.1.50"))

            val afterRemove = PlayerListStore.loadPlayerLists(dir)
            assertTrue(afterRemove.whitelist.isEmpty())
            assertTrue(afterRemove.ops.isEmpty())
            assertTrue(afterRemove.bannedPlayers.isEmpty())
            assertTrue(afterRemove.bannedIps.isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun legacyTxtFallbackLoadsAndMirrorsWrites() {
        val dir = Files.createTempDirectory("player_list_txt_test").toFile()
        try {
            val legacyWhitelist = File(dir, "white-list.txt").apply { writeText("Herobrine\n") }
            val legacyOps = File(dir, "ops.txt").apply { writeText("Notch\n") }

            val loaded = PlayerListStore.loadPlayerLists(dir)
            assertEquals(listOf("Herobrine"), loaded.whitelist.map { it.name })
            assertEquals(listOf("Notch"), loaded.ops.map { it.name })

            assertTrue(PlayerListStore.addWhitelistPlayer(dir, "Steve"))
            assertTrue(legacyWhitelist.readText().contains("Steve"))
            assertTrue(PlayerListStore.removeOp(dir, "Notch"))
            assertEquals("", legacyOps.readText().trim())
        } finally {
            dir.deleteRecursively()
        }
    }
}
