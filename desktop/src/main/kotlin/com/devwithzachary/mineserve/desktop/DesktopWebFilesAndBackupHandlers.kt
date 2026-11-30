package com.devwithzachary.mineserve.desktop

import com.devwithzachary.mineserve.auth.PanelUser
import com.devwithzachary.mineserve.auth.Permission
import com.devwithzachary.mineserve.auth.UserRepository
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.net.http.WebHttpUtils
import com.devwithzachary.mineserve.repository.PlayerListStore
import com.devwithzachary.mineserve.util.FileStorageUtils
import java.io.File
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject


internal class DesktopWebFilesAndBackupHandlers(
    private val paths: DesktopDataPaths,
    private val serverRepository: DesktopServerRepository,
    private val processManager: DesktopProcessManager,
    private val cloudManager: DesktopCloudManager,
    private val userRepository: UserRepository,
    private val scopeProvider: () -> CoroutineScope?
) {
    fun handlePlayers(out: OutputStream, method: String, server: MinecraftServer, sub: String?, body: String, currentUser: PanelUser, effectiveIp: String) {
        val dir = serverRepository.getServerDirectory(server.id)
        if (sub == null && method == "GET") {
            val online = processManager.serverMetrics.value[server.id]?.onlinePlayers ?: emptyList()
            val lists = PlayerListStore.loadPlayerLists(dir)
            val whitelistArr = JSONArray().apply {
                lists.whitelist.forEach { put(JSONObject().put("name", it.name).put("uuid", it.uuid)) }
            }
            val opsArr = JSONArray().apply {
                lists.ops.forEach { put(JSONObject().put("name", it.name).put("level", it.level).put("uuid", it.uuid)) }
            }
            val bannedArr = JSONArray().apply {
                lists.bannedPlayers.forEach {
                    put(JSONObject().put("name", it.name).put("reason", it.reason).put("created", it.created))
                }
            }
            val bannedIpArr = JSONArray().apply {
                lists.bannedIps.forEach {
                    put(JSONObject().put("ip", it.ip).put("reason", it.reason).put("created", it.created))
                }
            }
            DesktopWebJsonUtils.sendJson(
                out, 200, "OK",
                JSONObject()
                    .put("onlinePlayers", JSONArray(online))
                    .put("whitelist", whitelistArr)
                    .put("ops", opsArr)
                    .put("bannedPlayers", bannedArr)
                    .put("bannedIps", bannedIpArr)
            )
        } else if (sub != null && method == "POST") {
            val j = DesktopWebJsonUtils.parseJson(body)
            val act = j.optString("action", "add").lowercase()
            val name = j.optString("name", "").trim()
            val ip = j.optString("ip", "").trim()
            val reason = j.optString("reason", "").ifBlank { "Banned by an operator." }
            val running = processManager.isServerRunning(server.id)

            val success = when (sub) {
                "whitelist" -> {
                    if (name.isBlank()) {
                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Player name is required"))
                        return
                    }
                    if (act == "remove") {
                        if (running) {
                            processManager.sendCommand(server.id, "whitelist remove $name")
                            processManager.sendCommand(server.id, "whitelist reload")
                        }
                        PlayerListStore.removeWhitelistPlayer(dir, name)
                    } else {
                        if (running) {
                            processManager.sendCommand(server.id, "whitelist add $name")
                            processManager.sendCommand(server.id, "whitelist reload")
                        }
                        PlayerListStore.addWhitelistPlayer(dir, name)
                    }
                }
                "ops" -> {
                    if (name.isBlank()) {
                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Player name is required"))
                        return
                    }
                    val level = j.optInt("level", 4).coerceIn(1, 4)
                    if (act == "remove") {
                        if (running) processManager.sendCommand(server.id, "deop $name")
                        PlayerListStore.removeOp(dir, name)
                    } else {
                        if (running) processManager.sendCommand(server.id, "op $name")
                        PlayerListStore.addOp(dir, name, level)
                    }
                }
                "ban" -> {
                    if (name.isBlank()) {
                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Player name is required"))
                        return
                    }
                    if (act == "remove") {
                        if (running) processManager.sendCommand(server.id, "pardon $name")
                        PlayerListStore.removeBannedPlayer(dir, name)
                    } else {
                        if (running) processManager.sendCommand(server.id, "ban $name $reason")
                        PlayerListStore.addBannedPlayer(dir, name, reason)
                    }
                }
                "ban-ip" -> {
                    if (ip.isBlank()) {
                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "IP address is required"))
                        return
                    }
                    if (act == "remove") {
                        if (running) processManager.sendCommand(server.id, "pardon-ip $ip")
                        PlayerListStore.removeBannedIp(dir, ip)
                    } else {
                        if (running) processManager.sendCommand(server.id, "ban-ip $ip $reason")
                        PlayerListStore.addBannedIp(dir, ip, reason)
                    }
                }
                "kick" -> {
                    if (name.isBlank()) {
                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Player name is required"))
                        return
                    }
                    if (!running) {
                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Server is not running"))
                        return
                    }
                    val kickReason = j.optString("reason", "Kicked via Web Admin").ifBlank { "Kicked via Web Admin" }
                    processManager.sendCommand(server.id, "kick $name $kickReason")
                    true
                }
                "gamemode" -> {
                    val mode = j.optString("mode", "").trim().lowercase()
                    if (name.isBlank() || mode !in setOf("survival", "creative", "adventure", "spectator")) {
                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Valid player name and gamemode are required"))
                        return
                    }
                    if (!running) {
                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Server is not running"))
                        return
                    }
                    processManager.sendCommand(server.id, "gamemode $mode $name")
                    true
                }
                "teleport" -> {
                    val target = j.optString("target", "").trim()
                    val x = j.optString("x", "").trim()
                    val y = j.optString("y", "").trim()
                    val z = j.optString("z", "").trim()
                    if (name.isBlank() || !running) {
                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", if (name.isBlank()) "Player name is required" else "Server is not running"))
                        return
                    }
                    val coordRegex = Regex("""^~?-?\d+(?:\.\d+)?$|^~$""")
                    val destination = when {
                        target.isNotBlank() && !target.contains('\n') && !target.contains('\r') && !target.contains(' ') -> target
                        coordRegex.matches(x) && coordRegex.matches(y) && coordRegex.matches(z) -> "$x $y $z"
                        else -> {
                            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Valid teleport target or coordinates required"))
                            return
                        }
                    }
                    processManager.sendCommand(server.id, "tp $name $destination")
                    true
                }
                "give" -> {
                    val item = j.optString("item", "").trim()
                    val amount = j.optInt("amount", 1).coerceIn(1, 640)
                    if (name.isBlank() || !Regex("""^[a-zA-Z0-9_:-]{1,64}$""").matches(item)) {
                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Valid player name and item ID are required"))
                        return
                    }
                    if (!running) {
                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Server is not running"))
                        return
                    }
                    processManager.sendCommand(server.id, "give $name $item $amount")
                    true
                }
                else -> {
                    DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "Unknown player action: $sub"))
                    return
                }
            }
            userRepository.recordAudit(currentUser, "PLAYER_ACTION", server.name, "$sub:$act ${name.ifBlank { ip }}", effectiveIp)
            DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", success))
        } else {
            DesktopWebJsonUtils.sendJson(out, 405, "Method Not Allowed", JSONObject().put("error", "Method not allowed"))
        }
    }

    fun handleFilesRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        fileAction: String?,
        queryParams: Map<String, String>,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String
    ) {
        when {
            fileAction == null && method == "GET" -> {
                val targetPath = queryParams["path"] ?: ""
                val arr = JSONArray()
                serverRepository.listDirectory(server.id, targetPath).forEach { f ->
                    arr.put(
                        JSONObject()
                            .put("name", f.name)
                            .put("relativePath", f.relativePath)
                            .put("isDirectory", f.isDirectory)
                            .put("sizeBytes", f.sizeBytes)
                            .put("isEditable", f.isEditable)
                            .put("lastModified", f.lastModified)
                    )
                }
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("path", targetPath).put("files", arr))
            }
            fileAction == "read" && method == "GET" -> {
                val targetPath = queryParams["path"] ?: ""
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("path", targetPath).put("content", serverRepository.readFile(server.id, targetPath)))
            }
            fileAction == "write" && method == "POST" -> {
                val j = DesktopWebJsonUtils.parseJson(body)
                val target = j.optString("path", "")
                val ok = serverRepository.writeFile(server.id, target, j.optString("content", ""))
                if (ok) userRepository.recordAudit(currentUser, "FILE_EDIT", server.name, target, effectiveIp)
                DesktopWebJsonUtils.sendJson(out, if (ok) 200 else 400, if (ok) "OK" else "Bad Request", JSONObject().put("success", ok))
            }
            fileAction == "create" && method == "POST" -> {
                val j = DesktopWebJsonUtils.parseJson(body)
                val ok = serverRepository.createFile(server.id, j.optString("path", ""), j.optString("name", ""), j.optString("content", ""))
                if (ok) userRepository.recordAudit(currentUser, "FILE_CREATE", server.name, j.optString("name", ""), effectiveIp)
                DesktopWebJsonUtils.sendJson(out, if (ok) 200 else 400, if (ok) "OK" else "Bad Request", JSONObject().put("success", ok))
            }
            fileAction == "mkdir" && method == "POST" -> {
                val j = DesktopWebJsonUtils.parseJson(body)
                val ok = serverRepository.createDirectory(server.id, j.optString("path", ""), j.optString("name", ""))
                if (ok) userRepository.recordAudit(currentUser, "DIR_CREATE", server.name, j.optString("name", ""), effectiveIp)
                DesktopWebJsonUtils.sendJson(out, if (ok) 200 else 400, if (ok) "OK" else "Bad Request", JSONObject().put("success", ok))
            }
            fileAction == "rename" && method == "POST" -> {
                val j = DesktopWebJsonUtils.parseJson(body)
                val ok = serverRepository.renameFileOrDirectory(server.id, j.optString("path", ""), j.optString("newName", ""))
                if (ok) userRepository.recordAudit(currentUser, "FILE_RENAME", server.name, j.optString("path", ""), effectiveIp)
                DesktopWebJsonUtils.sendJson(out, if (ok) 200 else 400, if (ok) "OK" else "Bad Request", JSONObject().put("success", ok))
            }
            fileAction == "duplicate" && method == "POST" -> {
                val targetPath = DesktopWebJsonUtils.parseJson(body).optString("path", "").trim()
                val created = if (targetPath.isNotBlank()) serverRepository.duplicateFile(server.id, targetPath) else null
                if (created != null) {
                    userRepository.recordAudit(currentUser, "FILE_DUPLICATE", server.name, "$targetPath -> ${created.name}", effectiveIp)
                    DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true).put("fileName", created.name))
                } else {
                    DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("success", false).put("error", "Failed to duplicate file."))
                }
            }
            fileAction == "delete" && method == "POST" -> {
                val j = DesktopWebJsonUtils.parseJson(body)
                val ok = serverRepository.deleteFileOrDirectory(server.id, j.optString("path", ""))
                if (ok) userRepository.recordAudit(currentUser, "FILE_DELETE", server.name, j.optString("path", ""), effectiveIp)
                DesktopWebJsonUtils.sendJson(out, if (ok) 200 else 400, if (ok) "OK" else "Bad Request", JSONObject().put("success", ok))
            }
            fileAction == "unzip" && method == "POST" -> {
                val j = DesktopWebJsonUtils.parseJson(body)
                val res = serverRepository.unzipFile(server.id, j.optString("path", ""), j.optBoolean("deleteZipAfter", false))
                res.fold(
                    onSuccess = { count ->
                        userRepository.recordAudit(currentUser, "FILE_UNZIP", server.name, "${j.optString("path", "")} ($count files)", effectiveIp)
                        DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true).put("extractedCount", count))
                    },
                    onFailure = { err ->
                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", err.message ?: "Unzip failed"))
                    }
                )
            }
            fileAction == "download" && method == "GET" -> {
                val targetPath = queryParams["path"] ?: ""
                val root = serverRepository.getServerDirectory(server.id)
                val file = File(root, targetPath)
                if (!file.exists() || !file.isFile || !FileStorageUtils.isPathInside(file, root)) {
                    DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "File not found"))
                } else {
                    WebHttpUtils.sendFileStreamResponse(out, "application/octet-stream", file, mapOf("Content-Disposition" to "attachment; filename=\"${file.name.replace("\"", "_")}\""))
                }
            }
            else -> DesktopWebJsonUtils.sendJson(out, 405, "Method Not Allowed", JSONObject().put("error", "Method not allowed"))
        }
    }

    fun handleFileUpload(
        out: OutputStream,
        serverId: String,
        queryParams: Map<String, String>,
        tmpFile: File,
        user: PanelUser,
        effectiveIp: String
    ) {
        if (serverRepository.getServer(serverId) == null) {
            DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "Server not found"))
            return
        }
        val dirPath = queryParams["path"] ?: ""
        val safeName = File(queryParams["name"] ?: "").name.trim()
        if (safeName.isBlank() || safeName == "." || safeName == "..") {
            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Invalid file name."))
            return
        }
        val root = serverRepository.getServerDirectory(serverId)
        val destDir = if (dirPath.isBlank()) root else File(root, dirPath)
        val destFile = File(destDir, safeName)
        if (!FileStorageUtils.isPathInside(destFile, root)) {
            DesktopWebJsonUtils.sendJson(out, 403, "Forbidden", JSONObject().put("error", "Path outside server directory."))
            return
        }
        destFile.parentFile?.mkdirs()
        tmpFile.copyTo(destFile, overwrite = true)
        val rel = if (dirPath.isBlank()) safeName else "$dirPath/$safeName"
        userRepository.recordAudit(user, "FILE_UPLOAD", serverId, rel, effectiveIp)
        DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true).put("path", rel))
    }

    suspend fun handleBackupsRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        subAction: String?,
        queryParams: Map<String, String>,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String,
        requirePerm: (Permission) -> Boolean
    ) {
        val perm = when {
            sub == "cloud" -> Permission.SERVER_BACKUPS_MANAGE
            method == "GET" || sub == "create" -> Permission.SERVER_BACKUPS_CREATE
            else -> Permission.SERVER_BACKUPS_MANAGE
        }
        if (!requirePerm(perm)) return

        when {
            sub == null && method == "GET" -> {
                val arr = JSONArray()
                serverRepository.listBackups(server.id).forEach { b ->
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
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("backups", arr))
            }
            sub == "create" && method == "POST" -> {
                val j = DesktopWebJsonUtils.parseJson(body)
                val worldOnly = j.optBoolean("isWorldOnly", j.optBoolean("worldOnly", true))
                serverRepository.createBackup(server.id, worldOnly).fold(
                    onSuccess = { b ->
                        userRepository.recordAudit(currentUser, "BACKUP_CREATE", server.name, b.fileName, effectiveIp)
                        com.devwithzachary.mineserve.net.discord.DiscordWebhookClient.notifyBackupCompleted(
                            server,
                            if (worldOnly) "World Backup" else "Full Server Backup",
                            b.fileName
                        )
                        val cfg = server.cloudBackupConfig
                        if (cfg.enabled) {
                            val backupFile = File(serverRepository.getBackupsDirectory(server.id), b.fileName)
                            if (backupFile.exists()) {
                                scopeProvider()?.launch {
                                    when (cfg.provider) {
                                        com.devwithzachary.mineserve.backup.cloud.CloudProviderType.WEBDAV -> {
                                            if (cfg.webDavUrl.isNotBlank()) {
                                                com.devwithzachary.mineserve.backup.cloud.WebDavClient().uploadBackup(backupFile, cfg)
                                            }
                                        }
                                        com.devwithzachary.mineserve.backup.cloud.CloudProviderType.MINESERVE_CLOUD -> {
                                            if (cloudManager.isLinked) {
                                                cloudManager.uploadBackupToCloud(server.id, backupFile)
                                            }
                                        }
                                        com.devwithzachary.mineserve.backup.cloud.CloudProviderType.SAF_FOLDER -> Unit
                                    }
                                }
                            }
                        }
                        DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true).put("fileName", b.fileName))
                    },
                    onFailure = { err ->
                        DesktopWebJsonUtils.sendJson(out, 500, "Internal Server Error", JSONObject().put("error", err.message ?: "Backup failed"))
                    }
                )
            }
            sub == "download" && method == "GET" -> {
                val rawName = queryParams["file"] ?: queryParams["fileName"] ?: ""
                val name = File(rawName).name
                val f = File(serverRepository.getBackupsDirectory(server.id), name)
                if (name.isBlank() || !f.exists() || !f.isFile) {
                    DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "Backup not found"))
                } else {
                    WebHttpUtils.sendFileStreamResponse(out, "application/zip", f, mapOf("Content-Disposition" to "attachment; filename=\"$name\""))
                }
            }
            sub == "restore" && method == "POST" -> {
                if (processManager.isServerRunning(server.id)) {
                    DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Stop the server before restoring a backup."))
                    return
                }
                val name = DesktopWebJsonUtils.parseJson(body).optString("fileName", "")
                serverRepository.restoreBackup(server.id, name).fold(
                    onSuccess = {
                        userRepository.recordAudit(currentUser, "BACKUP_RESTORE", server.name, name, effectiveIp)
                        DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true))
                    },
                    onFailure = { err ->
                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", err.message ?: "Restore failed"))
                    }
                )
            }
            sub == "delete" && method == "POST" -> {
                val name = DesktopWebJsonUtils.parseJson(body).optString("fileName", "")
                val ok = serverRepository.deleteBackup(server.id, name)
                if (ok) userRepository.recordAudit(currentUser, "BACKUP_DELETE", server.name, name, effectiveIp)
                DesktopWebJsonUtils.sendJson(out, if (ok) 200 else 404, if (ok) "OK" else "Not Found", JSONObject().put("success", ok))
            }
            sub == "cloud" -> {
                when {
                    subAction == null && method == "GET" -> {
                        cloudManager.listCloudBackups(server.id).fold(
                            onSuccess = { arr -> DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("backups", arr)) },
                            onFailure = { err -> DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", err.message ?: "Failed listing cloud backups")) }
                        )
                    }
                    subAction == "upload" && method == "POST" -> {
                        val fileName = File(DesktopWebJsonUtils.parseJson(body).optString("fileName", "")).name
                        val f = File(serverRepository.getBackupsDirectory(server.id), fileName)
                        if (fileName.isBlank() || !f.exists()) {
                            DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "Local backup file not found."))
                            return
                        }
                        cloudManager.uploadBackupToCloud(server.id, f).fold(
                            onSuccess = { msg ->
                                userRepository.recordAudit(currentUser, "CLOUD_BACKUP_UPLOAD", server.name, fileName, effectiveIp)
                                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true).put("message", msg))
                            },
                            onFailure = { err -> DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", err.message ?: "Cloud upload failed")) }
                        )
                    }
                    subAction == "restore" && method == "POST" -> {
                        if (processManager.isServerRunning(server.id)) {
                            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Stop the server before restoring a cloud snapshot."))
                            return
                        }
                        val j = DesktopWebJsonUtils.parseJson(body)
                        val backupId = j.optString("backupId", "").trim()
                        val safeName = File(j.optString("fileName", "cloud_backup.zip")).name.ifBlank { "cloud_backup.zip" }
                        val tmp = File(paths.tmpDir, "cloud_restore_${UUID.randomUUID()}_$safeName")
                        try {
                            cloudManager.downloadCloudBackup(backupId, tmp).fold(
                                onSuccess = { downloaded ->
                                    val destBackup = File(serverRepository.getBackupsDirectory(server.id), safeName)
                                    downloaded.copyTo(destBackup, overwrite = true)
                                    val res = serverRepository.restoreBackup(server.id, safeName)
                                    if (res.isSuccess) {
                                        userRepository.recordAudit(currentUser, "CLOUD_BACKUP_RESTORE", server.name, safeName, effectiveIp)
                                        DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true).put("message", "Cloud snapshot restored."))
                                    } else {
                                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Failed extracting cloud snapshot."))
                                    }
                                },
                                onFailure = { err -> DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", err.message ?: "Failed downloading cloud snapshot.")) }
                            )
                        } finally {
                            tmp.delete()
                        }
                    }
                    subAction == "delete" && method == "POST" -> {
                        val backupId = DesktopWebJsonUtils.parseJson(body).optString("backupId", "").trim()
                        cloudManager.deleteCloudBackup(backupId).fold(
                            onSuccess = {
                                userRepository.recordAudit(currentUser, "CLOUD_BACKUP_DELETE", server.name, backupId, effectiveIp)
                                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true))
                            },
                            onFailure = { err -> DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", err.message ?: "Failed deleting cloud snapshot.")) }
                        )
                    }
                }
            }
            else -> DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("backups", JSONArray()))
        }
    }


}
