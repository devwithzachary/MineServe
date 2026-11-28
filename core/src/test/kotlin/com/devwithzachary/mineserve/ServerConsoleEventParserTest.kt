package com.devwithzachary.mineserve

import com.devwithzachary.mineserve.engine.ConsoleEvent
import com.devwithzachary.mineserve.engine.ConsoleLineBuffer
import com.devwithzachary.mineserve.engine.ServerConsoleEventParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerConsoleEventParserTest {

    @Test
    fun parsesJavaJoinsAndLeavesWithAnsiAndSectionColors() {
        val ansiJoin = "\u001B[33m[20:14:19 INFO]\u001B[0m \u001B[33mSteve\u001B[0m joined the game"
        assertEquals(listOf(ConsoleEvent.PlayerJoined("Steve")), ServerConsoleEventParser.parseLine(ansiJoin))

        val sectionJoin = "[20:14:19] [Server thread/INFO]: §eAlex (formerly OldAlex) joined the game"
        assertEquals(listOf(ConsoleEvent.PlayerJoined("Alex")), ServerConsoleEventParser.parseLine(sectionJoin))

        val leave = "[20:16:02 INFO]: Steve left the game"
        assertEquals(listOf(ConsoleEvent.PlayerLeft("Steve")), ServerConsoleEventParser.parseLine(leave))
    }

    @Test
    fun parsesLoggedInFallbackWithAnyAddressFormat() {
        val ipv4 = "[12:00:01 INFO]: Notch[/127.0.0.1:54321] logged in with entity id 42 at (0.5, 64.0, 0.5)"
        assertEquals(listOf(ConsoleEvent.PlayerJoined("Notch")), ServerConsoleEventParser.parseLine(ipv4))

        val withheld = "[12:00:01] [Server thread/INFO]: Dinnerbone[/<ip address withheld>] logged in with entity id 99 at (1, 64, 1)"
        assertEquals(listOf(ConsoleEvent.PlayerJoined("Dinnerbone")), ServerConsoleEventParser.parseLine(withheld))

        val local = "[12:00:01 INFO]: Grumm[local] logged in with entity id 12 at (0, 64, 0)"
        assertEquals(listOf(ConsoleEvent.PlayerJoined("Grumm")), ServerConsoleEventParser.parseLine(local))
    }

    @Test
    fun parsesFloodgateBedrockAndProxyPlayers() {
        val floodgateJoin = "[12:00:01 INFO]: .Bedrock Player joined the game"
        assertEquals(listOf(ConsoleEvent.PlayerJoined(".Bedrock Player")), ServerConsoleEventParser.parseLine(floodgateJoin))

        val floodgateStar = "[12:00:01 INFO]: *Cool-Gamer[/10.0.0.5:19132] logged in with entity id 7 at (0, 64, 0)"
        assertEquals(listOf(ConsoleEvent.PlayerJoined("*Cool-Gamer")), ServerConsoleEventParser.parseLine(floodgateStar))

        val bdsJoin = "[2026-11-28 12:00:01:123 INFO] Player connected: Cool Gamer, xuid: 2535412345678901"
        assertEquals(listOf(ConsoleEvent.PlayerJoined("Cool Gamer")), ServerConsoleEventParser.parseLine(bdsJoin))

        val bdsLeave = "[2026-11-28 12:05:01:123 INFO] Player disconnected: Cool Gamer, xuid: 2535412345678901"
        assertEquals(listOf(ConsoleEvent.PlayerLeft("Cool Gamer")), ServerConsoleEventParser.parseLine(bdsLeave))

        val velocityJoin = "[12:00:01 INFO]: [connected player] Steve (/127.0.0.1:54321) has connected"
        assertEquals(listOf(ConsoleEvent.PlayerJoined("Steve")), ServerConsoleEventParser.parseLine(velocityJoin))

        val velocityLeave = "[12:01:01 INFO]: [connected player] Steve (/127.0.0.1:54321) has disconnected"
        assertEquals(listOf(ConsoleEvent.PlayerLeft("Steve")), ServerConsoleEventParser.parseLine(velocityLeave))

        val bungeeJoin = "12:00:01 [INFO] [/127.0.0.1:54321|Steve] <-> InitialHandler has connected"
        assertEquals(listOf(ConsoleEvent.PlayerJoined("Steve")), ServerConsoleEventParser.parseLine(bungeeJoin))

        val bungeeLeave = "12:01:01 [INFO] [/127.0.0.1:54321|Steve] -> UpstreamBridge has disconnected"
        assertEquals(listOf(ConsoleEvent.PlayerLeft("Steve")), ServerConsoleEventParser.parseLine(bungeeLeave))
    }

    @Test
    fun ignoresChatSpoofingOfJoinAndLeaveMessages() {
        val chatLine = "[12:00:01] [Async Chat Thread - #0/INFO]: <Alice> Bob joined the game"
        assertTrue(ServerConsoleEventParser.parseLine(chatLine).isEmpty())

        val sayLine = "[12:00:02 INFO]: [Server] Steve left the game"
        assertEquals(listOf(ConsoleEvent.PlayerLeft("Steve")), ServerConsoleEventParser.parseLine(sayLine))

        val chatWithArrow = "[12:00:03 INFO]: <Alice> Steve left the game"
        assertTrue(ServerConsoleEventParser.parseLine(chatWithArrow).isEmpty())
    }

    @Test
    fun parsesLifecycleAndPerformanceMetrics() {
        assertEquals(
            listOf(ConsoleEvent.ServerReady),
            ServerConsoleEventParser.parseLine("[20:14:08 INFO]: Done (3.412s)! For help, type \"help\"")
        )
        assertEquals(
            listOf(ConsoleEvent.ServerStopping),
            ServerConsoleEventParser.parseLine("[20:20:00 INFO]: Stopping the server")
        )
        assertEquals(
            listOf(ConsoleEvent.LagWarning(2500.0)),
            ServerConsoleEventParser.parseLine("[20:15:00 WARN]: Can't keep up! Is the server overloaded? Running 2500ms or 50 ticks behind")
        )
        assertEquals(
            listOf(ConsoleEvent.TpsSample(19.8)),
            ServerConsoleEventParser.parseLine("[20:16:00 INFO]: §6TPS from last 1m, 5m, 15m: §a*19.8, §a19.9, §a20.0")
        )
        assertEquals(
            listOf(ConsoleEvent.MsptSample(18.4)),
            ServerConsoleEventParser.parseLine("[20:17:00 INFO]: Average tick time: 18.4ms")
        )
    }

    @Test
    fun consoleLineBufferReassemblesSplitChunks() {
        val buffer = ConsoleLineBuffer()
        val part1 = "[12:00:01 INFO]: Steve ".toByteArray(Charsets.UTF_8)
        val part2 = "joined the game\r\n[12:00:02 INFO]: Alex".toByteArray(Charsets.UTF_8)

        assertTrue(buffer.append(part1, part1.size).isEmpty())
        assertEquals(listOf("[12:00:01 INFO]: Steve joined the game"), buffer.append(part2, part2.size))
        assertEquals(listOf("[12:00:02 INFO]: Alex"), buffer.flush())
    }
}
