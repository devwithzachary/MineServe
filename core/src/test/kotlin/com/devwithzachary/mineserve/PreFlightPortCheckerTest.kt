package com.devwithzachary.mineserve

import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ServerStatus
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.net.PortConflictKind
import com.devwithzachary.mineserve.net.PreFlightPortChecker
import com.devwithzachary.mineserve.net.http.WebAdminPayloadBuilders
import java.net.DatagramSocket
import java.net.ServerSocket
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreFlightPortCheckerTest {

    private fun server(id: String, name: String, type: ServerType, port: Int): MinecraftServer {
        return MinecraftServer(
            id = id,
            name = name,
            type = type,
            version = "1.21.4",
            port = port,
            allocatedRamMb = 2048
        )
    }

    @Test
    fun `detects running and standby MineServe server conflicts while ignoring stopped peers`() {
        val alpha = server("s1", "Alpha", ServerType.PAPER, 25565)
        val beta = server("s2", "Beta", ServerType.FABRIC, 25565)
        val gamma = server("s3", "Gamma", ServerType.PURPUR, 25566)

        val stoppedPeer = PreFlightPortChecker.check(
            server = alpha,
            allServers = listOf(alpha, beta, gamma),
            statuses = mapOf("s1" to ServerStatus.STOPPED, "s2" to ServerStatus.STOPPED, "s3" to ServerStatus.RUNNING),
            portAvailableProbe = { _, _ -> true }
        )
        assertFalse(stoppedPeer.hasConflict)
        assertEquals(PortConflictKind.NONE, stoppedPeer.kind)

        val runningPeer = PreFlightPortChecker.check(
            server = alpha,
            allServers = listOf(alpha, beta, gamma),
            statuses = mapOf("s1" to ServerStatus.STOPPED, "s2" to ServerStatus.RUNNING, "s3" to ServerStatus.RUNNING),
            portAvailableProbe = { _, _ -> true }
        )
        assertTrue(runningPeer.hasConflict)
        assertEquals(PortConflictKind.MINESERVE_SERVER, runningPeer.kind)
        assertEquals("Beta", runningPeer.conflictingServerName)
        assertEquals(25567, runningPeer.suggestedPort)

        val standbyPeer = PreFlightPortChecker.check(
            server = alpha,
            allServers = listOf(alpha, beta),
            statuses = mapOf("s1" to ServerStatus.STOPPED, "s2" to ServerStatus.STANDBY),
            portAvailableProbe = { _, _ -> true }
        )
        assertTrue(standbyPeer.hasConflict)
        assertEquals(PortConflictKind.MINESERVE_SERVER, standbyPeer.kind)
    }

    @Test
    fun `standby target server does not conflict with its own listener and TCP isolates from UDP`() {
        val paper = server("s1", "Paper", ServerType.PAPER, 19132)
        val bedrock = server("s2", "Bedrock", ServerType.BEDROCK_BDS, 19132)

        val selfStandby = PreFlightPortChecker.check(
            server = paper,
            allServers = listOf(paper),
            statuses = mapOf("s1" to ServerStatus.STANDBY),
            portAvailableProbe = { _, _ -> false }
        )
        assertFalse(selfStandby.hasConflict)

        val tcpVsUdp = PreFlightPortChecker.check(
            server = paper,
            allServers = listOf(paper, bedrock),
            statuses = mapOf("s1" to ServerStatus.STOPPED, "s2" to ServerStatus.RUNNING),
            portAvailableProbe = { _, _ -> true }
        )
        assertFalse(tcpVsUdp.hasConflict)
    }

    @Test
    fun `detects real external TCP and UDP socket conflicts and builds valid JSON payload`() {
        ServerSocket(0).use { tcpSocket ->
            val occupiedTcp = tcpSocket.localPort
            val target = server("tcp1", "Survival", ServerType.PAPER, occupiedTcp)
            val result = PreFlightPortChecker.check(
                server = target,
                allServers = listOf(target),
                statuses = emptyMap()
            )
            assertTrue(result.hasConflict)
            assertEquals(PortConflictKind.EXTERNAL_PROCESS, result.kind)
            assertNotEquals(occupiedTcp, result.suggestedPort)
            assertTrue(result.suggestedPort in 1..65535)

            val json = Json.parseToJsonElement(WebAdminPayloadBuilders.buildPortConflictJson(result)).jsonObject
            assertTrue(json["portConflict"]!!.jsonPrimitive.boolean)
            assertEquals(occupiedTcp, json["port"]!!.jsonPrimitive.int)
            assertEquals("TCP", json["protocol"]!!.jsonPrimitive.content)
            assertEquals("EXTERNAL_PROCESS", json["kind"]!!.jsonPrimitive.content)
            assertEquals(result.suggestedPort, json["suggestedPort"]!!.jsonPrimitive.int)
        }

        DatagramSocket(0).use { udpSocket ->
            val occupiedUdp = udpSocket.localPort
            val bedrock = server("udp1", "Bedrock", ServerType.BEDROCK_BDS, occupiedUdp)
            val result = PreFlightPortChecker.check(
                server = bedrock,
                allServers = listOf(bedrock),
                statuses = emptyMap()
            )
            assertTrue(result.hasConflict)
            assertEquals(PortConflictKind.EXTERNAL_PROCESS, result.kind)
            assertEquals("UDP", result.protocolLabel)
            assertNotEquals(occupiedUdp, result.suggestedPort)
        }
    }
}
