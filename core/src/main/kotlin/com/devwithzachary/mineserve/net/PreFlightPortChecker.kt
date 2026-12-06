package com.devwithzachary.mineserve.net

import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ServerStatus
import com.devwithzachary.mineserve.model.ServerType
import java.io.IOException
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.ServerSocket

enum class PortConflictKind {
    NONE,
    MINESERVE_SERVER,
    EXTERNAL_PROCESS
}

data class PortConflictCheckResult(
    val serverId: String,
    val serverName: String,
    val port: Int,
    val isUdp: Boolean,
    val kind: PortConflictKind,
    val conflictingServerId: String? = null,
    val conflictingServerName: String? = null,
    val conflictingServerStatus: ServerStatus? = null,
    val suggestedPort: Int = port,
    val message: String = ""
) {
    val hasConflict: Boolean get() = kind != PortConflictKind.NONE
    val protocolLabel: String get() = if (isUdp) "UDP" else "TCP"
}

object PreFlightPortChecker {
    fun usesUdpPrimaryPort(type: ServerType): Boolean = type == ServerType.BEDROCK_BDS

    fun isPortAvailableOnHost(port: Int, isUdp: Boolean): Boolean {
        if (port !in 1..65535) return false
        return try {
            if (isUdp) {
                DatagramSocket(null).use { socket ->
                    socket.reuseAddress = false
                    socket.bind(InetSocketAddress(port))
                }
            } else {
                ServerSocket().use { socket ->
                    socket.reuseAddress = false
                    socket.bind(InetSocketAddress(port))
                }
            }
            true
        } catch (_: IOException) {
            false
        }
    }

    fun suggestAvailablePort(
        preferredPort: Int,
        isUdp: Boolean,
        configuredPorts: Set<Int>,
        portAvailableProbe: (Int, Boolean) -> Boolean = ::isPortAvailableOnHost
    ): Int {
        val scanEnd = minOf(65535, preferredPort + 200)
        for (candidate in (preferredPort + 1)..scanEnd) {
            if (candidate !in configuredPorts && portAvailableProbe(candidate, isUdp)) {
                return candidate
            }
        }
        val baseFallback = if (isUdp) 19132 else 25565
        val fallbackEnd = minOf(65535, baseFallback + 400)
        for (candidate in baseFallback..fallbackEnd) {
            if (candidate !in configuredPorts && portAvailableProbe(candidate, isUdp)) {
                return candidate
            }
        }
        return (preferredPort + 1).coerceIn(1024, 65535)
    }

    fun check(
        server: MinecraftServer,
        allServers: List<MinecraftServer>,
        statuses: Map<String, ServerStatus>,
        portAvailableProbe: (Int, Boolean) -> Boolean = ::isPortAvailableOnHost
    ): PortConflictCheckResult {
        val isUdp = usesUdpPrimaryPort(server.type)
        val protocol = if (isUdp) "UDP" else "TCP"
        val configuredPorts = allServers.map { it.port }.toSet()

        val activeStatuses = setOf(
            ServerStatus.RUNNING,
            ServerStatus.STARTING,
            ServerStatus.STANDBY
        )

        val peerConflict = allServers.firstOrNull { other ->
            if (other.id == server.id || other.port != server.port) return@firstOrNull false
            if (usesUdpPrimaryPort(other.type) != isUdp) return@firstOrNull false
            val otherStatus = statuses[other.id] ?: ServerStatus.STOPPED
            otherStatus in activeStatuses
        }

        if (peerConflict != null) {
            val peerStatus = statuses[peerConflict.id] ?: ServerStatus.STOPPED
            val statusLabel = when (peerStatus) {
                ServerStatus.RUNNING -> "Running"
                ServerStatus.STARTING -> "Starting"
                ServerStatus.STANDBY -> "Standby"
                else -> peerStatus.name
            }
            val suggested = suggestAvailablePort(server.port, isUdp, configuredPorts, portAvailableProbe)
            return PortConflictCheckResult(
                serverId = server.id,
                serverName = server.name,
                port = server.port,
                isUdp = isUdp,
                kind = PortConflictKind.MINESERVE_SERVER,
                conflictingServerId = peerConflict.id,
                conflictingServerName = peerConflict.name,
                conflictingServerStatus = peerStatus,
                suggestedPort = suggested,
                message = "Port ${server.port} ($protocol) is already in use by '${peerConflict.name}' ($statusLabel)."
            )
        }

        val selfStatus = statuses[server.id] ?: ServerStatus.STOPPED
        if (selfStatus != ServerStatus.STANDBY && !portAvailableProbe(server.port, isUdp)) {
            val suggested = suggestAvailablePort(server.port, isUdp, configuredPorts, portAvailableProbe)
            return PortConflictCheckResult(
                serverId = server.id,
                serverName = server.name,
                port = server.port,
                isUdp = isUdp,
                kind = PortConflictKind.EXTERNAL_PROCESS,
                suggestedPort = suggested,
                message = "Port ${server.port} ($protocol) is already in use by another process on this host."
            )
        }

        return PortConflictCheckResult(
            serverId = server.id,
            serverName = server.name,
            port = server.port,
            isUdp = isUdp,
            kind = PortConflictKind.NONE,
            suggestedPort = server.port
        )
    }
}
