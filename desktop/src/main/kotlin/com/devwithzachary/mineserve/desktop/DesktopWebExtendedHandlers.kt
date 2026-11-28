package com.devwithzachary.mineserve.desktop

import com.devwithzachary.mineserve.auth.PanelUser
import com.devwithzachary.mineserve.auth.Permission
import com.devwithzachary.mineserve.auth.UserRepository
import com.devwithzachary.mineserve.model.MinecraftServer
import java.io.File
import java.io.OutputStream

internal class DesktopWebExtendedHandlers(
    paths: DesktopDataPaths,
    serverRepository: DesktopServerRepository,
    processManager: DesktopProcessManager,
    softwareManager: DesktopServerSoftwareManager,
    networkManager: DesktopNetworkManager,
    userRepository: UserRepository,
    actualWebPortProvider: () -> Int
) {
    private val automation = DesktopWebAutomationHandlers(paths, serverRepository, processManager, userRepository)
    private val plugins = DesktopWebPluginHandlers(serverRepository, processManager, softwareManager, userRepository)
    private val world = DesktopWebWorldHandlers(paths, serverRepository, processManager, softwareManager, userRepository, actualWebPortProvider)
    private val network = DesktopWebNetworkHandlers(paths, serverRepository, networkManager, userRepository, actualWebPortProvider)

    fun handlePerformanceRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        currentUser: PanelUser,
        effectiveIp: String,
        requirePerm: (Permission) -> Boolean
    ) = automation.handlePerformanceRoutes(out, method, server, sub, currentUser, effectiveIp, requirePerm)

    fun handleCrashRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String,
        requirePerm: (Permission) -> Boolean
    ) = automation.handleCrashRoutes(out, method, server, sub, body, currentUser, effectiveIp, requirePerm)

    suspend fun handlePluginsRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        queryParams: Map<String, String>,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String
    ) = plugins.handlePluginsRoutes(out, method, server, sub, queryParams, body, currentUser, effectiveIp)

    fun handlePluginUpload(
        out: OutputStream,
        serverId: String,
        queryParams: Map<String, String>,
        tmpFile: File,
        user: PanelUser,
        effectiveIp: String
    ) = plugins.handlePluginUpload(out, serverId, queryParams, tmpFile, user, effectiveIp)

    suspend fun handleWorldRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        subAction: String?,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String
    ) = world.handleWorldRoutes(out, method, server, sub, subAction, body, currentUser, effectiveIp)

    suspend fun handleWorldImport(
        out: OutputStream,
        serverId: String,
        queryParams: Map<String, String>,
        tmpFile: File,
        user: PanelUser,
        effectiveIp: String
    ) = world.handleWorldImport(out, serverId, queryParams, tmpFile, user, effectiveIp)

    suspend fun handleLiveMapRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String,
        requirePerm: (Permission) -> Boolean
    ) = world.handleLiveMapRoutes(out, method, server, sub, body, currentUser, effectiveIp, requirePerm)

    fun handleNetworkRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String
    ) = network.handleNetworkRoutes(out, method, server, sub, body, currentUser, effectiveIp)

    fun handleAutomationRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        subAction: String? = null,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String
    ) = automation.handleAutomationRoutes(out, method, server, sub, subAction, body, currentUser, effectiveIp)

    fun handleDiscordRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String
    ) = automation.handleDiscordRoutes(out, method, server, sub, body, currentUser, effectiveIp)

    fun handleProxyRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String,
        accessibleServerIds: Set<String>? = null
    ) = network.handleProxyRoutes(out, method, server, body, currentUser, effectiveIp, accessibleServerIds)

    fun buildNetworkSummary(server: MinecraftServer) = network.buildNetworkSummary(server)

    fun handleShareRoute(out: OutputStream, method: String, server: MinecraftServer) =
        network.handleShareRoute(out, method, server)
}
