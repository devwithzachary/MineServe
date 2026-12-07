package com.devwithzachary.mineserve.model

import com.devwithzachary.mineserve.backup.cloud.CloudBackupConfig
import com.devwithzachary.mineserve.net.portforward.PortForwardConfig
import kotlinx.serialization.Serializable

@Serializable
enum class TunnelProvider(val displayName: String, val shortLabel: String) {
    BORE("Instant Free Tunnel (bore.pub)", "Bore"),
    PLAYIT("Playit.gg", "Playit.gg"),
    CUSTOM_BORE("Custom Bore Relay", "Custom Bore"),
    MINESERVE_CLOUD("MineServe Cloud", "MineServe Cloud")
}

@Serializable
data class TunnelConfig(
    val enabled: Boolean = false,
    val provider: TunnelProvider = TunnelProvider.BORE,
    val autoStart: Boolean = false,
    val customRelayHost: String = "bore.pub",
    val customRelayPort: Int = 7835,
    val playitSecret: String = "",
    val cloudSubdomain: String = "",
    val cloudRegion: String = "us-east",
    val cloudDomain: String = "play.mineserve.app"
)

@Serializable
data class MinecraftServer(
    val id: String,
    val name: String,
    val type: ServerType,
    val version: String,
    val port: Int = 25565,
    val allocatedRamMb: Int = 2048,
    val javaVersion: Int = 21,
    val status: ServerStatus = ServerStatus.STOPPED,
    val motd: String = "A MineServe Minecraft Server",
    val autoStart: Boolean = false,
    val eulaAccepted: Boolean = false,
    val jvmArgs: String = "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200",
    val createdAt: Long = System.currentTimeMillis(),
    val lastStartedAt: Long? = null,
    val jarFileName: String = "server.jar",
    val tunnelConfig: TunnelConfig = TunnelConfig(),
    val portForwardConfig: PortForwardConfig = PortForwardConfig(),
    val cloudBackupConfig: CloudBackupConfig = CloudBackupConfig(),
    val automationConfig: ServerAutomationConfig = ServerAutomationConfig(),
    val discordWebhookConfig: DiscordWebhookConfig = DiscordWebhookConfig(),
    val proxyConfig: ProxyServerConfig = ProxyServerConfig(),
    val serverBuild: String? = null
) {
    val isRunning: Boolean get() = status == ServerStatus.RUNNING || status == ServerStatus.STARTING
}

@Serializable
data class ServerBuildInfo(
    val currentBuild: String?,
    val latestBuild: String,
    val isUpdateAvailable: Boolean,
    val downloadUrl: String
)

fun determineJavaVersion(version: String, type: ServerType = ServerType.PAPER): Int {
    if (type.isProxy) {
        return type.defaultJavaVersion
    }
    val clean = version.trim().lowercase()

    // Handle NeoForge loader version format (e.g., "21.1.265", "20.4.80", "47.1.0")
    if (type == ServerType.NEOFORGE) {
        val major = clean.substringBefore('.').toIntOrNull()
        if (major != null) {
            return when {
                major == 47 || major == 20 -> 17
                major >= 26 -> 25
                major >= 21 -> 21
                else -> 21
            }
        }
    }

    if (clean == "26.2" || clean.startsWith("26.") || clean.startsWith("25.") || clean.startsWith("1.22")) {
        return 25
    }
    if (clean.startsWith("1.21") || clean.startsWith("1.20.5") || clean.startsWith("1.20.6")) {
        return 21
    }
    if (clean.startsWith("1.18") || clean.startsWith("1.19") || clean.startsWith("1.20") || clean.startsWith("1.17")) {
        return 17
    }
    return 8
}

fun compareMinecraftVersions(v1: String, v2: String): Int {
    if (v1 == v2) return 0
    val p1 = v1.split('-', '_', '+')[0].split('.').mapNotNull { it.toIntOrNull() }
    val p2 = v2.split('-', '_', '+')[0].split('.').mapNotNull { it.toIntOrNull() }

    val maxLen = maxOf(p1.size, p2.size)
    for (i in 0 until maxLen) {
        val num1 = p1.getOrElse(i) { 0 }
        val num2 = p2.getOrElse(i) { 0 }
        if (num1 != num2) {
            return num1.compareTo(num2)
        }
    }
    return v1.compareTo(v2)
}

fun List<String>.sortedMinecraftVersionsDescending(): List<String> {
    return this.distinct().sortedWith { a, b -> compareMinecraftVersions(b, a) }
}

val DEFAULT_MINECRAFT_FALLBACK_VERSIONS: List<String> = listOf(
    "1.21.4", "1.21.3", "1.21.1", "1.20.6", "1.20.4", "1.20.1", "1.19.4", "1.18.2", "1.16.5"
)

/**
 * Computes the first unused port starting from [startingPort] that is not in [existingServers].
 */
fun findNextAvailablePort(
    existingServers: Collection<MinecraftServer>,
    startingPort: Int = 25565
): Int {
    val usedPorts = existingServers.map { it.port }.toSet()
    var candidate = startingPort
    while (usedPorts.contains(candidate)) {
        candidate++
    }
    return candidate
}
