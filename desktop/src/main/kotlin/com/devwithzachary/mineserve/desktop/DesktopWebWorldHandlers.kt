package com.devwithzachary.mineserve.desktop

import com.devwithzachary.mineserve.api.ModrinthApiClient
import com.devwithzachary.mineserve.auth.PanelUser
import com.devwithzachary.mineserve.auth.Permission
import com.devwithzachary.mineserve.auth.UserRepository
import com.devwithzachary.mineserve.engine.ChunkOptimizer
import com.devwithzachary.mineserve.model.ChunkPruneOptions
import com.devwithzachary.mineserve.model.DimensionType
import com.devwithzachary.mineserve.model.InhabitedTimeThreshold
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.WebMapPluginType
import com.devwithzachary.mineserve.net.http.WebHttpUtils
import com.devwithzachary.mineserve.util.FileStorageUtils
import com.devwithzachary.mineserve.util.WorldArchiveImporter
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.zip.ZipOutputStream
import org.json.JSONArray
import org.json.JSONObject


internal class DesktopWebWorldHandlers(
    private val paths: DesktopDataPaths,
    private val serverRepository: DesktopServerRepository,
    private val processManager: DesktopProcessManager,
    private val softwareManager: DesktopServerSoftwareManager,
    private val userRepository: UserRepository,
    private val actualWebPortProvider: () -> Int
) {
    private val modrinthApi = ModrinthApiClient()

    suspend fun handleWorldRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        subAction: String?,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String
    ) {
        val serverDir = serverRepository.getServerDirectory(server.id)
        val levelName = serverRepository.loadServerProperties(server.id).levelName.ifBlank { "world" }

        fun resolveRegionDir(dim: DimensionType): File {
            val dDir = dim.getDimensionDir(serverDir, levelName)
            return when (dim) {
                DimensionType.OVERWORLD -> File(dDir, "region")
                DimensionType.NETHER -> File(dDir, "DIM-1/region").takeIf { it.exists() } ?: File(dDir, "region")
                DimensionType.THE_END -> File(dDir, "DIM1/region").takeIf { it.exists() } ?: File(dDir, "region")
            }
        }

        when {
            sub == null && method == "GET" -> {
                val dimsArr = JSONArray()
                var totalBytes = 0L
                var totalChunks = 0
                for (dim in DimensionType.entries) {
                    val dDir = dim.getDimensionDir(serverDir, levelName)
                    val rDir = resolveRegionDir(dim)
                    val exists = dDir.exists() && dDir.isDirectory
                    val size = if (exists) FileStorageUtils.calculateDirectorySize(dDir) else 0L
                    val mcaFiles = if (rDir.exists()) (rDir.listFiles()?.filter { it.name.endsWith(".mca") } ?: emptyList()) else emptyList()
                    val estChunks = mcaFiles.sumOf { ((it.length() / 4096L).toInt()).coerceIn(0, 1024) }
                    totalBytes += size
                    totalChunks += estChunks
                    dimsArr.put(
                        JSONObject()
                            .put("type", dim.name)
                            .put("displayName", dim.displayName)
                            .put("exists", exists)
                            .put("sizeBytes", size)
                            .put("regionFileCount", mcaFiles.size)
                            .put("estimatedChunks", estChunks)
                    )
                }
                DesktopWebJsonUtils.sendJson(
                    out, 200, "OK",
                    JSONObject()
                        .put("levelName", levelName)
                        .put("totalSizeBytes", totalBytes)
                        .put("totalEstimatedChunks", totalChunks)
                        .put("dimensions", dimsArr)
                )
            }
            sub == "reset" && method == "POST" -> {
                if (processManager.isServerRunning(server.id)) {
                    DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Stop the server before resetting a dimension."))
                    return
                }
                val j = DesktopWebJsonUtils.parseJson(body)
                val dim = runCatching { DimensionType.valueOf(j.optString("dimension", "")) }.getOrNull()
                if (dim == null) {
                    DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Invalid dimension"))
                    return
                }
                if (j.optBoolean("createBackup", true)) {
                    serverRepository.createBackup(server.id, worldOnly = true)
                }
                val dir = dim.getDimensionDir(serverDir, levelName)
                val ok = if (dir.exists()) dir.deleteRecursively() else true
                userRepository.recordAudit(currentUser, "WORLD_RESET", server.name, dim.displayName, effectiveIp)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", ok))
            }
            sub == "optimize" && method == "POST" -> {
                if (processManager.isServerRunning(server.id)) {
                    DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Stop the server before pruning chunks."))
                    return
                }
                val j = DesktopWebJsonUtils.parseJson(body)
                val createBackup = j.optBoolean("createBackup", true)
                if (createBackup) serverRepository.createBackup(server.id, worldOnly = true)
                val thresholdName = j.optString("threshold", "UNTOUCHED")
                val threshold = InhabitedTimeThreshold.entries.firstOrNull { it.name == thresholdName } ?: InhabitedTimeThreshold.UNTOUCHED
                val opts = ChunkPruneOptions(
                    threshold = threshold,
                    pruneNether = j.optBoolean("pruneNether", true),
                    pruneEnd = j.optBoolean("pruneEnd", true),
                    createBackup = createBackup
                )
                val res = ChunkOptimizer.optimizeWorld(serverDir, opts, levelName)
                userRepository.recordAudit(currentUser, "WORLD_OPTIMIZE", server.name, "Pruned ${res.prunedChunks} chunks", effectiveIp)
                DesktopWebJsonUtils.sendJson(
                    out, 200, "OK",
                    JSONObject()
                        .put("success", true)
                        .put("regionsScanned", res.scannedRegions)
                        .put("scannedChunks", res.scannedChunks)
                        .put("chunksPruned", res.prunedChunks)
                        .put("deletedRegions", res.deletedRegions)
                        .put("bytesBefore", res.bytesBefore)
                        .put("bytesAfter", res.bytesAfter)
                        .put("bytesSaved", res.bytesFreed)
                        .put("percentFreed", res.percentFreed)
                )
            }
            sub == "export" && method == "GET" -> {
                if (processManager.isServerRunning(server.id)) {
                    DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Stop the server before exporting the world."))
                    return
                }
                val worldDir = File(serverDir, levelName)
                if (!worldDir.exists()) {
                    DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "World directory not found."))
                    return
                }
                val tmpZip = File(paths.tmpDir, "world_export_${server.id}_${System.currentTimeMillis()}.zip")
                try {
                    ZipOutputStream(BufferedOutputStream(FileOutputStream(tmpZip))).use { zos ->
                        FileStorageUtils.zipDirectoryToStream(worldDir, zos)
                    }
                    WebHttpUtils.sendFileStreamResponse(out, "application/zip", tmpZip, mapOf("Content-Disposition" to "attachment; filename=\"${server.name.replace(" ", "_")}_world.zip\""))
                } finally {
                    tmpZip.delete()
                }
            }
            sub == "regions" -> {
                if (subAction == "delete" && method == "POST") {
                    if (processManager.isServerRunning(server.id)) {
                        DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Stop the server before deleting a region file."))
                        return
                    }
                    val j = DesktopWebJsonUtils.parseJson(body)
                    val dim = runCatching { DimensionType.valueOf(j.optString("dimension", "OVERWORLD")) }.getOrDefault(DimensionType.OVERWORLD)
                    val fname = File(j.optString("fileName", "")).name
                    val f = File(resolveRegionDir(dim), fname)
                    val ok = f.exists() && f.name.endsWith(".mca") && f.delete()
                    DesktopWebJsonUtils.sendJson(out, if (ok) 200 else 400, if (ok) "OK" else "Bad Request", JSONObject().put("success", ok))
                } else {
                    val arr = JSONArray()
                    val allRegions = mutableListOf<JSONObject>()
                    for (dim in DimensionType.entries) {
                        val rDir = resolveRegionDir(dim)
                        if (!rDir.exists()) continue
                        rDir.listFiles()?.filter { it.isFile && it.name.endsWith(".mca") }?.forEach { f ->
                            val parts = f.name.split(".")
                            val rx = parts.getOrNull(1)?.toIntOrNull() ?: 0
                            val rz = parts.getOrNull(2)?.toIntOrNull() ?: 0
                            val chunks = ((f.length() / 4096L).toInt()).coerceIn(1, 1024)
                            allRegions.add(
                                JSONObject()
                                    .put("dimension", dim.name)
                                    .put("dimensionName", dim.displayName)
                                    .put("fileName", f.name)
                                    .put("regionX", rx)
                                    .put("regionZ", rz)
                                    .put("sizeBytes", f.length())
                                    .put("chunkCount", chunks)
                            )
                        }
                    }
                    allRegions.sortedByDescending { it.optLong("sizeBytes", 0L) }.take(50).forEach { arr.put(it) }
                    DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("regions", arr).put("totalCount", allRegions.size))
                }
            }
            sub == "pregen" -> {
                val pregenMgr = com.devwithzachary.mineserve.engine.WorldPregenManager
                if (method == "POST") {
                    val j = DesktopWebJsonUtils.parseJson(body)
                    val action = j.optString("action", "start").lowercase()
                    if (action == "stop") {
                        pregenMgr.stopPregen(server.id) { cmd -> processManager.sendCommand(server.id, cmd) }
                        userRepository.recordAudit(currentUser, "WORLD_PREGEN_STOP", server.name, "Stopped chunk pre-generation", effectiveIp)
                    } else {
                        if (!processManager.isServerRunning(server.id)) {
                            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Start the server before running chunk pre-generation."))
                            return
                        }
                        val dim = runCatching {
                            DimensionType.valueOf(j.optString("dimension", "OVERWORLD").uppercase())
                        }.getOrDefault(DimensionType.OVERWORLD)
                        val radius = j.optInt("radiusBlocks", 500).coerceIn(64, 5000)
                        pregenMgr.startPregen(
                            serverId = server.id,
                            serverDir = serverDir,
                            dimension = dim,
                            centerX = 0,
                            centerZ = 0,
                            radiusBlocks = radius
                        ) { cmd -> processManager.sendCommand(server.id, cmd) }
                        userRepository.recordAudit(currentUser, "WORLD_PREGEN_START", server.name, "${dim.displayName} ${radius}m", effectiveIp)
                    }
                }
                val st = pregenMgr.getState(server.id)
                DesktopWebJsonUtils.sendJson(
                    out, 200, "OK",
                    JSONObject()
                        .put("isRunning", st.isRunning)
                        .put("dimension", st.dimension.name)
                        .put("radiusBlocks", st.radiusBlocks)
                        .put("completedBatches", st.completedBatches)
                        .put("totalBatches", st.totalBatches)
                        .put("percent", st.percent)
                        .put("usingChunky", st.usingChunky)
                        .put("statusMessage", st.statusMessage)
                )
            }
            else -> DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true))
        }
    }

    suspend fun handleWorldImport(
        out: OutputStream,
        serverId: String,
        queryParams: Map<String, String>,
        tmpFile: File,
        user: PanelUser,
        effectiveIp: String
    ) {
        val srv = serverRepository.getServer(serverId)
        if (srv == null) {
            DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "Server not found"))
            return
        }
        if (processManager.isServerRunning(srv.id)) {
            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Stop the server before importing a world."))
            return
        }
        if (queryParams["createBackup"]?.toBooleanStrictOrNull() ?: true) {
            serverRepository.createBackup(srv.id, worldOnly = true)
        }
        val levelName = serverRepository.loadServerProperties(srv.id).levelName.ifBlank { "world" }
        val serverDir = serverRepository.getServerDirectory(srv.id)
        val res = WorldArchiveImporter.importWorldFromZip(
            serverDir = serverDir,
            zipFile = tmpFile,
            levelName = levelName,
            isBedrockServer = srv.type == com.devwithzachary.mineserve.model.ServerType.BEDROCK_BDS
        )
        if (res.isFailure) {
            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", res.exceptionOrNull()?.message ?: "World import failed"))
        } else {
            userRepository.recordAudit(user, "WORLD_IMPORT", srv.name, "Imported world archive (${res.getOrDefault(0)} files)", effectiveIp)
            DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true).put("extractedCount", res.getOrDefault(0)))
        }
    }

    suspend fun handleLiveMapRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String,
        requirePerm: (Permission) -> Boolean
    ) {
        val perm = if (method == "GET") Permission.SERVER_VIEW else Permission.SERVER_SETTINGS_WRITE
        if (!requirePerm(perm)) return
        val serverDir = serverRepository.getServerDirectory(server.id)
        val isModServer = server.type.supportsMods && !server.type.supportsPlugins
        val actualPort = actualWebPortProvider()

        when {
            sub == null && method == "GET" -> {
                val installed = WebMapPluginType.detectInstalled(serverDir)
                val mapPort = WebMapPluginType.detectSquaremapPort(serverDir)
                val localIp = DesktopHostTelemetry.getLocalIpAddress() ?: "127.0.0.1"
                val suggested = if (actualPort == WebMapPluginType.SQUAREMAP.defaultPort) {
                    WebMapPluginType.SQUAREMAP.defaultPort + 1
                } else {
                    WebMapPluginType.SQUAREMAP.defaultPort
                }
                DesktopWebJsonUtils.sendJson(
                    out, 200, "OK",
                    JSONObject()
                        .put("installed", installed != null)
                        .put("pluginName", installed?.displayName ?: "")
                        .put("port", mapPort)
                        .put("webAdminPort", actualPort)
                        .put("portConflict", mapPort == actualPort)
                        .put("suggestedPort", suggested)
                        .put("isServerRunning", processManager.isServerRunning(server.id))
                        .put("supportsPluginsOrMods", server.type.supportsPlugins || server.type.supportsMods)
                        .put("localMapUrl", "http://$localIp:$mapPort")
                )
            }
            sub == "install" && method == "POST" -> {
                val loader = server.type.name.lowercase()
                val resolved = modrinthApi.resolveDownloadUrl(WebMapPluginType.SQUAREMAP.modrinthSlug, isModServer, loader, server.version)
                    ?: modrinthApi.resolveDownloadUrl(WebMapPluginType.SQUAREMAP.modrinthSlug, isModServer, null, null)
                if (resolved == null) {
                    DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Could not resolve Squaremap download from Modrinth."))
                    return
                }
                val (fileName, downloadUrl) = resolved
                val folder = File(serverDir, if (isModServer) "mods" else "plugins").apply { mkdirs() }
                val dest = File(folder, fileName)
                val ok = softwareManager.downloadFile(downloadUrl, dest)
                if (ok) {
                    val safePort = if (actualPort == WebMapPluginType.SQUAREMAP.defaultPort) WebMapPluginType.SQUAREMAP.defaultPort + 1 else WebMapPluginType.SQUAREMAP.defaultPort
                    WebMapPluginType.setSquaremapPort(serverDir, isModServer, safePort)
                    userRepository.recordAudit(currentUser, "LIVEMAP_INSTALL", server.name, "$fileName (port $safePort)", effectiveIp)
                }
                DesktopWebJsonUtils.sendJson(out, if (ok) 200 else 500, if (ok) "OK" else "Internal Server Error", JSONObject().put("success", ok).put("fileName", fileName))
            }
            sub == "uninstall" && method == "POST" -> {
                val installedFile = WebMapPluginType.findInstalledFile(serverDir)
                val deleted = installedFile?.delete() ?: false
                if (deleted) userRepository.recordAudit(currentUser, "LIVEMAP_UNINSTALL", server.name, installedFile.name, effectiveIp)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", deleted))
            }
            sub == "port" && method == "POST" -> {
                val newPort = DesktopWebJsonUtils.parseJson(body).optInt("port", WebMapPluginType.SQUAREMAP.defaultPort)
                if (newPort !in 1024..65535) {
                    DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Port must be between 1024 and 65535."))
                    return
                }
                WebMapPluginType.setSquaremapPort(serverDir, isModServer, newPort)
                userRepository.recordAudit(currentUser, "LIVEMAP_PORT", server.name, "Port $newPort", effectiveIp)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true).put("port", newPort))
            }
            sub == "render" && method == "POST" -> {
                if (!requirePerm(Permission.SERVER_SETTINGS_WRITE)) return
                if (!processManager.isServerRunning(server.id)) {
                    DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Start the server before rendering the live map."))
                    return
                }
                val j = DesktopWebJsonUtils.parseJson(body)
                val action = j.optString("action", "start").lowercase()
                val dim = j.optString("dimension", "OVERWORLD").uppercase()
                val levelName = serverRepository.loadServerProperties(server.id).levelName.ifBlank { "world" }
                val targetWorld = when (dim) {
                    "NETHER" -> "${levelName}_nether"
                    "THE_END" -> "${levelName}_the_end"
                    else -> levelName
                }
                val cmd = if (action == "cancel") {
                    "squaremap cancelrender $targetWorld"
                } else {
                    "squaremap fullrender $targetWorld"
                }
                processManager.sendCommand(server.id, cmd)
                userRepository.recordAudit(currentUser, "LIVEMAP_RENDER", server.name, cmd, effectiveIp)
                DesktopWebJsonUtils.sendJson(
                    out, 200, "OK",
                    JSONObject()
                        .put("success", true)
                        .put("command", cmd)
                        .put("world", targetWorld)
                )
            }
            else -> DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "Unknown livemap route"))
        }
    }


}
