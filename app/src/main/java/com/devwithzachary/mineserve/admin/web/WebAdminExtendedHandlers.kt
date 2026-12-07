package com.devwithzachary.mineserve.admin.web

import android.content.Context
import com.devwithzachary.mineserve.engine.ServerProcessManager
import com.devwithzachary.mineserve.engine.ServerSoftwareManager
import com.devwithzachary.mineserve.net.portforward.PortForwardManager
import com.devwithzachary.mineserve.repository.BackupRepository
import com.devwithzachary.mineserve.repository.PluginRepository
import com.devwithzachary.mineserve.repository.ServerRepository
import com.devwithzachary.mineserve.tunnel.TunnelManager
import kotlinx.coroutines.CoroutineScope
import java.io.File

internal class WebAdminExtendedHandlers(
    context: Context,
    scope: CoroutineScope,
    webAdminPort: Int,
    serverRepository: ServerRepository,
    processManager: ServerProcessManager,
    serverSoftwareManager: ServerSoftwareManager,
    backupRepository: BackupRepository,
    pluginRepository: PluginRepository,
    tunnelManager: TunnelManager,
    portForwardManager: PortForwardManager
) {
    private val system = WebAdminSystemHandlers(context, serverRepository, processManager)
    private val world = WebAdminWorldHandlers(context, webAdminPort, serverRepository, processManager, serverSoftwareManager, backupRepository, portForwardManager)
    private val network = WebAdminNetworkHandlers(context, webAdminPort, serverRepository, processManager, tunnelManager, portForwardManager)
    private val backups = WebAdminBackupHandlers(context, serverRepository, processManager, backupRepository)
    private val plugins = WebAdminPluginHandlers(scope, serverRepository, processManager, serverSoftwareManager, pluginRepository)

    suspend fun handleGetPerformance(serverId: String) = system.handleGetPerformance(serverId)
    suspend fun handleApplyAikarFlags(serverId: String) = system.handleApplyAikarFlags(serverId)
    fun handleGetAutomation(serverId: String) = system.handleGetAutomation(serverId)
    suspend fun handleSaveAutomation(serverId: String, body: String) = system.handleSaveAutomation(serverId, body)
    suspend fun handleAutomationTask(serverId: String, action: String, body: String) =
        system.handleAutomationTask(serverId, action, body)

    suspend fun handleGetWorld(serverId: String) = world.handleGetWorld(serverId)
    suspend fun handleResetDimension(serverId: String, body: String) = world.handleResetDimension(serverId, body)
    suspend fun handleOptimizeWorld(serverId: String, body: String) = world.handleOptimizeWorld(serverId, body)
    suspend fun exportWorldToTempZip(serverId: String): Pair<File?, WebApiResult?> = world.exportWorldToTempZip(serverId)
    suspend fun handleImportWorld(serverId: String, uploadedZip: File, createBackup: Boolean) =
        world.handleImportWorld(serverId, uploadedZip, createBackup)
    fun handleGetLiveMap(serverId: String) = world.handleGetLiveMap(serverId)
    suspend fun handleInstallLiveMap(serverId: String) = world.handleInstallLiveMap(serverId)
    fun handleSetLiveMapPort(serverId: String, body: String) = world.handleSetLiveMapPort(serverId, body)
    fun handleUninstallLiveMap(serverId: String) = world.handleUninstallLiveMap(serverId)
    suspend fun handleLiveMapRender(serverId: String, body: String) = world.handleLiveMapRender(serverId, body)
    suspend fun handleListRegions(serverId: String) = world.handleListRegions(serverId)
    suspend fun handleDeleteRegion(serverId: String, body: String) = world.handleDeleteRegion(serverId, body)
    fun handleGetPregenStatus(serverId: String) = world.handleGetPregenStatus(serverId)
    fun handlePregenAction(serverId: String, body: String) = world.handlePregenAction(serverId, body)

    fun handleGetNetwork(serverId: String) = network.handleGetNetwork(serverId)
    fun handleGetShareInfo(serverId: String) = network.handleGetShareInfo(serverId)
    suspend fun handleTunnelAction(serverId: String, body: String) = network.handleTunnelAction(serverId, body)
    suspend fun handlePortForwardAction(serverId: String, body: String) = network.handlePortForwardAction(serverId, body)
    fun handleGetDiscord(serverId: String) = network.handleGetDiscord(serverId)
    suspend fun handleSaveDiscord(serverId: String, body: String) = network.handleSaveDiscord(serverId, body)
    suspend fun handleTestDiscord(serverId: String, body: String) = network.handleTestDiscord(serverId, body)
    suspend fun handleGetProxy(serverId: String, accessibleServerIds: Set<String>? = null) =
        network.handleGetProxy(serverId, accessibleServerIds)
    suspend fun handleSaveProxy(serverId: String, body: String, accessibleServerIds: Set<String>? = null) =
        network.handleSaveProxy(serverId, body, accessibleServerIds)
    fun handleGetCloudStatus() = network.handleGetCloudStatus()
    suspend fun handleRefreshCloudStatus() = network.handleRefreshCloudStatus()
    suspend fun handleRequestCloudOtp(body: String) = network.handleRequestCloudOtp(body)
    suspend fun handleVerifyCloudOtp(body: String) = network.handleVerifyCloudOtp(body)
    fun handleLogoutCloud() = network.handleLogoutCloud()

    suspend fun handleListBackups(serverId: String) = backups.handleListBackups(serverId)
    suspend fun handleCreateBackup(serverId: String, body: String) = backups.handleCreateBackup(serverId, body)
    suspend fun handleRestoreBackup(serverId: String, body: String) = backups.handleRestoreBackup(serverId, body)
    suspend fun handleDeleteBackup(serverId: String, body: String) = backups.handleDeleteBackup(serverId, body)
    fun getBackupFile(serverId: String, fileName: String): File? = backups.getBackupFile(serverId, fileName)
    suspend fun handleListCloudBackups(serverId: String) = backups.handleListCloudBackups(serverId)
    suspend fun handleUploadCloudBackup(serverId: String, body: String) = backups.handleUploadCloudBackup(serverId, body)
    suspend fun handleRestoreCloudBackup(serverId: String, body: String) = backups.handleRestoreCloudBackup(serverId, body)
    suspend fun handleDeleteCloudBackup(serverId: String, body: String) = backups.handleDeleteCloudBackup(serverId, body)

    suspend fun handleListPlugins(serverId: String) = plugins.handleListPlugins(serverId)
    suspend fun handlePluginAction(serverId: String, action: String, body: String) =
        plugins.handlePluginAction(serverId, action, body)
    suspend fun handleSearchModrinth(serverId: String, query: String) = plugins.handleSearchModrinth(serverId, query)
    suspend fun handleGetModrinthDetails(serverId: String, projectId: String) = plugins.handleGetModrinthDetails(serverId, projectId)
    suspend fun handleInstallModrinth(serverId: String, body: String) = plugins.handleInstallModrinth(serverId, body)
    fun handleUploadPluginJar(serverId: String, rawFileName: String, uploadedFile: File, force: Boolean = false) =
        plugins.handleUploadPluginJar(serverId, rawFileName, uploadedFile, force)
    fun handleStartModpackImport(serverId: String, mrpackFile: File, rawFileName: String = "modpack.mrpack", force: Boolean = false) =
        plugins.handleStartModpackImport(serverId, mrpackFile, rawFileName, force)
    fun handleGetModpackJobStatus(serverId: String, jobId: String) = plugins.handleGetModpackJobStatus(serverId, jobId)

    fun handleGetSafeguards() = system.handleGetSafeguards()
    fun handleSaveSafeguards(body: String) = system.handleSaveSafeguards(body)
    suspend fun handleCaptureLogcat(filterName: String?) = system.handleCaptureLogcat(filterName)
    suspend fun handleRunSelfTest() = system.handleRunSelfTest()
    suspend fun exportDiagnosticZip(filterName: String?): Pair<File?, WebApiResult?> = system.exportDiagnosticZip(filterName)
    suspend fun handleGetCrashReport(serverId: String) = system.handleGetCrashReport(serverId)
    suspend fun handleApplyCrashFix(serverId: String, body: String) = system.handleApplyCrashFix(serverId, body)
}
