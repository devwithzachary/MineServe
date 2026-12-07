package com.devwithzachary.mineserve.net.tunnel

import com.devwithzachary.mineserve.core.CoreLog
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ServerType
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DecodedUdpData(
    val port: Int,
    val sessionId: Int,
    val payload: ByteArray
)

object CloudUdpProtocol {
    const val MAGIC_0: Byte = 0x4D
    const val MAGIC_1: Byte = 0x53
    const val TYPE_REGISTER: Byte = 1
    const val TYPE_REGISTER_ACK: Byte = 2
    const val TYPE_KEEPALIVE: Byte = 3
    const val TYPE_UNREGISTER: Byte = 4
    const val TYPE_DATA: Byte = 5
    const val ACK_OK: Byte = 0
    const val ACK_AUTH_FAILED: Byte = 1
    const val ACK_PORT_ERROR: Byte = 2
    const val DEFAULT_CONTROL_PORT = 7836
    const val CONTROL_PACKET_BYTES = 53
    const val DATA_HEADER_BYTES = 9
    private const val MAX_CLOCK_SKEW_SEC = 120L

    private val rng = SecureRandom()

    fun buildSignedControlPacket(
        type: Byte,
        port: Int,
        secret: String,
        timestampSec: Long = System.currentTimeMillis() / 1000L,
        nonce: ByteArray = ByteArray(8).also { rng.nextBytes(it) }
    ): ByteArray {
        require(nonce.size == 8) { "Nonce must be 8 bytes" }
        val signedPayload = ByteBuffer.allocate(19).apply {
            put(type)
            putShort(port.toShort())
            putLong(timestampSec)
            put(nonce)
        }.array()

        val mac = hmacSha256(secret, signedPayload)
        return ByteBuffer.allocate(CONTROL_PACKET_BYTES).apply {
            put(MAGIC_0)
            put(MAGIC_1)
            put(signedPayload)
            put(mac)
        }.array()
    }

    fun verifySignedControlPacket(
        packet: ByteArray,
        length: Int = packet.size,
        secret: String,
        nowSec: Long = System.currentTimeMillis() / 1000L
    ): Pair<Byte, Int>? {
        if (length != CONTROL_PACKET_BYTES || packet.size < CONTROL_PACKET_BYTES) return null
        if (packet[0] != MAGIC_0 || packet[1] != MAGIC_1) return null
        if (secret.isBlank()) return null

        val buf = ByteBuffer.wrap(packet, 2, 19)
        val type = buf.get()
        val port = buf.getShort().toInt() and 0xFFFF
        val tsSec = buf.getLong()
        if (kotlin.math.abs(nowSec - tsSec) > MAX_CLOCK_SKEW_SEC) return null

        val signedPayload = packet.copyOfRange(2, 21)
        val receivedMac = packet.copyOfRange(21, CONTROL_PACKET_BYTES)
        val expectedMac = hmacSha256(secret, signedPayload)
        if (!MessageDigest.isEqual(expectedMac, receivedMac)) return null
        return type to port
    }

    fun encodeDataPacket(
        port: Int,
        sessionId: Int,
        payload: ByteArray,
        length: Int = payload.size
    ): ByteArray {
        return ByteBuffer.allocate(DATA_HEADER_BYTES + length).apply {
            put(MAGIC_0)
            put(MAGIC_1)
            put(TYPE_DATA)
            putShort(port.toShort())
            putInt(sessionId)
            put(payload, 0, length)
        }.array()
    }

    fun decodeDataPacket(packet: ByteArray, length: Int = packet.size): DecodedUdpData? {
        if (length < DATA_HEADER_BYTES || packet.size < length) return null
        if (packet[0] != MAGIC_0 || packet[1] != MAGIC_1 || packet[2] != TYPE_DATA) return null
        val buf = ByteBuffer.wrap(packet, 3, 6)
        val port = buf.getShort().toInt() and 0xFFFF
        val sessionId = buf.getInt()
        val payload = packet.copyOfRange(DATA_HEADER_BYTES, length)
        return DecodedUdpData(port = port, sessionId = sessionId, payload = payload)
    }

    fun decodeControlAck(packet: ByteArray, length: Int = packet.size): Triple<Byte, Int, Byte>? {
        if (length < 6 || packet.size < length) return null
        if (packet[0] != MAGIC_0 || packet[1] != MAGIC_1) return null
        val type = packet[2]
        val port = ByteBuffer.wrap(packet, 3, 2).getShort().toInt() and 0xFFFF
        val status = packet[5]
        return Triple(type, port, status)
    }

    private fun hmacSha256(secret: String, payload: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        return mac.doFinal(payload)
    }
}

object CloudTunnelProtocolHelper {
    private val GEYSER_CONFIG_PATHS = listOf(
        "plugins/Geyser-Spigot/config.yml",
        "plugins/Geyser-Velocity/config.yml",
        "plugins/Geyser-BungeeCord/config.yml",
        "config/Geyser-Fabric/config.yml",
        "config/Geyser-NeoForge/config.yml"
    )

    fun resolveCloudProtocol(serverType: ServerType, isProTier: Boolean): String {
        return when (serverType) {
            ServerType.BEDROCK_BDS -> "udp"
            ServerType.BEDROCK_GEYSER -> if (isProTier) "both" else "tcp"
            else -> "tcp"
        }
    }

    fun hasBedrockSupport(server: MinecraftServer, serverDir: File?): Boolean {
        if (server.type == ServerType.BEDROCK_BDS || server.type == ServerType.BEDROCK_GEYSER) {
            return true
        }
        if (serverDir == null || !serverDir.isDirectory) return false
        if (GEYSER_CONFIG_PATHS.any { File(serverDir, it).isFile }) return true

        val addonDirs = listOf(File(serverDir, "plugins"), File(serverDir, "mods"))
        return addonDirs.any { dir ->
            dir.isDirectory && (dir.listFiles()?.any { file ->
                file.isFile &&
                    !file.name.endsWith(".disabled", ignoreCase = true) &&
                    file.name.endsWith(".jar", ignoreCase = true) &&
                    file.name.contains("geyser", ignoreCase = true)
            } == true)
        }
    }

    fun resolveLocalBedrockPort(server: MinecraftServer, serverDir: File?): Int {
        if (server.type == ServerType.BEDROCK_BDS) return server.port
        if (!hasBedrockSupport(server, serverDir)) return 0
        if (serverDir == null) return 19132

        val geyserConfig = GEYSER_CONFIG_PATHS
            .map { File(serverDir, it) }
            .firstOrNull { it.isFile }
            ?: return 19132

        var inBedrockBlock = false
        var cloneRemote = false
        var configuredPort: Int? = null
        runCatching {
            geyserConfig.forEachLine { rawLine ->
                val line = rawLine.substringBefore('#')
                val trimmed = line.trim()
                if (trimmed.isEmpty()) return@forEachLine
                val indent = line.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                if (indent == 0 && trimmed.endsWith(":")) {
                    inBedrockBlock = trimmed == "bedrock:"
                    return@forEachLine
                }
                if (!inBedrockBlock) return@forEachLine
                if (trimmed.startsWith("clone-remote-port:")) {
                    cloneRemote = trimmed.substringAfter(":").trim().equals("true", ignoreCase = true)
                } else if (trimmed.startsWith("port:")) {
                    configuredPort = trimmed.substringAfter(":").trim().toIntOrNull()?.takeIf { it in 1..65535 }
                }
            }
        }
        return if (cloneRemote) server.port else (configuredPort ?: 19132)
    }
}

class CloudUdpTunnelClient(
    private val relayHost: String,
    private val controlPort: Int = CloudUdpProtocol.DEFAULT_CONTROL_PORT,
    private val remoteUdpPort: Int,
    private val localUdpPort: Int,
    private val secret: String,
    private val onConnected: () -> Unit = {},
    private val onError: (String) -> Unit = {},
    private val onDisconnected: () -> Unit = {}
) {
    companion object {
        private const val TAG = "CloudUdpTunnelClient"
        private const val MAX_UDP_PACKET = 4096
        private const val KEEPALIVE_INTERVAL_MS = 15_000L
        private const val SESSION_IDLE_MS = 60_000L
    }

    private data class LocalUdpSession(
        val sessionId: Int,
        val socket: DatagramSocket,
        @Volatile var lastActiveMs: Long = System.currentTimeMillis(),
        @Volatile var readerJob: Job? = null
    )

    private val running = AtomicBoolean(false)
    private var mainJob: Job? = null
    @Volatile private var controlSocket: DatagramSocket? = null
    private val sessions = ConcurrentHashMap<Int, LocalUdpSession>()

    fun start(scope: CoroutineScope) {
        if (!running.compareAndSet(false, true)) return
        mainJob = scope.launch(Dispatchers.IO) {
            var attempt = 0
            while (running.get() && coroutineContext.isActive) {
                try {
                    runSession(this)
                    attempt = 0
                } catch (_: CancellationException) {
                    break
                } catch (e: Exception) {
                    if (!running.get()) break
                    attempt++
                    val msg = e.message ?: "UDP relay connection interrupted"
                    CoreLog.w(TAG, "UDP relay error (attempt $attempt): $msg")
                    onError(msg)
                    delay(minOf(30_000L, 2_000L * attempt))
                } finally {
                    closeAllLocalSessions()
                    runCatching { controlSocket?.close() }
                    controlSocket = null
                }
            }
            onDisconnected()
        }
    }

    fun stop() {
        running.set(false)
        val sock = controlSocket
        val addr = runCatching { InetAddress.getByName(relayHost) }.getOrNull()
        if (sock != null && !sock.isClosed && addr != null) {
            runCatching {
                val pkt = CloudUdpProtocol.buildSignedControlPacket(
                    type = CloudUdpProtocol.TYPE_UNREGISTER,
                    port = remoteUdpPort,
                    secret = secret
                )
                sock.send(DatagramPacket(pkt, pkt.size, addr, controlPort))
            }
        }
        mainJob?.cancel()
        mainJob = null
        closeAllLocalSessions()
        runCatching { controlSocket?.close() }
        controlSocket = null
    }

    private suspend fun runSession(scope: CoroutineScope) {
        val relayAddr = InetAddress.getByName(relayHost)
        val sock = DatagramSocket()
        sock.soTimeout = 4_000
        controlSocket = sock

        val registerPkt = CloudUdpProtocol.buildSignedControlPacket(
            type = CloudUdpProtocol.TYPE_REGISTER,
            port = remoteUdpPort,
            secret = secret
        )
        sock.send(DatagramPacket(registerPkt, registerPkt.size, relayAddr, controlPort))

        val ackBuf = ByteArray(256)
        val ackPacket = DatagramPacket(ackBuf, ackBuf.size)
        var registered = false
        val deadline = System.currentTimeMillis() + 4_500L
        while (System.currentTimeMillis() < deadline && !registered) {
            try {
                sock.receive(ackPacket)
                val decoded = CloudUdpProtocol.decodeControlAck(ackBuf, ackPacket.length) ?: continue
                if (decoded.first == CloudUdpProtocol.TYPE_REGISTER_ACK && decoded.second == remoteUdpPort) {
                    when (decoded.third) {
                        CloudUdpProtocol.ACK_OK -> registered = true
                        CloudUdpProtocol.ACK_AUTH_FAILED -> throw IllegalStateException("UDP relay authentication failed")
                        else -> throw IllegalStateException("UDP relay could not bind port $remoteUdpPort")
                    }
                }
            } catch (_: SocketTimeoutException) {
                break
            }
        }
        if (!registered) {
            throw IllegalStateException("Timed out waiting for UDP relay registration on $relayHost:$controlPort")
        }

        sock.soTimeout = 2_000
        onConnected()

        val keepaliveJob = scope.launch(Dispatchers.IO) {
            while (running.get() && isActive && !sock.isClosed) {
                delay(KEEPALIVE_INTERVAL_MS)
                val ka = CloudUdpProtocol.buildSignedControlPacket(
                    type = CloudUdpProtocol.TYPE_KEEPALIVE,
                    port = remoteUdpPort,
                    secret = secret
                )
                sock.send(DatagramPacket(ka, ka.size, relayAddr, controlPort))

                val now = System.currentTimeMillis()
                val staleIds = sessions.entries
                    .filter { now - it.value.lastActiveMs > SESSION_IDLE_MS }
                    .map { it.key }
                staleIds.forEach { sid ->
                    sessions.remove(sid)?.let { s ->
                        s.readerJob?.cancel()
                        runCatching { s.socket.close() }
                    }
                }
            }
        }

        try {
            val recvBuf = ByteArray(MAX_UDP_PACKET)
            val recvPkt = DatagramPacket(recvBuf, recvBuf.size)
            val localTarget = InetSocketAddress("127.0.0.1", localUdpPort)
            while (running.get() && scope.isActive && !sock.isClosed) {
                try {
                    sock.receive(recvPkt)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val data = CloudUdpProtocol.decodeDataPacket(recvBuf, recvPkt.length) ?: continue
                if (data.port != remoteUdpPort) continue
                val session = getOrCreateLocalSession(scope, data.sessionId, localTarget, sock, relayAddr)
                session.lastActiveMs = System.currentTimeMillis()
                runCatching {
                    session.socket.send(DatagramPacket(data.payload, data.payload.size, localTarget))
                }
            }
        } finally {
            keepaliveJob.cancel()
        }
    }

    private fun getOrCreateLocalSession(
        scope: CoroutineScope,
        sessionId: Int,
        localTarget: InetSocketAddress,
        controlSock: DatagramSocket,
        relayAddr: InetAddress
    ): LocalUdpSession {
        sessions[sessionId]?.let { return it }
        val localSock = DatagramSocket()
        localSock.soTimeout = 2_000
        localSock.connect(localTarget)
        val created = LocalUdpSession(sessionId = sessionId, socket = localSock)
        val existing = sessions.putIfAbsent(sessionId, created)
        if (existing != null) {
            runCatching { localSock.close() }
            return existing
        }
        created.readerJob = scope.launch(Dispatchers.IO) {
            val buf = ByteArray(MAX_UDP_PACKET)
            val pkt = DatagramPacket(buf, buf.size)
            try {
                while (running.get() && isActive && !localSock.isClosed && !controlSock.isClosed) {
                    try {
                        localSock.receive(pkt)
                    } catch (_: SocketTimeoutException) {
                        continue
                    }
                    created.lastActiveMs = System.currentTimeMillis()
                    val wrapped = CloudUdpProtocol.encodeDataPacket(
                        port = remoteUdpPort,
                        sessionId = sessionId,
                        payload = buf,
                        length = pkt.length
                    )
                    controlSock.send(DatagramPacket(wrapped, wrapped.size, relayAddr, controlPort))
                }
            } catch (_: Exception) {
                /* Session closed or control socket reset */
            }
        }
        return created
    }

    private fun closeAllLocalSessions() {
        sessions.values.forEach { s ->
            s.readerJob?.cancel()
            runCatching { s.socket.close() }
        }
        sessions.clear()
    }
}
