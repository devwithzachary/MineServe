package com.devwithzachary.mineserve.admin.web

import android.content.Context
import com.devwithzachary.mineserve.api.ModrinthApiClient
import com.devwithzachary.mineserve.cloud.MineServeCloudManager
import com.devwithzachary.mineserve.diagnostics.DiagnosticManager
import com.devwithzachary.mineserve.diagnostics.LogFilterMode
import com.devwithzachary.mineserve.engine.ChunkOptimizer
import com.devwithzachary.mineserve.engine.ProxyNetworkManager
import com.devwithzachary.mineserve.engine.ServerProcessManager
import com.devwithzachary.mineserve.engine.ServerSchedulerManager
import com.devwithzachary.mineserve.engine.ServerSoftwareManager
import com.devwithzachary.mineserve.engine.WorldManager
import com.devwithzachary.mineserve.engine.WorldPregenManager
import com.devwithzachary.mineserve.model.ChunkPruneOptions
import com.devwithzachary.mineserve.model.DimensionType
import com.devwithzachary.mineserve.model.DiscordWebhookConfig
import com.devwithzachary.mineserve.model.InhabitedTimeThreshold
import com.devwithzachary.mineserve.net.discord.DiscordWebhookClient
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ProxyRoute
import com.devwithzachary.mineserve.model.ScheduleFrequency
import com.devwithzachary.mineserve.model.ScheduledTask
import com.devwithzachary.mineserve.model.ScheduledTaskType
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.model.TunnelProvider
import com.devwithzachary.mineserve.model.WebMapPluginType
import com.devwithzachary.mineserve.modpack.ModpackInstaller
import com.devwithzachary.mineserve.net.portforward.PortForwardManager
import com.devwithzachary.mineserve.net.portforward.PortForwardProtocol
import com.devwithzachary.mineserve.net.portforward.PortForwardState
import com.devwithzachary.mineserve.repository.BackupRepository
import com.devwithzachary.mineserve.repository.PluginRepository
import com.devwithzachary.mineserve.repository.ServerRepository
import com.devwithzachary.mineserve.system.SafeguardConfig
import com.devwithzachary.mineserve.system.SafeguardPreferences
import com.devwithzachary.mineserve.tunnel.TunnelManager
import com.devwithzachary.mineserve.tunnel.TunnelState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

import com.devwithzachary.mineserve.util.FileStorageUtils


internal class WebAdminWorldHandlers(
    private val context: Context,
    private val webAdminPort: Int,
    private val serverRepository: ServerRepository,
    private val processManager: ServerProcessManager,
    private val serverSoftwareManager: ServerSoftwareManager,
    private val backupRepository: BackupRepository,
    private val portForwardManager: PortForwardManager
) {
    private val modrinthClient = ModrinthApiClient()
    private fun loaderForServer(server: MinecraftServer): String = loaderForServerType(server.type)

    suspend fun handleGetWorld(serverId: String): WebApiResult {
        serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val serverDir = serverRepository.getServerDirectory(serverId)
        val props = serverRepository.loadServerProperties(serverId)
        val summary = WorldManager.getWorldSummary(serverDir, props.levelName)

        val dimsArr = JSONArray()
        var totalEstimatedChunks = 0
        for (d in summary.dimensions) {
            totalEstimatedChunks += d.totalChunksCount
            dimsArr.put(
                JSONObject()
                    .put("type", d.dimension.name)
                    .put("displayName", d.dimension.displayName)
                    .put("exists", d.exists)
                    .put("sizeBytes", d.sizeBytes)
                    .put("regionFileCount", d.regionFilesCount)
                    .put("estimatedChunks", d.totalChunksCount)
            )
        }
        return webApiOk(
            JSONObject()
                .put("levelName", summary.levelName)
                .put("totalSizeBytes", summary.totalSizeBytes)
                .put("totalEstimatedChunks", totalEstimatedChunks)
                .put("dimensions", dimsArr)
        )
    }

    suspend fun handleResetDimension(serverId: String, body: String): WebApiResult {
        serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        if (processManager.isServerRunning(serverId)) {
            return webApiBadRequest("Stop the server before resetting a dimension.")
        }
        val json = parseWebJsonObject(body)
        val dimType = runCatching { DimensionType.valueOf(json.optString("dimension", "")) }
            .getOrElse { return webApiBadRequest("Invalid dimension type") }
        val createBackup = json.optBoolean("createBackup", true)
        val serverDir = serverRepository.getServerDirectory(serverId)
        val props = serverRepository.loadServerProperties(serverId)

        if (createBackup) {
            backupRepository.createBackup(serverDir, isWorldOnly = true)
        }
        val success = WorldManager.resetDimension(serverDir, dimType, props.levelName)
        return webApiOk(JSONObject().put("success", success))
    }

    suspend fun handleOptimizeWorld(serverId: String, body: String): WebApiResult {
        serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        if (processManager.isServerRunning(serverId)) {
            return webApiBadRequest("Stop the server before optimizing chunks.")
        }
        val json = parseWebJsonObject(body)
        val createBackup = json.optBoolean("createBackup", true)
        val pruneNether = json.optBoolean("pruneNether", true)
        val pruneEnd = json.optBoolean("pruneEnd", true)
        val thresholdName = json.optString("threshold", "").trim()
        val threshold = InhabitedTimeThreshold.entries.firstOrNull { it.name == thresholdName }
            ?: run {
                val thresholdTicks = json.optLong("thresholdTicks", 0L).coerceAtLeast(0L)
                InhabitedTimeThreshold.entries
                    .minByOrNull { kotlin.math.abs(it.ticks - thresholdTicks) }
                    ?: InhabitedTimeThreshold.UNTOUCHED
            }
        val serverDir = serverRepository.getServerDirectory(serverId)
        val props = serverRepository.loadServerProperties(serverId)

        if (createBackup) {
            backupRepository.createBackup(serverDir, isWorldOnly = true)
        }
        val options = ChunkPruneOptions(
            threshold = threshold,
            pruneNether = pruneNether,
            pruneEnd = pruneEnd,
            createBackup = createBackup
        )
        val result = ChunkOptimizer.optimizeWorld(serverDir, options, props.levelName)
        return webApiOk(
            JSONObject()
                .put("success", true)
                .put("regionsScanned", result.scannedRegions)
                .put("scannedChunks", result.scannedChunks)
                .put("chunksPruned", result.prunedChunks)
                .put("deletedRegions", result.deletedRegions)
                .put("bytesBefore", result.bytesBefore)
                .put("bytesAfter", result.bytesAfter)
                .put("bytesSaved", result.bytesFreed)
                .put("percentFreed", result.percentFreed)
        )
    }

    suspend fun exportWorldToTempZip(serverId: String): Pair<File?, WebApiResult?> {
        val server = serverRepository.getServer(serverId) ?: return null to webApiNotFound("Server not found")
        if (processManager.isServerRunning(serverId)) {
            return null to webApiBadRequest("Stop the server before exporting the world.")
        }
        val serverDir = serverRepository.getServerDirectory(serverId)
        val props = serverRepository.loadServerProperties(serverId)
        val tempFile = File.createTempFile("mineserve_world_${server.id}_", ".zip")
        val success = tempFile.outputStream().use { out ->
            WorldManager.exportWorld(serverDir, out, props.levelName)
        }
        if (!success) {
            tempFile.delete()
            return null to webApiBadRequest("Failed to export world archive.")
        }
        return tempFile to null
    }

    suspend fun handleImportWorld(serverId: String, uploadedZip: File, createBackup: Boolean): WebApiResult {
        serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        if (processManager.isServerRunning(serverId)) {
            return webApiBadRequest("Stop the server before importing a world.")
        }
        val serverDir = serverRepository.getServerDirectory(serverId)
        val props = serverRepository.loadServerProperties(serverId)
        if (createBackup) {
            backupRepository.createBackup(serverDir, isWorldOnly = true)
        }
        val result = WorldManager.importWorldFromZip(serverDir, uploadedZip, props.levelName)
        return result.fold(
            onSuccess = { msg -> webApiOk(JSONObject().put("success", true).put("message", msg)) },
            onFailure = { err -> webApiBadRequest(err.message ?: "Failed to import world archive.") }
        )
    }

    // --- Live Map (Squaremap) ---

    fun handleGetLiveMap(serverId: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val serverDir = serverRepository.getServerDirectory(serverId)
        val installed = WebMapPluginType.detectInstalled(serverDir)
        val port = detectSquaremapPort(serverDir)
        val isRunning = processManager.isServerRunning(serverId)
        val localIp = portForwardManager.getLocalWifiIpAddress() ?: "127.0.0.1"
        val portConflict = port == webAdminPort
        val suggestedPort = if (webAdminPort == WebMapPluginType.SQUAREMAP.defaultPort) {
            WebMapPluginType.SQUAREMAP.defaultPort + 1
        } else {
            WebMapPluginType.SQUAREMAP.defaultPort
        }

        return webApiOk(
            JSONObject()
                .put("installed", installed != null)
                .put("pluginName", installed?.displayName ?: "")
                .put("port", port)
                .put("webAdminPort", webAdminPort)
                .put("portConflict", portConflict)
                .put("suggestedPort", suggestedPort)
                .put("isServerRunning", isRunning)
                .put("supportsPluginsOrMods", server.type.supportsPlugins || server.type.supportsMods)
                .put("localMapUrl", "http://$localIp:$port")
        )
    }

    suspend fun handleInstallLiveMap(serverId: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val isModServer = server.type.supportsMods && !server.type.supportsPlugins
        val loader = loaderForServer(server)
        val resolved = modrinthClient.resolveDownloadUrl(
            projectIdOrSlug = WebMapPluginType.SQUAREMAP.modrinthSlug,
            isMod = isModServer,
            loaderFilter = loader,
            gameVersion = server.version
        ) ?: modrinthClient.resolveDownloadUrl(
            projectIdOrSlug = WebMapPluginType.SQUAREMAP.modrinthSlug,
            isMod = isModServer,
            loaderFilter = null,
            gameVersion = null
        ) ?: return webApiBadRequest("Could not resolve Squaremap download from Modrinth.")

        val serverDir = serverRepository.getServerDirectory(serverId)
        val targetFolder = File(serverDir, if (isModServer) "mods" else "plugins").apply { mkdirs() }
        val destFile = File(targetFolder, resolved.first)
        serverSoftwareManager.downloadFileWithProgress(resolved.second, destFile) { _, _ -> }
        val okDownload = destFile.exists() && destFile.length() > 0L
        if (okDownload) {
            val existingCfg = WebMapPluginType.findSquaremapConfig(serverDir)
            val safePort = if (webAdminPort == WebMapPluginType.SQUAREMAP.defaultPort) {
                WebMapPluginType.SQUAREMAP.defaultPort + 1
            } else {
                WebMapPluginType.SQUAREMAP.defaultPort
            }
            if (existingCfg == null || detectSquaremapPort(serverDir) == webAdminPort) {
                setSquaremapPort(serverDir, server.type, safePort)
            }
        }
        return webApiOk(JSONObject().put("success", okDownload).put("fileName", resolved.first))
    }

    fun handleSetLiveMapPort(serverId: String, body: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val json = parseWebJsonObject(body)
        val newPort = json.optInt("port", -1)
        if (newPort !in 1024..65535) {
            return webApiBadRequest("Port must be between 1024 and 65535.")
        }
        if (newPort == webAdminPort) {
            return webApiBadRequest("Live Map port cannot be the same as Web Admin port ($webAdminPort).")
        }
        val serverDir = serverRepository.getServerDirectory(serverId)
        setSquaremapPort(serverDir, server.type, newPort)
        return webApiOk(JSONObject().put("success", true).put("port", newPort))
    }

    fun handleUninstallLiveMap(serverId: String): WebApiResult {
        serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val serverDir = serverRepository.getServerDirectory(serverId)
        val files = WebMapPluginType.findAllInstalledFiles(serverDir)
        val deleted = files.isNotEmpty() && files.map { it.exists() && it.delete() }.any { it }
        return webApiOk(JSONObject().put("success", deleted))
    }

    // --- Networking (Tunnels & Port Forwarding) ---


    private fun detectSquaremapPort(serverDir: File): Int {
        return WebMapPluginType.detectSquaremapPort(serverDir)
    }

    private fun setSquaremapPort(serverDir: File, serverType: ServerType, port: Int) {
        val isMod = serverType.supportsMods && !serverType.supportsPlugins
        WebMapPluginType.setSquaremapPort(serverDir, isMod, port)
    }

    // --- MineServe Cloud, Safeguards, Diagnostics & Cloud Backups (v1.7.0) ---


    suspend fun handleListRegions(serverId: String): WebApiResult {
        serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val serverDir = serverRepository.getServerDirectory(serverId)
        val regions = WorldManager.inspectRegions(serverDir)
        val arr = JSONArray()
        for (r in regions.take(50)) {
            arr.put(
                JSONObject()
                    .put("dimension", r.dimension.name)
                    .put("dimensionName", r.dimension.displayName)
                    .put("fileName", r.fileName)
                    .put("regionX", r.regionX)
                    .put("regionZ", r.regionZ)
                    .put("sizeBytes", r.sizeBytes)
                    .put("chunkCount", r.chunkCount)
            )
        }
        return webApiOk(JSONObject().put("regions", arr).put("totalCount", regions.size))
    }

    suspend fun handleDeleteRegion(serverId: String, body: String): WebApiResult {
        serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        if (processManager.getServerStatus(serverId).name == "RUNNING") {
            return webApiBadRequest("Stop the server before deleting a region file.")
        }
        val json = parseWebJsonObject(body)
        val dim = runCatching { DimensionType.valueOf(json.optString("dimension", "")) }.getOrNull()
            ?: return webApiBadRequest("Invalid dimension.")
        val fileName = json.optString("fileName", "").trim()
        val serverDir = serverRepository.getServerDirectory(serverId)
        val deleted = WorldManager.deleteRegionFile(serverDir, dim, fileName)
        return if (deleted) webApiOk(JSONObject().put("success", true)) else webApiBadRequest("Failed to delete region file.")
    }

    fun handleGetPregenStatus(serverId: String): WebApiResult {
        serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val st = WorldPregenManager.getState(serverId)
        return webApiOk(
            JSONObject()
                .put("isRunning", st.isRunning)
                .put("dimension", st.dimension.name)
                .put("radiusBlocks", st.radiusBlocks)
                .put("completedBatches", st.completedBatches)
                .put("totalBatches", st.totalBatches)
                .put("percent", st.percent)
                .put("statusMessage", st.statusMessage)
        )
    }

    fun handlePregenAction(serverId: String, body: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        if (server.type.isProxy || server.type.isBedrockNative) {
            return webApiBadRequest("Chunk pre-generation is only supported on Java Edition servers.")
        }
        val json = parseWebJsonObject(body)
        val action = json.optString("action", "start").lowercase()
        if (action == "stop") {
            WorldPregenManager.stopPregen(serverId) { cmd -> processManager.sendCommand(serverId, cmd) }
            return handleGetPregenStatus(serverId)
        }
        if (processManager.getServerStatus(serverId).name != "RUNNING") {
            return webApiBadRequest("Start the server first to pre-generate chunks.")
        }
        val dim = runCatching { DimensionType.valueOf(json.optString("dimension", "OVERWORLD")) }
            .getOrDefault(DimensionType.OVERWORLD)
        val radius = json.optInt("radiusBlocks", 500)
        val serverDir = serverRepository.getServerDirectory(serverId)
        WorldPregenManager.startPregen(
            serverId = serverId,
            serverDir = serverDir,
            dimension = dim,
            centerX = 0,
            centerZ = 0,
            radiusBlocks = radius
        ) { cmd -> processManager.sendCommand(serverId, cmd) }
        return handleGetPregenStatus(serverId)
    }


}
