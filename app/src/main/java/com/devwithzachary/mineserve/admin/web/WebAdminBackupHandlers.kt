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


internal class WebAdminBackupHandlers(
    private val context: Context,
    private val serverRepository: ServerRepository,
    private val processManager: ServerProcessManager,
    private val backupRepository: BackupRepository
) {
    private val cloudManager by lazy { MineServeCloudManager.getInstance(context) }

    suspend fun handleListBackups(serverId: String): WebApiResult {
        serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val serverDir = serverRepository.getServerDirectory(serverId)
        val list = backupRepository.listBackups(serverDir)
        val arr = JSONArray()
        for (b in list) {
            arr.put(
                JSONObject()
                    .put("id", b.id)
                    .put("name", b.name)
                    .put("fileName", b.fileName)
                    .put("sizeBytes", b.sizeBytes)
                    .put("timestamp", b.timestamp)
                    .put("isWorldOnly", b.isWorldOnly)
            )
        }
        return webApiOk(JSONObject().put("backups", arr))
    }

    suspend fun handleCreateBackup(serverId: String, body: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val json = parseWebJsonObject(body)
        val isWorldOnly = json.optBoolean("isWorldOnly", true)
        val serverDir = serverRepository.getServerDirectory(serverId)
        val entry = backupRepository.createBackup(serverDir, isWorldOnly = isWorldOnly)
            ?: return webApiBadRequest("Failed to create backup (ensure world directory exists).")
        DiscordWebhookClient.notifyBackupCompleted(
            server,
            if (isWorldOnly) "World Backup" else "Full Server Backup",
            entry.fileName
        )
        return webApiOk(JSONObject().put("success", true).put("fileName", entry.fileName))
    }

    // --- Discord Webhook Bridge ---


    suspend fun handleRestoreBackup(serverId: String, body: String): WebApiResult {
        serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        if (processManager.isServerRunning(serverId)) {
            return webApiBadRequest("Stop the server before restoring a backup.")
        }
        val fileName = parseWebJsonObject(body).optString("fileName", "").trim()
        val backupFile = resolveSafeWebChild(File(serverRepository.getServerDirectory(serverId), "backups"), fileName)
            ?: return webApiBadRequest("Invalid backup file name.")
        val success = backupRepository.restoreBackup(serverRepository.getServerDirectory(serverId), backupFile)
        return webApiOk(JSONObject().put("success", success))
    }

    suspend fun handleDeleteBackup(serverId: String, body: String): WebApiResult {
        serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val fileName = parseWebJsonObject(body).optString("fileName", "").trim()
        val backupFile = resolveSafeWebChild(File(serverRepository.getServerDirectory(serverId), "backups"), fileName)
            ?: return webApiBadRequest("Invalid backup file name.")
        val success = backupRepository.deleteBackup(backupFile)
        return webApiOk(JSONObject().put("success", success))
    }

    fun getBackupFile(serverId: String, fileName: String): File? {
        serverRepository.getServer(serverId) ?: return null
        val backupsDir = File(serverRepository.getServerDirectory(serverId), "backups")
        return resolveSafeWebChild(backupsDir, fileName)?.takeIf { it.exists() && it.isFile }
    }

    // --- Plugins / Mods ---


    suspend fun handleListCloudBackups(serverId: String): WebApiResult {
        serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val res = cloudManager.listCloudBackups(serverId)
        return res.fold(
            onSuccess = { items ->
                val arr = JSONArray()
                for (item in items) {
                    arr.put(
                        JSONObject()
                            .put("backupId", item.backupId)
                            .put("serverId", item.serverId)
                            .put("fileName", item.fileName)
                            .put("sizeBytes", item.sizeBytes)
                            .put("status", item.status)
                            .put("createdAtEpochMs", item.createdAtEpochMs)
                    )
                }
                webApiOk(JSONObject().put("backups", arr))
            },
            onFailure = { err ->
                WebApiResult(400, "Bad Request", JSONObject().put("error", err.message ?: "Failed to list cloud backups"))
            }
        )
    }

    suspend fun handleUploadCloudBackup(serverId: String, body: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val serverDir = serverRepository.getServerDirectory(server.id)
        val json = parseWebJsonObject(body)
        val fileName = json.optString("fileName", "").trim()
        val backupsDir = File(serverDir, "backups")
        val file = resolveSafeWebChild(backupsDir, fileName)
            ?: return webApiBadRequest("Invalid backup file name.")
        if (!file.exists()) return webApiNotFound("Local backup file not found.")

        val res = cloudManager.uploadBackupToCloud(server.id, file)
        return res.fold(
            onSuccess = { msg -> webApiOk(JSONObject().put("success", true).put("message", msg)) },
            onFailure = { err -> webApiBadRequest(err.message ?: "Cloud upload failed.") }
        )
    }

    suspend fun handleRestoreCloudBackup(serverId: String, body: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val serverDir = serverRepository.getServerDirectory(server.id)
        val json = parseWebJsonObject(body)
        val backupId = json.optString("backupId", "").trim()
        val rawName = json.optString("fileName", "cloud_backup.zip").trim()
        val safeName = File(rawName).name.ifBlank { "cloud_backup.zip" }
        if (backupId.isBlank()) return webApiBadRequest("backupId is required.")

        val tempDir = File(context.cacheDir, "cloud_restore_tmp").apply { mkdirs() }
        val tempFile = File(tempDir, safeName)
        return try {
            val dlRes = cloudManager.downloadCloudBackup(backupId, tempFile)
            dlRes.fold(
                onSuccess = { downloaded ->
                    val okRestore = backupRepository.restoreBackup(serverDir, downloaded)
                    if (okRestore) {
                        webApiOk(JSONObject().put("success", true).put("message", "Cloud snapshot restored."))
                    } else {
                        webApiBadRequest("Failed to extract cloud snapshot.")
                    }
                },
                onFailure = { err ->
                    webApiBadRequest(err.message ?: "Failed to download cloud snapshot.")
                }
            )
        } finally {
            tempFile.delete()
        }
    }

    suspend fun handleDeleteCloudBackup(serverId: String, body: String): WebApiResult {
        serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val json = parseWebJsonObject(body)
        val backupId = json.optString("backupId", "").trim()
        if (backupId.isBlank()) return webApiBadRequest("backupId is required.")
        val res = cloudManager.deleteCloudBackup(backupId)
        return res.fold(
            onSuccess = { webApiOk(JSONObject().put("success", true)) },
            onFailure = { err -> webApiBadRequest(err.message ?: "Failed to delete cloud snapshot.") }
        )
    }

    // --- World Pre-Generation & Region Inspector ---


}
