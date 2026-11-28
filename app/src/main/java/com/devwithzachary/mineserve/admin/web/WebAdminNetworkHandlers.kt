package com.devwithzachary.mineserve.admin.web

import android.content.Context
import com.devwithzachary.mineserve.cloud.MineServeCloudManager
import com.devwithzachary.mineserve.engine.ProxyNetworkManager
import com.devwithzachary.mineserve.engine.ServerProcessManager
import com.devwithzachary.mineserve.model.DiscordWebhookConfig
import com.devwithzachary.mineserve.net.discord.DiscordWebhookClient
import com.devwithzachary.mineserve.model.ProxyRoute
import com.devwithzachary.mineserve.model.TunnelProvider
import com.devwithzachary.mineserve.net.portforward.PortForwardManager
import com.devwithzachary.mineserve.net.portforward.PortForwardProtocol
import com.devwithzachary.mineserve.net.portforward.PortForwardState
import com.devwithzachary.mineserve.repository.ServerRepository
import com.devwithzachary.mineserve.tunnel.TunnelManager
import com.devwithzachary.mineserve.tunnel.TunnelState
import com.devwithzachary.mineserve.util.QrCodeUtils
import org.json.JSONArray
import org.json.JSONObject


internal class WebAdminNetworkHandlers(
    private val context: Context,
    private val webAdminPort: Int,
    private val serverRepository: ServerRepository,
    private val processManager: ServerProcessManager,
    private val tunnelManager: TunnelManager,
    private val portForwardManager: PortForwardManager
) {
    private val cloudManager by lazy { MineServeCloudManager.getInstance(context) }

    fun handleGetNetwork(serverId: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val tCfg = server.tunnelConfig
        val tState = tunnelManager.getTunnelState(serverId)
        val pfCfg = server.portForwardConfig
        val pfState = portForwardManager.getState(serverId)

        val tStateObj = when (tState) {
            is TunnelState.Disconnected -> JSONObject().put("status", "disconnected")
            is TunnelState.Connecting -> JSONObject()
                .put("status", "connecting")
                .put("message", tState.message)
                .put("claimUrl", tState.claimUrl ?: "")
            is TunnelState.Connected -> JSONObject()
                .put("status", "connected")
                .put("fullAddress", tState.fullAddress)
                .put("publicHost", tState.publicHost)
                .put("publicPort", tState.publicPort)
            is TunnelState.Error -> JSONObject()
                .put("status", "error")
                .put("errorMessage", tState.errorMessage)
        }

        val pfStateObj = when (pfState) {
            is PortForwardState.Idle -> JSONObject().put("status", "idle")
            is PortForwardState.Discovering -> JSONObject().put("status", "discovering").put("message", pfState.message)
            is PortForwardState.Mapped -> JSONObject()
                .put("status", "mapped")
                .put("directAddress", pfState.directAddress)
                .put("externalIp", pfState.externalIp)
                .put("externalPort", pfState.externalPort)
                .put("gatewayName", pfState.gatewayName)
            is PortForwardState.Failed -> JSONObject().put("status", "failed").put("reason", pfState.reason)
        }

        return webApiOk(
            JSONObject()
                .put("localIp", portForwardManager.getLocalWifiIpAddress() ?: "")
                .put("tunnelConfig", JSONObject()
                    .put("provider", tCfg.provider.name)
                    .put("autoStart", tCfg.autoStart)
                    .put("customRelayHost", tCfg.customRelayHost)
                    .put("customRelayPort", tCfg.customRelayPort)
                    .put("playitSecretSet", tCfg.playitSecret.isNotBlank())
                    .put("cloudSubdomain", tCfg.cloudSubdomain)
                    .put("cloudRegion", tCfg.cloudRegion)
                    .put("cloudDomain", tCfg.cloudDomain))
                .put("tunnelState", tStateObj)
                .put("portForwardConfig", JSONObject()
                    .put("autoForward", pfCfg.autoForward)
                    .put("protocol", pfCfg.protocol.name)
                    .put("leaseDurationSeconds", pfCfg.leaseDurationSeconds))
                .put("portForwardState", pfStateObj)
        )
    }

    fun handleGetShareInfo(serverId: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val localIp = portForwardManager.getLocalWifiIpAddress().orEmpty()
        val lanAvailable = localIp.isNotBlank()
        val lanAddress = if (lanAvailable) "$localIp:${server.port}" else ""
        val lanBedrockLink = if (lanAvailable) QrCodeUtils.buildBedrockDeepLink(server.name, localIp, server.port) else ""
        val lanInvite = if (lanAvailable) {
            QrCodeUtils.buildInviteText(
                serverName = server.name,
                serverType = server.type.displayName,
                version = server.version,
                host = localIp,
                port = server.port,
                isPublic = false
            )
        } else ""
        val lanObj = JSONObject()
            .put("available", lanAvailable)
            .put("host", localIp)
            .put("port", if (lanAvailable) server.port else 0)
            .put("address", lanAddress)
            .put("bedrockLink", lanBedrockLink)
            .put("inviteText", lanInvite)
            .put("qrSvg", if (lanAvailable) QrCodeUtils.generateSvg(lanBedrockLink) else "")

        val providerLabel = when (server.tunnelConfig.provider) {
            TunnelProvider.MINESERVE_CLOUD -> "MineServe Cloud"
            TunnelProvider.BORE -> "Bore"
            TunnelProvider.CUSTOM_BORE -> "Custom Bore"
            TunnelProvider.PLAYIT -> "Playit.gg"
        }
        val tState = tunnelManager.getTunnelState(serverId)
        val pfState = portForwardManager.getState(serverId)
        val publicObj = when {
            tState is TunnelState.Connected -> {
                val bedrockLink = QrCodeUtils.buildBedrockDeepLink(server.name, tState.publicHost, tState.publicPort)
                JSONObject()
                    .put("available", true)
                    .put("status", "connected")
                    .put("method", providerLabel)
                    .put("host", tState.publicHost)
                    .put("port", tState.publicPort)
                    .put("address", tState.fullAddress)
                    .put("panelUrl", "")
                    .put("claimUrl", "")
                    .put("message", "")
                    .put("bedrockLink", bedrockLink)
                    .put(
                        "inviteText",
                        QrCodeUtils.buildInviteText(
                            serverName = server.name,
                            serverType = server.type.displayName,
                            version = server.version,
                            host = tState.publicHost,
                            port = tState.publicPort,
                            isPublic = true,
                            methodLabel = providerLabel,
                            displayAddress = tState.fullAddress
                        )
                    )
                    .put("qrSvg", QrCodeUtils.generateSvg(bedrockLink))
            }
            pfState is PortForwardState.Mapped -> {
                val bedrockLink = QrCodeUtils.buildBedrockDeepLink(server.name, pfState.externalIp, pfState.externalPort)
                JSONObject()
                    .put("available", true)
                    .put("status", "mapped")
                    .put("method", "UPnP / NAT-PMP")
                    .put("host", pfState.externalIp)
                    .put("port", pfState.externalPort)
                    .put("address", pfState.directAddress)
                    .put("panelUrl", "")
                    .put("claimUrl", "")
                    .put("message", "")
                    .put("bedrockLink", bedrockLink)
                    .put(
                        "inviteText",
                        QrCodeUtils.buildInviteText(
                            serverName = server.name,
                            serverType = server.type.displayName,
                            version = server.version,
                            host = pfState.externalIp,
                            port = pfState.externalPort,
                            isPublic = true,
                            methodLabel = "UPnP / NAT-PMP",
                            displayAddress = pfState.directAddress
                        )
                    )
                    .put("qrSvg", QrCodeUtils.generateSvg(bedrockLink))
            }
            else -> {
                val status = when (tState) {
                    is TunnelState.Connecting -> "connecting"
                    is TunnelState.Error -> "error"
                    else -> "disconnected"
                }
                val claimUrl = (tState as? TunnelState.Connecting)?.claimUrl.orEmpty()
                val msg = when (tState) {
                    is TunnelState.Connecting -> tState.message
                    is TunnelState.Error -> tState.errorMessage
                    else -> "Public Online Link is currently offline. Start a tunnel in Network & Public Access."
                }
                JSONObject()
                    .put("available", false)
                    .put("status", status)
                    .put("method", providerLabel)
                    .put("host", "")
                    .put("port", 0)
                    .put("address", "")
                    .put("panelUrl", "")
                    .put("claimUrl", claimUrl)
                    .put("message", msg)
                    .put("bedrockLink", "")
                    .put("inviteText", "")
                    .put("qrSvg", "")
            }
        }

        return webApiOk(
            JSONObject()
                .put("serverName", server.name)
                .put("serverType", server.type.displayName)
                .put("version", server.version)
                .put("port", server.port)
                .put("lan", lanObj)
                .put("public", publicObj)
        )
    }

    suspend fun handleTunnelAction(serverId: String, body: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val json = parseWebJsonObject(body)
        val action = json.optString("action", "save").lowercase()

        val provider = runCatching { TunnelProvider.valueOf(json.optString("provider", server.tunnelConfig.provider.name)) }
            .getOrDefault(server.tunnelConfig.provider)
        val updatedTunnelCfg = server.tunnelConfig.copy(
            provider = provider,
            autoStart = json.optBoolean("autoStart", server.tunnelConfig.autoStart),
            customRelayHost = json.optString("customRelayHost", server.tunnelConfig.customRelayHost).trim().ifBlank { "bore.pub" },
            customRelayPort = json.optInt("customRelayPort", server.tunnelConfig.customRelayPort).coerceIn(1, 65535),
            playitSecret = json.optString("playitSecret", "").takeIf { it.isNotBlank() } ?: server.tunnelConfig.playitSecret,
            cloudSubdomain = json.optString("cloudSubdomain", server.tunnelConfig.cloudSubdomain).trim().lowercase(),
            cloudRegion = json.optString("cloudRegion", server.tunnelConfig.cloudRegion).trim().ifBlank { "us-east" },
            cloudDomain = json.optString("cloudDomain", server.tunnelConfig.cloudDomain).trim().ifBlank { "play.mineserve.app" }
        )
        val updatedServer = server.copy(tunnelConfig = updatedTunnelCfg)
        serverRepository.updateServer(updatedServer)

        when (action) {
            "start" -> tunnelManager.startTunnel(updatedServer)
            "stop" -> tunnelManager.stopTunnel(serverId)
        }
        return webApiOk(JSONObject().put("success", true))
    }

    suspend fun handlePortForwardAction(serverId: String, body: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val json = parseWebJsonObject(body)
        val action = json.optString("action", "save").lowercase()

        val protocol = runCatching { PortForwardProtocol.valueOf(json.optString("protocol", server.portForwardConfig.protocol.name)) }
            .getOrDefault(server.portForwardConfig.protocol)
        val updatedPfCfg = server.portForwardConfig.copy(
            autoForward = json.optBoolean("autoForward", server.portForwardConfig.autoForward),
            protocol = protocol,
            leaseDurationSeconds = json.optInt("leaseDurationSeconds", server.portForwardConfig.leaseDurationSeconds).coerceAtLeast(0)
        )
        val updatedServer = server.copy(portForwardConfig = updatedPfCfg)
        serverRepository.updateServer(updatedServer)

        when (action) {
            "start" -> portForwardManager.forwardPortAsync(updatedServer)
            "stop" -> portForwardManager.releasePort(serverId)
        }
        return webApiOk(JSONObject().put("success", true))
    }

    // --- Backups ---


    fun handleGetDiscord(serverId: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val cfg = server.discordWebhookConfig
        return webApiOk(
            JSONObject()
                .put("enabled", cfg.enabled)
                .put("webhookUrl", cfg.webhookUrl)
                .put("notifyServerStart", cfg.notifyServerStart)
                .put("notifyServerStop", cfg.notifyServerStop)
                .put("notifyServerCrash", cfg.notifyServerCrash)
                .put("notifyPlayerJoin", cfg.notifyPlayerJoin)
                .put("notifyPlayerLeave", cfg.notifyPlayerLeave)
                .put("notifyBackupComplete", cfg.notifyBackupComplete)
                .put("includePlayerSkins", cfg.includePlayerSkins)
        )
    }

    suspend fun handleSaveDiscord(serverId: String, body: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val json = parseWebJsonObject(body)
        val updatedCfg = DiscordWebhookConfig(
            enabled = json.optBoolean("enabled", server.discordWebhookConfig.enabled),
            webhookUrl = json.optString("webhookUrl", server.discordWebhookConfig.webhookUrl).trim(),
            notifyServerStart = json.optBoolean("notifyServerStart", server.discordWebhookConfig.notifyServerStart),
            notifyServerStop = json.optBoolean("notifyServerStop", server.discordWebhookConfig.notifyServerStop),
            notifyServerCrash = json.optBoolean("notifyServerCrash", server.discordWebhookConfig.notifyServerCrash),
            notifyPlayerJoin = json.optBoolean("notifyPlayerJoin", server.discordWebhookConfig.notifyPlayerJoin),
            notifyPlayerLeave = json.optBoolean("notifyPlayerLeave", server.discordWebhookConfig.notifyPlayerLeave),
            notifyBackupComplete = json.optBoolean("notifyBackupComplete", server.discordWebhookConfig.notifyBackupComplete),
            includePlayerSkins = json.optBoolean("includePlayerSkins", server.discordWebhookConfig.includePlayerSkins)
        )
        val updatedServer = server.copy(discordWebhookConfig = updatedCfg)
        serverRepository.updateServer(updatedServer)
        processManager.updateSessionServerConfig(updatedServer)
        return webApiOk(JSONObject().put("success", true))
    }

    suspend fun handleTestDiscord(serverId: String, body: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val url = parseWebJsonObject(body).optString("webhookUrl", server.discordWebhookConfig.webhookUrl).trim()
        val result = DiscordWebhookClient.sendTestMessage(url, server.name)
        return result.fold(
            onSuccess = { webApiOk(JSONObject().put("success", true)) },
            onFailure = { err -> webApiBadRequest(err.message ?: "Failed to send Discord test webhook.") }
        )
    }

    // --- Proxy Network & Loopback ---

    suspend fun handleGetProxy(serverId: String, accessibleServerIds: Set<String>? = null): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        if (server.type.isProxy) {
            val allServers = serverRepository.servers.value
            val candidates = JSONArray()
            for (b in allServers) {
                if (b.id == server.id || b.type.isProxy) continue
                if (accessibleServerIds != null && !accessibleServerIds.contains(b.id)) continue
                val existing = server.proxyConfig.routes.firstOrNull { it.targetServerId == b.id }
                candidates.put(
                    JSONObject()
                        .put("id", b.id)
                        .put("name", b.name)
                        .put("type", b.type.displayName)
                        .put("port", b.port)
                        .put("linked", existing != null)
                        .put("alias", existing?.alias ?: ProxyNetworkManager.sanitizeAlias(b.name))
                )
            }
            return webApiOk(
                JSONObject()
                    .put("isProxy", true)
                    .put("proxyType", server.type.displayName)
                    .put("onlineMode", server.proxyConfig.onlineMode)
                    .put("candidates", candidates)
            )
        } else {
            val props = serverRepository.loadServerProperties(serverId)
            return webApiOk(
                JSONObject()
                    .put("isProxy", false)
                    .put("loopbackOnly", props.serverIp.trim() == "127.0.0.1")
            )
        }
    }

    suspend fun handleSaveProxy(serverId: String, body: String, accessibleServerIds: Set<String>? = null): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val json = parseWebJsonObject(body)
        if (server.type.isProxy) {
            val allServers = serverRepository.servers.value
            val targetIds = json.optJSONArray("linkedServerIds") ?: JSONArray()
            val routes = mutableListOf<ProxyRoute>()
            for (i in 0 until targetIds.length()) {
                val tid = targetIds.optString(i, "")
                if (accessibleServerIds != null && !accessibleServerIds.contains(tid)) {
                    return WebApiResult(403, "Forbidden", JSONObject().put("error", "Access denied to backend server $tid"))
                }
                val backend = allServers.firstOrNull { it.id == tid && !it.type.isProxy } ?: continue
                routes.add(
                    ProxyRoute(
                        alias = ProxyNetworkManager.sanitizeAlias(backend.name),
                        targetServerId = backend.id,
                        host = "127.0.0.1",
                        port = backend.port
                    )
                )
            }
            val onlineMode = json.optBoolean("onlineMode", server.proxyConfig.onlineMode)
            val draft = server.copy(
                proxyConfig = server.proxyConfig.copy(
                    routes = routes,
                    tryOrder = routes.map { it.alias },
                    onlineMode = onlineMode
                )
            )
            val appliedCfg = ProxyNetworkManager.applyProxyConfig(
                proxyServer = draft,
                proxyDir = serverRepository.getServerDirectory(serverId),
                allServers = allServers
            )
            serverRepository.updateServer(draft.copy(proxyConfig = appliedCfg))

            if (json.optBoolean("bindBackendsLoopback", false)) {
                routes.forEach { r ->
                    ProxyNetworkManager.setBackendLoopbackMode(serverRepository, r.targetServerId, true)
                }
            }
            return webApiOk(JSONObject().put("success", true).put("linkedCount", routes.size))
        } else {
            val loopbackOnly = json.optBoolean("loopbackOnly", false)
            ProxyNetworkManager.setBackendLoopbackMode(serverRepository, serverId, loopbackOnly)
            return webApiOk(JSONObject().put("success", true).put("loopbackOnly", loopbackOnly))
        }
    }


    fun handleGetCloudStatus(): WebApiResult {
        val st = cloudManager.state.value
        val p = st.profile
        val subArr = JSONArray()
        p?.activeSubdomainDetails?.forEach { d ->
            subArr.put(
                JSONObject()
                    .put("subdomain", d.subdomain)
                    .put("domain", d.domain)
                    .put("region", d.region)
                    .put("hostname", "${d.subdomain}.${d.domain}")
            )
        }
        val obj = JSONObject()
            .put("isLinked", st.isLinked)
            .put("isPlayStore", com.devwithzachary.mineserve.BuildConfig.IS_PLAY_STORE)
            .put("email", p?.email ?: "")
            .put("tier", p?.tier ?: "FREE")
            .put("storageUsedBytes", p?.storageUsedBytes ?: 0L)
            .put("storageQuotaBytes", p?.storageQuotaBytes ?: 0L)
            .put("activeSubdomains", JSONArray(p?.activeSubdomains ?: emptyList<String>()))
            .put("subdomainDetails", subArr)
        return webApiOk(obj)
    }

    suspend fun handleRefreshCloudStatus(): WebApiResult {
        val okRefresh = cloudManager.refreshProfile()
        val res = handleGetCloudStatus()
        res.body.put("refreshed", okRefresh)
        return res
    }

    suspend fun handleRequestCloudOtp(body: String): WebApiResult {
        val email = parseWebJsonObject(body).optString("email", "")
        return cloudManager.requestEmailOtp(email).fold(
            onSuccess = { webApiOk(JSONObject().put("success", true)) },
            onFailure = { err -> webApiBadRequest(err.message ?: "Failed to send verification code.") }
        )
    }

    suspend fun handleVerifyCloudOtp(body: String): WebApiResult {
        val j = parseWebJsonObject(body)
        val email = j.optString("email", "")
        val code = j.optString("code", "")
        return cloudManager.verifyEmailOtp(email, code).fold(
            onSuccess = {
                val st = handleGetCloudStatus().body
                webApiOk(JSONObject().put("success", true).put("account", st))
            },
            onFailure = { err -> webApiBadRequest(err.message ?: "Invalid verification code.") }
        )
    }

    fun handleLogoutCloud(): WebApiResult {
        cloudManager.signOut()
        return webApiOk(JSONObject().put("success", true))
    }


}
