package com.devwithzachary.mineserve.engine

import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ProxyRoute
import com.devwithzachary.mineserve.model.ProxyServerConfig
import com.devwithzachary.mineserve.model.ServerType
import java.io.File
import java.util.UUID

/**
 * Generates Velocity (velocity.toml + forwarding.secret) and BungeeCord (config.yml)
 * configuration files from a proxy server's route and forwarding settings.
 */
object ProxyConfigWriter {

    fun sanitizeAlias(raw: String): String {
        val cleaned = raw.lowercase().replace(Regex("[^a-z0-9_-]"), "-").trim('-')
        return cleaned.ifBlank { "server" }
    }

    fun generateProxyConfigs(
        proxyServer: MinecraftServer,
        config: ProxyServerConfig,
        proxyDir: File,
        allServers: List<MinecraftServer>
    ): ProxyServerConfig {
        proxyDir.mkdirs()
        val secret = config.forwardingSecret.ifBlank { ProxyServerConfig.generateSecret() }
        val resolvedRoutes = config.routes.map { route ->
            val target = allServers.firstOrNull { it.id == route.targetServerId }
            route.copy(
                alias = sanitizeAlias(route.alias),
                port = target?.port ?: route.port
            )
        }
        val tryList = if (config.tryOrder.isNotEmpty()) {
            config.tryOrder.filter { alias -> resolvedRoutes.any { it.alias == alias } }
        } else {
            resolvedRoutes.map { it.alias }
        }.ifEmpty { resolvedRoutes.map { it.alias } }

        when (proxyServer.type) {
            ServerType.VELOCITY -> writeVelocityConfig(proxyServer, config, proxyDir, secret, resolvedRoutes, tryList)
            ServerType.BUNGEECORD -> writeBungeeCordConfig(proxyServer, config, proxyDir, resolvedRoutes, tryList)
            else -> Unit
        }

        return config.copy(
            routes = resolvedRoutes,
            tryOrder = tryList,
            forwardingSecret = secret
        )
    }

    private fun writeVelocityConfig(
        proxyServer: MinecraftServer,
        config: ProxyServerConfig,
        proxyDir: File,
        secret: String,
        resolvedRoutes: List<ProxyRoute>,
        tryList: List<String>
    ) {
        File(proxyDir, "forwarding.secret").writeText(secret)
        val serversBlock = if (resolvedRoutes.isEmpty()) {
            "lobby = \"127.0.0.1:25566\""
        } else {
            resolvedRoutes.joinToString("\n") { "${it.alias} = \"${it.host}:${it.port}\"" }
        }
        val tryArray = if (tryList.isEmpty()) {
            "[\"lobby\"]"
        } else {
            tryList.joinToString(", ", prefix = "[", postfix = "]") { "\"$it\"" }
        }
        val escapedMotd = proxyServer.motd.replace("\"", "\\\"")
        val toml = """
            config-version = "2.7"
            bind = "0.0.0.0:${proxyServer.port}"
            motd = "<green>$escapedMotd</green>"
            show-max-players = 100
            online-mode = ${config.onlineMode}
            force-key-authentication = true
            prevent-client-proxy-connections = false
            player-info-forwarding-mode = "modern"
            forwarding-secret-file = "forwarding.secret"
            announce-forge = false

            [servers]
            $serversBlock
            try = $tryArray

            [forced-hosts]

            [advanced]
            compression-threshold = 256
            compression-level = -1
            login-ratelimit = 3000
            connection-timeout = 5000
            read-timeout = 30000
            haproxy-protocol = false
            tcp-fast-open = false
            bungee-plugin-message-channel = true
            show-ping-requests = false
            failover-on-unexpected-server-disconnect = true
            announce-proxy-commands = true
            log-command-executions = false
            log-player-connections = true
        """.trimIndent() + "\n"
        File(proxyDir, "velocity.toml").writeText(toml)
    }

    private fun writeBungeeCordConfig(
        proxyServer: MinecraftServer,
        config: ProxyServerConfig,
        proxyDir: File,
        resolvedRoutes: List<ProxyRoute>,
        tryList: List<String>
    ) {
        val escapedMotd = proxyServer.motd.replace("'", "''")
        val serversYaml = if (resolvedRoutes.isEmpty()) {
            """
            |  lobby:
            |    motd: '$escapedMotd'
            |    address: 127.0.0.1:25566
            |    restricted: false
            """.trimMargin()
        } else {
            resolvedRoutes.joinToString("\n") { route ->
                """
                |  ${route.alias}:
                |    motd: '$escapedMotd'
                |    address: ${route.host}:${route.port}
                |    restricted: false
                """.trimMargin()
            }
        }
        val prioritiesYaml = if (tryList.isEmpty()) {
            "  - lobby"
        } else {
            tryList.joinToString("\n") { "  - $it" }
        }
        val yml = """
            forge_support: true
            connection_throttle_limit: 3
            timeout: 30000
            online_mode: ${config.onlineMode}
            log_commands: false
            network_compression_threshold: 256
            listeners:
            - query_port: ${proxyServer.port}
              motd: '$escapedMotd'
              tab_list: GLOBAL_PING
              query_enabled: false
              proxy_protocol: false
              forced_hosts: {}
              ping_passthrough: false
              priorities:
            $prioritiesYaml
              bind_local_address: true
              host: 0.0.0.0:${proxyServer.port}
              max_players: 100
              tab_size: 60
              force_default_server: true
            connection_throttle: 4000
            groups: {}
            log_pings: true
            ip_forward: true
            prevent_proxy_connections: false
            servers:
            $serversYaml
            stats: ${UUID.randomUUID()}
        """.trimIndent() + "\n"
        File(proxyDir, "config.yml").writeText(yml)
    }
}
