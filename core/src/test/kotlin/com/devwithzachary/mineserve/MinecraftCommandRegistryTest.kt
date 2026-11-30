package com.devwithzachary.mineserve

import com.devwithzachary.mineserve.util.MinecraftCommandRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MinecraftCommandRegistryTest {

    @Test
    fun nonSlashInputReturnsEmpty() {
        assertTrue(MinecraftCommandRegistry.getSuggestions("say hello").isEmpty())
        assertTrue(MinecraftCommandRegistry.getSuggestions("   ").isEmpty())
    }

    @Test
    fun rootSlashMatchesCommands() {
        val suggestions = MinecraftCommandRegistry.getSuggestions("/ga")
        assertEquals(listOf("/gamemode"), suggestions)
    }

    @Test
    fun subcommandsMatchCaseInsensitively() {
        assertEquals(listOf("set ", "add ", "query "), MinecraftCommandRegistry.getSuggestions("/TIME "))
        assertEquals(listOf("day"), MinecraftCommandRegistry.getSuggestions("/time set d"))
    }

    @Test
    fun onlinePlayersCompleteForPlayerCommands() {
        val suggestions = MinecraftCommandRegistry.getSuggestions("/kick Al", listOf("Alex", "Steve"))
        assertEquals(listOf("Alex"), suggestions)
    }

    @Test
    fun applySuggestionFormatsCommandsSubcommandsAndPlayers() {
        assertEquals("/gamemode ", MinecraftCommandRegistry.applySuggestion("/ga", "/gamemode"))
        assertEquals("/time set day", MinecraftCommandRegistry.applySuggestion("/time set d", "day"))
        assertEquals("/kick Alex ", MinecraftCommandRegistry.applySuggestion("/kick Al", "Alex"))
    }
}
