package com.devwithzachary.mineserve

import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.net.http.WebAdminPayloadBuilders
import com.devwithzachary.mineserve.net.http.WebSharePublicInfo
import com.devwithzachary.mineserve.net.tunnel.CloudTunnelProtocolHelper
import com.devwithzachary.mineserve.net.tunnel.CloudUdpProtocol
import com.devwithzachary.mineserve.net.tunnel.CloudUdpTunnelClient
import com.devwithzachary.mineserve.util.QrCodeUtils
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudUdpTunnelClientTest {

    @Test
    fun `signed control and data packets round-trip and reject tampering or clock skew`() {
        val nowSec = 1_750_000_000L
        val secret = "super-secret-relay-key"
        val pkt = CloudUdpProtocol.buildSignedControlPacket(
            type = CloudUdpProtocol.TYPE_REGISTER,
            port = 24812,
            secret = secret,
            timestampSec = nowSec
        )
        assertEquals(CloudUdpProtocol.CONTROL_PACKET_BYTES, pkt.size)

        val verified = CloudUdpProtocol.verifySignedControlPacket(pkt, pkt.size, secret, nowSec)
        assertEquals(CloudUdpProtocol.TYPE_REGISTER to 24812, verified)

        val tampered = pkt.copyOf().also { it[25] = (it[25].toInt() xor 0xFF).toByte() }
        assertNull(CloudUdpProtocol.verifySignedControlPacket(tampered, tampered.size, secret, nowSec))

        assertNull(CloudUdpProtocol.verifySignedControlPacket(pkt, pkt.size, secret, nowSec + 300L))

        val payload = "raknet-ping".toByteArray()
        val encoded = CloudUdpProtocol.encodeDataPacket(24812, 42, payload)
        val decoded = CloudUdpProtocol.decodeDataPacket(encoded, encoded.size)
        assertNotNull(decoded)
        assertEquals(24812, decoded!!.port)
        assertEquals(42, decoded.sessionId)
        assertArrayEquals(payload, decoded.payload)

        val ack = ByteBuffer.allocate(6).apply {
            put(CloudUdpProtocol.MAGIC_0)
            put(CloudUdpProtocol.MAGIC_1)
            put(CloudUdpProtocol.TYPE_REGISTER_ACK)
            putShort(24812.toShort())
            put(CloudUdpProtocol.ACK_OK)
        }.array()
        assertEquals(Triple(CloudUdpProtocol.TYPE_REGISTER_ACK, 24812, CloudUdpProtocol.ACK_OK), CloudUdpProtocol.decodeControlAck(ack))
    }

    @Test
    fun `protocol helper resolves Pro vs Plus protocols and Geyser config ports`() {
        assertEquals("udp", CloudTunnelProtocolHelper.resolveCloudProtocol(ServerType.BEDROCK_BDS, isProTier = true))
        assertEquals("udp", CloudTunnelProtocolHelper.resolveCloudProtocol(ServerType.BEDROCK_BDS, isProTier = false))
        assertEquals("both", CloudTunnelProtocolHelper.resolveCloudProtocol(ServerType.BEDROCK_GEYSER, isProTier = true))
        assertEquals("tcp", CloudTunnelProtocolHelper.resolveCloudProtocol(ServerType.BEDROCK_GEYSER, isProTier = false))
        assertEquals("tcp", CloudTunnelProtocolHelper.resolveCloudProtocol(ServerType.PAPER, isProTier = true))

        val tempDir = Files.createTempDirectory("geyser-cfg-test").toFile()
        try {
            val geyserServer = MinecraftServer(
                id = "g1",
                name = "CrossPlay",
                type = ServerType.BEDROCK_GEYSER,
                version = "1.21.4",
                port = 25565,
                allocatedRamMb = 2048
            )
            assertEquals(19132, CloudTunnelProtocolHelper.resolveLocalBedrockPort(geyserServer, tempDir))

            val cfgDir = File(tempDir, "plugins/Geyser-Spigot").apply { mkdirs() }
            val cfgFile = File(cfgDir, "config.yml")
            cfgFile.writeText(
                """
                bedrock:
                  address: 0.0.0.0
                  port: 19135
                  clone-remote-port: false
                remote:
                  port: 25565
                """.trimIndent()
            )
            assertEquals(19135, CloudTunnelProtocolHelper.resolveLocalBedrockPort(geyserServer, tempDir))

            cfgFile.writeText(
                """
                bedrock:
                  port: 19135
                  clone-remote-port: true
                """.trimIndent()
            )
            assertEquals(25565, CloudTunnelProtocolHelper.resolveLocalBedrockPort(geyserServer, tempDir))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `udp tunnel client registers and proxies datagrams end to end over localhost`() {
        val secret = "loopback-secret"
        val remotePort = 25123
        val localEchoSock = DatagramSocket(0)
        val relayControlSock = DatagramSocket(0)
        localEchoSock.soTimeout = 3_000
        relayControlSock.soTimeout = 3_000

        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val connectedLatch = CountDownLatch(1)
        val echoReplyLatch = CountDownLatch(1)
        var clientAddrOnRelay: Pair<InetAddress, Int>? = null
        var receivedEchoPayload: ByteArray? = null

        val echoThread = Thread {
            val buf = ByteArray(1024)
            val pkt = DatagramPacket(buf, buf.size)
            while (!localEchoSock.isClosed) {
                try {
                    localEchoSock.receive(pkt)
                    val reply = ("pong:" + String(buf, 0, pkt.length)).toByteArray()
                    localEchoSock.send(DatagramPacket(reply, reply.size, pkt.address, pkt.port))
                } catch (_: Exception) {
                    break
                }
            }
        }.apply { isDaemon = true; start() }

        val relayThread = Thread {
            val buf = ByteArray(2048)
            val pkt = DatagramPacket(buf, buf.size)
            while (!relayControlSock.isClosed) {
                try {
                    relayControlSock.receive(pkt)
                    val reg = CloudUdpProtocol.verifySignedControlPacket(buf, pkt.length, secret)
                    if (reg != null && reg.first == CloudUdpProtocol.TYPE_REGISTER) {
                        clientAddrOnRelay = pkt.address to pkt.port
                        val ack = ByteBuffer.allocate(6).apply {
                            put(CloudUdpProtocol.MAGIC_0)
                            put(CloudUdpProtocol.MAGIC_1)
                            put(CloudUdpProtocol.TYPE_REGISTER_ACK)
                            putShort(remotePort.toShort())
                            put(CloudUdpProtocol.ACK_OK)
                        }.array()
                        relayControlSock.send(DatagramPacket(ack, ack.size, pkt.address, pkt.port))

                        val playerData = CloudUdpProtocol.encodeDataPacket(remotePort, 7, "hello-bedrock".toByteArray())
                        relayControlSock.send(DatagramPacket(playerData, playerData.size, pkt.address, pkt.port))
                        continue
                    }
                    val decoded = CloudUdpProtocol.decodeDataPacket(buf, pkt.length)
                    if (decoded != null && decoded.sessionId == 7) {
                        receivedEchoPayload = decoded.payload
                        echoReplyLatch.countDown()
                    }
                } catch (_: Exception) {
                    break
                }
            }
        }.apply { isDaemon = true; start() }

        val client = CloudUdpTunnelClient(
            relayHost = "127.0.0.1",
            controlPort = relayControlSock.localPort,
            remoteUdpPort = remotePort,
            localUdpPort = localEchoSock.localPort,
            secret = secret,
            onConnected = { connectedLatch.countDown() }
        )
        try {
            client.start(scope)
            assertTrue("Expected UDP client to register", connectedLatch.await(4, TimeUnit.SECONDS))
            assertNotNull(clientAddrOnRelay)
            assertTrue("Expected proxied UDP echo reply", echoReplyLatch.await(4, TimeUnit.SECONDS))
            assertEquals("pong:hello-bedrock", String(receivedEchoPayload!!))
        } finally {
            client.stop()
            scope.cancel()
            relayControlSock.close()
            localEchoSock.close()
            echoThread.join(500)
            relayThread.join(500)
        }
    }

    @Test
    fun `share json and invite text expose dual Java and Bedrock ports for Geyser servers`() {
        val geyser = MinecraftServer(
            id = "g1",
            name = "CrossSMP",
            type = ServerType.BEDROCK_GEYSER,
            version = "1.21.4",
            port = 25565,
            allocatedRamMb = 4096
        )
        val proJson = Json.parseToJsonElement(
            WebAdminPayloadBuilders.buildServerShareJson(
                server = geyser,
                localIp = "192.168.1.50",
                publicInfo = WebSharePublicInfo(
                    available = true,
                    status = "connected",
                    method = "MineServe Cloud",
                    host = "cross.play.mineserve.app",
                    port = 24812,
                    address = "cross.play.mineserve.app",
                    bedrockPort = 24812,
                    bedrockAvailable = true
                ),
                localBedrockPort = 19132
            )
        ).jsonObject

        assertTrue(proJson["isCrossPlay"]!!.jsonPrimitive.boolean)
        val lan = proJson["lan"]!!.jsonObject
        assertEquals(25565, lan["javaPort"]!!.jsonPrimitive.int)
        assertEquals(19132, lan["bedrockPort"]!!.jsonPrimitive.int)
        assertTrue(lan["bedrockLink"]!!.jsonPrimitive.content.contains("192.168.1.50:19132"))

        val pub = proJson["public"]!!.jsonObject
        assertTrue(pub["bedrockAvailable"]!!.jsonPrimitive.boolean)
        assertEquals(24812, pub["bedrockPort"]!!.jsonPrimitive.int)
        assertTrue(pub["inviteText"]!!.jsonPrimitive.content.contains("Java Edition Address: cross.play.mineserve.app"))
        assertTrue(pub["inviteText"]!!.jsonPrimitive.content.contains("Bedrock Address: cross.play.mineserve.app (Port: 24812)"))

        val plusJson = Json.parseToJsonElement(
            WebAdminPayloadBuilders.buildServerShareJson(
                server = geyser,
                localIp = "192.168.1.50",
                publicInfo = WebSharePublicInfo(
                    available = true,
                    status = "connected",
                    method = "MineServe Cloud",
                    host = "cross.play.mineserve.app",
                    port = 24812,
                    address = "cross.play.mineserve.app",
                    bedrockPort = 0,
                    bedrockAvailable = false
                ),
                localBedrockPort = 19132
            )
        ).jsonObject
        assertFalse(plusJson["public"]!!.jsonObject["bedrockAvailable"]!!.jsonPrimitive.boolean)
        val plusInvite = QrCodeUtils.buildInviteText(
            serverName = "CrossSMP",
            serverType = "Paper + GeyserMC",
            version = "1.21.4",
            host = "cross.play.mineserve.app",
            port = 24812,
            isPublic = true,
            displayAddress = "cross.play.mineserve.app",
            includeJava = true,
            includeBedrock = false
        )
        assertTrue(plusInvite.contains("Java Edition Address:"))
        assertFalse(plusInvite.contains("Bedrock Address:"))
    }

    @Test
    fun `hasBedrockSupport and resolveLocalBedrockPort require Geyser on Java servers`() {
        val tempDir = Files.createTempDirectory("mineserve-geyser-detect").toFile()
        try {
            val paper = MinecraftServer(
                id = "srv-paper",
                name = "PaperOnly",
                type = ServerType.PAPER,
                version = "1.21.4",
                port = 25565
            )
            assertFalse(CloudTunnelProtocolHelper.hasBedrockSupport(paper, tempDir))
            assertEquals(0, CloudTunnelProtocolHelper.resolveLocalBedrockPort(paper, tempDir))

            val pluginsDir = java.io.File(tempDir, "plugins").apply { mkdirs() }
            java.io.File(pluginsDir, "Geyser-Spigot.jar").writeText("jar")
            assertTrue(CloudTunnelProtocolHelper.hasBedrockSupport(paper, tempDir))
            assertEquals(19132, CloudTunnelProtocolHelper.resolveLocalBedrockPort(paper, tempDir))
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
