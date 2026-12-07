package com.devwithzachary.mineserve.desktop

import com.devwithzachary.mineserve.auth.PanelUser
import com.devwithzachary.mineserve.auth.UserRepository
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ProxyRoute
import com.devwithzachary.mineserve.model.ProxyServerConfig
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.model.TunnelProvider
import com.devwithzachary.mineserve.net.http.WebAdminPayloadBuilders
import com.devwithzachary.mineserve.net.http.WebHttpUtils
import com.devwithzachary.mineserve.net.http.WebSharePublicInfo
import com.devwithzachary.mineserve.net.portforward.PortForwardProtocol
import com.devwithzachary.mineserve.net.tunnel.CloudTunnelProtocolHelper
import java.io.File
import java.io.OutputStream
import org.json.JSONArray
import org.json.JSONObject


internal class DesktopWebNetworkHandlers(
    private val paths: DesktopDataPaths,
    private val serverRepository: DesktopServerRepository,
    private val networkManager: DesktopNetworkManager,
    private val userRepository: UserRepository,
    private val actualWebPortProvider: () -> Int
) {

    fun handleNetworkRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String
    ) {
        when {
            sub == null && method == "GET" -> {
                val tCfg = server.tunnelConfig
                val pfCfg = server.portForwardConfig
                val tState = networkManager.getTunnelState(server.id)
                val pfState = networkManager.getPortForwardState(server.id)

                val tStateObj = when (tState) {
                    is DesktopTunnelState.Disconnected -> JSONObject().put("status", "disconnected")
                    is DesktopTunnelState.Connecting -> JSONObject()
                        .put("status", "connecting")
                        .put("message", tState.message)
                        .put("claimUrl", tState.claimUrl ?: "")
                    is DesktopTunnelState.Connected -> JSONObject()
                        .put("status", "connected")
                        .put("fullAddress", tState.fullAddress)
                        .put("publicHost", tState.publicHost)
                        .put("publicPort", tState.publicPort)
                        .put("panelUrl", tState.panelUrl ?: "")
                    is DesktopTunnelState.Error -> JSONObject()
                        .put("status", "error")
                        .put("errorMessage", tState.errorMessage)
                }

                val pfStateObj = when (pfState) {
                    is DesktopPortForwardState.Idle -> JSONObject().put("status", "idle")
                    is DesktopPortForwardState.Discovering -> JSONObject().put("status", "discovering").put("message", pfState.message)
                    is DesktopPortForwardState.Mapped -> JSONObject()
                        .put("status", "mapped")
                        .put("directAddress", pfState.directAddress)
                        .put("externalIp", pfState.externalIp)
                        .put("externalPort", pfState.externalPort)
                        .put("gatewayName", pfState.gatewayName)
                    is DesktopPortForwardState.Failed -> JSONObject().put("status", "failed").put("reason", pfState.reason)
                }

                DesktopWebJsonUtils.sendJson(
                    out, 200, "OK",
                    JSONObject()
                        .put("localIp", DesktopHostTelemetry.getLocalIpAddress() ?: "127.0.0.1")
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
            sub == "tunnel" && method == "POST" -> {
                val j = DesktopWebJsonUtils.parseJson(body)
                val act = j.optString("action", "save").lowercase()
                val provider = runCatching { TunnelProvider.valueOf(j.optString("provider", server.tunnelConfig.provider.name)) }
                    .getOrDefault(server.tunnelConfig.provider)
                val updatedCfg = server.tunnelConfig.copy(
                    provider = provider,
                    autoStart = j.optBoolean("autoStart", server.tunnelConfig.autoStart),
                    customRelayHost = j.optString("customRelayHost", server.tunnelConfig.customRelayHost).trim().ifBlank { "bore.pub" },
                    customRelayPort = j.optInt("customRelayPort", server.tunnelConfig.customRelayPort).coerceIn(1, 65535),
                    playitSecret = j.optString("playitSecret", "").takeIf { it.isNotBlank() } ?: server.tunnelConfig.playitSecret,
                    cloudSubdomain = j.optString("cloudSubdomain", server.tunnelConfig.cloudSubdomain).trim().lowercase(),
                    cloudRegion = j.optString("cloudRegion", server.tunnelConfig.cloudRegion).trim().ifBlank { "us-east" },
                    cloudDomain = j.optString("cloudDomain", server.tunnelConfig.cloudDomain).trim().ifBlank { "play.mineserve.app" }
                )
                val updated = server.copy(tunnelConfig = updatedCfg)
                serverRepository.updateServer(updated)
                when (act) {
                    "start" -> networkManager.startTunnel(updated)
                    "stop" -> networkManager.stopTunnel(server.id)
                }
                userRepository.recordAudit(currentUser, "TUNNEL_${act.uppercase()}", server.name, provider.name, effectiveIp)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true))
            }
            sub == "portforward" && method == "POST" -> {
                val j = DesktopWebJsonUtils.parseJson(body)
                val act = j.optString("action", "save").lowercase()
                val protocol = runCatching { PortForwardProtocol.valueOf(j.optString("protocol", server.portForwardConfig.protocol.name)) }
                    .getOrDefault(server.portForwardConfig.protocol)
                val updatedPf = server.portForwardConfig.copy(
                    autoForward = j.optBoolean("autoForward", server.portForwardConfig.autoForward),
                    protocol = protocol,
                    leaseDurationSeconds = j.optInt("leaseDurationSeconds", server.portForwardConfig.leaseDurationSeconds).coerceAtLeast(0)
                )
                val updated = server.copy(portForwardConfig = updatedPf)
                serverRepository.updateServer(updated)
                when (act) {
                    "start" -> networkManager.startPortForward(updated)
                    "stop" -> networkManager.releasePortForward(server.id)
                }
                userRepository.recordAudit(currentUser, "PORTFORWARD_${act.uppercase()}", server.name, protocol.name, effectiveIp)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true))
            }
            else -> DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "Unknown network route"))
        }
    }


    private fun sanitizeProxyAlias(raw: String): String =
        DesktopProxyConfigWriter.sanitizeProxyAlias(raw)

    private fun applyLinuxProxyConfig(
        proxyServer: MinecraftServer,
        proxyDir: File,
        allServers: List<MinecraftServer>
    ): ProxyServerConfig = DesktopProxyConfigWriter.generateProxyConfigs(
        proxyServer = proxyServer,
        cfg = proxyServer.proxyConfig,
        proxyDir = proxyDir,
        allServers = allServers
    )

    fun handleProxyRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String,
        accessibleServerIds: Set<String>? = null
    ) {
        if (method == "GET") {
            if (server.type.isProxy) {
                val candidates = JSONArray()
                serverRepository.servers.value
                    .filter { it.id != server.id && !it.type.isProxy && (accessibleServerIds == null || accessibleServerIds.contains(it.id)) }
                    .forEach { b ->
                        val existing = server.proxyConfig.routes.firstOrNull { it.targetServerId == b.id }
                        candidates.put(
                            JSONObject()
                                .put("id", b.id)
                                .put("name", b.name)
                                .put("type", b.type.displayName)
                                .put("port", b.port)
                                .put("linked", existing != null)
                                .put("alias", existing?.alias ?: sanitizeProxyAlias(b.name))
                        )
                    }
                DesktopWebJsonUtils.sendJson(
                    out, 200, "OK",
                    JSONObject()
                        .put("isProxy", true)
                        .put("proxyType", server.type.displayName)
                        .put("onlineMode", server.proxyConfig.onlineMode)
                        .put("candidates", candidates)
                )
            } else {
                val props = serverRepository.loadServerProperties(server.id)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("isProxy", false).put("loopbackOnly", props.serverIp.trim() == "127.0.0.1"))
            }
        } else if (method == "POST") {
            val j = DesktopWebJsonUtils.parseJson(body)
            if (server.type.isProxy) {
                val allServers = serverRepository.servers.value
                val targetIds = j.optJSONArray("linkedServerIds") ?: JSONArray()
                val routes = mutableListOf<ProxyRoute>()
                for (i in 0 until targetIds.length()) {
                    val tid = targetIds.optString(i, "")
                    if (accessibleServerIds != null && !accessibleServerIds.contains(tid)) {
                        DesktopWebJsonUtils.sendJson(out, 403, "Forbidden", JSONObject().put("error", "Access denied to backend server $tid"))
                        return
                    }
                    val backend = allServers.firstOrNull { it.id == tid && !it.type.isProxy } ?: continue
                    routes.add(
                        ProxyRoute(
                            alias = sanitizeProxyAlias(backend.name),
                            targetServerId = backend.id,
                            host = "127.0.0.1",
                            port = backend.port
                        )
                    )
                }
                val onlineMode = j.optBoolean("onlineMode", server.proxyConfig.onlineMode)
                val draft = server.copy(
                    proxyConfig = server.proxyConfig.copy(
                        routes = routes,
                        tryOrder = routes.map { it.alias },
                        onlineMode = onlineMode
                    )
                )
                val appliedCfg = applyLinuxProxyConfig(
                    proxyServer = draft,
                    proxyDir = serverRepository.getServerDirectory(server.id),
                    allServers = allServers
                )
                serverRepository.updateServer(draft.copy(proxyConfig = appliedCfg))

                if (j.optBoolean("bindBackendsLoopback", false)) {
                    routes.forEach { r ->
                        val bProps = serverRepository.loadServerProperties(r.targetServerId)
                        serverRepository.saveServerProperties(
                            r.targetServerId,
                            bProps.copy(serverIp = "127.0.0.1", onlineMode = false)
                        )
                    }
                }
                userRepository.recordAudit(currentUser, "PROXY_CONFIG", server.name, "Linked ${routes.size} backend(s)", effectiveIp)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true).put("linkedCount", routes.size))
            } else {
                val loopback = j.optBoolean("loopbackOnly", false)
                val props = serverRepository.loadServerProperties(server.id)
                serverRepository.saveServerProperties(
                    server.id,
                    props.copy(
                        serverIp = if (loopback) "127.0.0.1" else "",
                        onlineMode = if (loopback) false else props.onlineMode
                    )
                )
                userRepository.recordAudit(currentUser, "PROXY_LOOPBACK", server.name, "loopbackOnly=$loopback", effectiveIp)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true).put("loopbackOnly", loopback))
            }
        } else {
            DesktopWebJsonUtils.sendJson(out, 405, "Method Not Allowed", JSONObject().put("error", "Method not allowed"))
        }
    }

    fun buildNetworkSummary(server: MinecraftServer): JSONObject {
        val localIp = DesktopHostTelemetry.getLocalIpAddress() ?: "127.0.0.1"
        val tState = networkManager.getTunnelState(server.id)
        val pfState = networkManager.getPortForwardState(server.id)
        val providerLabel = when (server.tunnelConfig.provider) {
            TunnelProvider.MINESERVE_CLOUD -> "MineServe Cloud"
            TunnelProvider.BORE -> "Bore"
            TunnelProvider.CUSTOM_BORE -> "Custom Bore"
            TunnelProvider.PLAYIT -> "Playit.gg"
        }
        val tunnelStatus = when (tState) {
            is DesktopTunnelState.Connected -> "connected"
            is DesktopTunnelState.Connecting -> "connecting"
            is DesktopTunnelState.Error -> "error"
            is DesktopTunnelState.Disconnected -> "disconnected"
        }
        val tunnelAddress = (tState as? DesktopTunnelState.Connected)?.fullAddress.orEmpty()
        val panelUrl = (tState as? DesktopTunnelState.Connected)?.panelUrl.orEmpty()
        val tunnelMessage = when (tState) {
            is DesktopTunnelState.Connecting -> tState.claimUrl ?: tState.message
            is DesktopTunnelState.Error -> tState.errorMessage
            else -> ""
        }
        val pfStatus = when (pfState) {
            is DesktopPortForwardState.Mapped -> "mapped"
            is DesktopPortForwardState.Discovering -> "discovering"
            is DesktopPortForwardState.Failed -> "failed"
            is DesktopPortForwardState.Idle -> "idle"
        }
        val directAddress = (pfState as? DesktopPortForwardState.Mapped)?.directAddress.orEmpty()
        val pfMessage = when (pfState) {
            is DesktopPortForwardState.Discovering -> pfState.message
            is DesktopPortForwardState.Failed -> pfState.reason
            else -> ""
        }
        val publicAddress = when {
            tunnelAddress.isNotBlank() -> tunnelAddress
            directAddress.isNotBlank() -> directAddress
            else -> ""
        }
        val activeMethod = when {
            tunnelAddress.isNotBlank() -> providerLabel
            directAddress.isNotBlank() -> "UPnP / NAT-PMP"
            tunnelStatus == "connecting" -> providerLabel
            pfStatus == "discovering" -> "UPnP / NAT-PMP"
            else -> ""
        }
        val fwCheck = if (tunnelStatus != "connected") {
            DesktopFirewallChecker.checkInboundPort(server.port, isUdp = server.type == ServerType.BEDROCK_BDS)
        } else null
        return JSONObject()
            .put("localAddress", "$localIp:${server.port}")
            .put("publicAddress", publicAddress)
            .put("activeMethod", activeMethod)
            .put("tunnelProvider", server.tunnelConfig.provider.name)
            .put("tunnelProviderLabel", providerLabel)
            .put("tunnelStatus", tunnelStatus)
            .put("tunnelAddress", tunnelAddress)
            .put("panelUrl", panelUrl)
            .put("tunnelMessage", tunnelMessage)
            .put("portForwardStatus", pfStatus)
            .put("directAddress", directAddress)
            .put("portForwardMessage", pfMessage)
            .put("firewallName", fwCheck?.firewallName ?: "")
            .put("firewallWarning", if (fwCheck != null && fwCheck.isActive && !fwCheck.isPortConfirmedOpen) (fwCheck.warningMessage ?: "") else "")
            .put("firewallFixCommand", if (fwCheck != null && fwCheck.isActive && !fwCheck.isPortConfirmedOpen) (fwCheck.fixCommand ?: "") else "")
    }

    fun handleShareRoute(out: OutputStream, method: String, server: MinecraftServer) {
        if (method != "GET") {
            DesktopWebJsonUtils.sendJson(out, 405, "Method Not Allowed", JSONObject().put("error", "Method not allowed"))
            return
        }
        val localIp = DesktopHostTelemetry.getLocalIpAddress() ?: "127.0.0.1"
        val providerLabel = server.tunnelConfig.provider.shortLabel
        val tState = networkManager.getTunnelState(server.id)
        val pfState = networkManager.getPortForwardState(server.id)
        val isCrossPlay = server.type == ServerType.BEDROCK_GEYSER
        val localBedrockPort = CloudTunnelProtocolHelper.resolveLocalBedrockPort(
            server,
            serverRepository.getServerDirectory(server.id)
        )
        val supportsBedrock = server.type == ServerType.BEDROCK_BDS || isCrossPlay || localBedrockPort > 0
        val publicInfo = when {
            tState is DesktopTunnelState.Connected -> {
                val cloudCrossPlayWithoutUdp = isCrossPlay &&
                    server.tunnelConfig.provider == TunnelProvider.MINESERVE_CLOUD &&
                    tState.bedrockPort == null
                WebSharePublicInfo(
                    available = true,
                    status = "connected",
                    method = providerLabel,
                    host = tState.publicHost,
                    port = tState.publicPort,
                    address = tState.fullAddress,
                    panelUrl = tState.panelUrl ?: "",
                    bedrockPort = when {
                        !supportsBedrock -> 0
                        tState.bedrockPort != null -> tState.bedrockPort
                        cloudCrossPlayWithoutUdp -> 0
                        else -> tState.publicPort
                    },
                    bedrockAvailable = supportsBedrock && !cloudCrossPlayWithoutUdp
                )
            }
            pfState is DesktopPortForwardState.Mapped -> WebSharePublicInfo(
                available = true,
                status = "mapped",
                method = "UPnP / NAT-PMP",
                host = pfState.externalIp,
                port = pfState.externalPort,
                address = pfState.directAddress,
                bedrockPort = if (supportsBedrock) pfState.externalPort else 0,
                bedrockAvailable = supportsBedrock
            )
            else -> WebSharePublicInfo(
                available = false,
                status = when (tState) {
                    is DesktopTunnelState.Connecting -> "connecting"
                    is DesktopTunnelState.Error -> "error"
                    else -> "disconnected"
                },
                method = providerLabel,
                claimUrl = (tState as? DesktopTunnelState.Connecting)?.claimUrl.orEmpty(),
                message = when (tState) {
                    is DesktopTunnelState.Connecting -> tState.message
                    is DesktopTunnelState.Error -> tState.errorMessage
                    else -> "Public Online Link is currently offline. Start a tunnel in Network & Public Access."
                }
            )
        }
        val payload = WebAdminPayloadBuilders.buildServerShareJson(server, localIp, publicInfo, localBedrockPort)
        WebHttpUtils.sendResponse(
            out,
            200,
            "OK",
            "application/json; charset=utf-8",
            payload.toByteArray(Charsets.UTF_8)
        )
    }


}
