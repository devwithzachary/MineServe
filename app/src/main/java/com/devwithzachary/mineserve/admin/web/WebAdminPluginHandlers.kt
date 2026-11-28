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


private data class ModpackImportJob(
    val id: String,
    val serverId: String,
    @Volatile var status: String = "INSTALLING",
    @Volatile var message: String = "Starting modpack import...",
    @Volatile var currentFile: String = "",
    @Volatile var progressPercent: Int = 0,
    @Volatile var error: String? = null
)

internal class WebAdminPluginHandlers(
    private val scope: CoroutineScope,
    private val serverRepository: ServerRepository,
    private val processManager: ServerProcessManager,
    private val serverSoftwareManager: ServerSoftwareManager,
    private val pluginRepository: PluginRepository
) {
    private fun loaderForServer(type: ServerType): String = loaderForServerType(type)
    private val modrinthClient = ModrinthApiClient()
    private val modpackJobs = ConcurrentHashMap<String, ModpackImportJob>()

    suspend fun handleListPlugins(serverId: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val serverDir = serverRepository.getServerDirectory(serverId)
        val items = pluginRepository.listPluginsAndMods(serverDir)
        val arr = JSONArray()
        for (p in items) {
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("fileName", p.fileName)
                    .put("name", p.name)
                    .put("enabled", p.enabled)
                    .put("isMod", p.isMod)
                    .put("sizeBytes", p.fileSizeBytes)
            )
        }
        return webApiOk(
            JSONObject()
                .put("supportsPlugins", server.type.supportsPlugins)
                .put("supportsMods", server.type.supportsMods)
                .put("items", arr)
        )
    }

    suspend fun handlePluginAction(serverId: String, action: String, body: String): WebApiResult {
        serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val serverDir = serverRepository.getServerDirectory(serverId)
        val fileName = parseWebJsonObject(body).optString("fileName", "").trim()
        val items = pluginRepository.listPluginsAndMods(serverDir)
        val entry = items.firstOrNull { it.fileName == fileName } ?: return webApiNotFound("Plugin/Mod not found")

        val success = when (action) {
            "toggle" -> pluginRepository.togglePlugin(serverDir, entry)
            "delete" -> pluginRepository.deletePlugin(serverDir, entry)
            else -> return webApiBadRequest("Unknown plugin action: $action")
        }
        return webApiOk(JSONObject().put("success", success))
    }

    suspend fun handleSearchModrinth(serverId: String, query: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val isMod = server.type.supportsMods && !server.type.supportsPlugins
        val loader = loaderForServer(server)
        val results = modrinthClient.search(query, isMod = isMod, loaderFilter = loader, gameVersion = server.version)
        val arr = JSONArray()
        for (r in results) {
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("slug", r.slug)
                    .put("name", r.name)
                    .put("description", r.description)
                    .put("author", r.author)
                    .put("downloads", r.downloads)
                    .put("iconUrl", r.iconUrl ?: "")
            )
        }
        return webApiOk(JSONObject().put("results", arr))
    }

    suspend fun handleInstallModrinth(serverId: String, body: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val json = parseWebJsonObject(body)
        val projectId = json.optString("projectId", "").trim()
        if (projectId.isBlank()) return webApiBadRequest("projectId is required")

        val isMod = server.type.supportsMods && !server.type.supportsPlugins
        val loader = loaderForServer(server)
        val resolved = modrinthClient.resolveDownloadUrl(
            projectIdOrSlug = projectId,
            isMod = isMod,
            loaderFilter = loader,
            gameVersion = server.version
        ) ?: modrinthClient.resolveDownloadUrl(
            projectIdOrSlug = projectId,
            isMod = isMod,
            loaderFilter = null,
            gameVersion = null
        ) ?: return webApiBadRequest("No compatible file found on Modrinth.")

        val serverDir = serverRepository.getServerDirectory(serverId)
        val targetDir = File(serverDir, if (isMod) "mods" else "plugins").apply { mkdirs() }
        val destFile = File(targetDir, resolved.first)
        val okDownload = serverSoftwareManager.downloadFileWithProgress(resolved.second, destFile) { _, _ -> }
        return webApiOk(JSONObject().put("success", okDownload).put("fileName", resolved.first))
    }

    fun handleUploadPluginJar(serverId: String, rawFileName: String, uploadedFile: File): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        if (!server.type.supportsPlugins && !server.type.supportsMods) {
            return webApiBadRequest("This server software does not support plugins or mods.")
        }
        val cleanName = rawFileName.trim().ifBlank { "uploaded_addon.jar" }
        if (!cleanName.endsWith(".jar", ignoreCase = true)) {
            return webApiBadRequest("Only .jar files can be uploaded.")
        }
        val serverDir = serverRepository.getServerDirectory(serverId)
        val isModServer = server.type.supportsMods && !server.type.supportsPlugins
        val targetFolderName = if (isModServer) "mods" else "plugins"
        val targetDir = File(serverDir, targetFolderName).apply { mkdirs() }
        val destFile = resolveSafeWebChild(targetDir, cleanName)
            ?: return webApiBadRequest("Invalid file name.")
        uploadedFile.copyTo(destFile, overwrite = true)
        return webApiOk(
            JSONObject()
                .put("success", true)
                .put("fileName", destFile.name)
                .put("folder", targetFolderName)
        )
    }

    fun handleStartModpackImport(serverId: String, mrpackFile: File): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: run {
            mrpackFile.delete()
            return webApiNotFound("Server not found")
        }
        if (processManager.isServerRunning(serverId)) {
            mrpackFile.delete()
            return webApiBadRequest("Stop the server before importing a modpack.")
        }
        if (!server.type.supportsMods && !server.type.supportsPlugins) {
            mrpackFile.delete()
            return webApiBadRequest("This server software does not support modpacks.")
        }
        val jobId = UUID.randomUUID().toString()
        val job = ModpackImportJob(id = jobId, serverId = serverId)
        modpackJobs[jobId] = job
        val serverDir = serverRepository.getServerDirectory(serverId)

        scope.launch {
            try {
                val res = ModpackInstaller().installModpackFromFile(mrpackFile, serverDir) { progress ->
                    job.message = progress.stage
                    job.currentFile = progress.currentItem
                    job.progressPercent = (progress.progress * 100f).toInt().coerceIn(0, 100)
                }
                res.fold(
                    onSuccess = { index ->
                        job.status = "DONE"
                        job.progressPercent = 100
                        job.message = "Imported ${index.name} (${index.versionId})"
                    },
                    onFailure = { err ->
                        job.status = "ERROR"
                        job.error = err.message ?: "Modpack import failed."
                    }
                )
            } catch (e: Exception) {
                job.status = "ERROR"
                job.error = e.message ?: "Modpack import failed."
            } finally {
                mrpackFile.delete()
            }
        }
        return webApiOk(JSONObject().put("success", true).put("jobId", jobId))
    }

    fun handleGetModpackJobStatus(serverId: String, jobId: String): WebApiResult {
        val job = modpackJobs[jobId]?.takeIf { it.serverId == serverId } ?: return webApiNotFound("Modpack import job not found")
        val obj = JSONObject()
            .put("jobId", job.id)
            .put("status", job.status)
            .put("message", job.message)
            .put("currentFile", job.currentFile)
            .put("progressPercent", job.progressPercent)
        if (job.error != null) obj.put("error", job.error)
        return webApiOk(obj)
    }

    // --- Helpers ---

    private fun loaderForServer(server: MinecraftServer): String = when (server.type) {
        ServerType.FABRIC -> "fabric"
        ServerType.FORGE -> "forge"
        ServerType.NEOFORGE -> "neoforge"
        ServerType.VELOCITY -> "velocity"
        ServerType.BUNGEECORD -> "bungeecord"
        else -> "paper"
    }


}
