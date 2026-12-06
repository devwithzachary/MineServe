package com.devwithzachary.mineserve.desktop

import com.devwithzachary.mineserve.auth.PanelUser
import com.devwithzachary.mineserve.auth.UserRepository
import com.devwithzachary.mineserve.core.CoreLog
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.net.http.WebAdminPayloadBuilders
import com.devwithzachary.mineserve.net.http.WebHttpUtils
import com.devwithzachary.mineserve.util.ContentUploadValidator
import com.devwithzachary.mineserve.util.FileStorageUtils
import com.devwithzachary.mineserve.util.ServerArchiveImporter
import com.devwithzachary.mineserve.util.ServerModFilter
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject


private data class AsyncJobState(
    val status: String,
    val progress: Int,
    val message: String,
    val serverId: String? = null
)

private data class DesktopModpackJob(
    val id: String,
    val serverId: String,
    @Volatile var status: String = "RUNNING",
    @Volatile var message: String = "Reading Modpack Metadata...",
    @Volatile var currentFile: String = "",
    @Volatile var progressPercent: Int = 0,
    @Volatile var error: String? = null
)

internal class DesktopWebProvisioningHandlers(
    private val paths: DesktopDataPaths,
    private val serverRepository: DesktopServerRepository,
    private val processManager: DesktopProcessManager,
    private val softwareManager: DesktopServerSoftwareManager,
    private val userRepository: UserRepository,
    private val scopeProvider: () -> CoroutineScope?
) {
    companion object {
        private const val TAG = "DesktopWebProvisioningHandlers"
    }

    private val jobs = ConcurrentHashMap<String, AsyncJobState>()
    private val modpackJobs = ConcurrentHashMap<String, DesktopModpackJob>()

    fun handleSoftwareTypes(out: OutputStream) {
        val arr = JSONArray()
        ServerType.entries.filter { it != ServerType.CUSTOM }.forEach { t ->
            val unsupportedOnHost = DesktopPlatform.isMacOs && t == ServerType.BEDROCK_BDS
            val unsupportedReason = if (unsupportedOnHost) {
                "Unavailable on macOS (no native Mojang binary). Use Paper + Geyser instead."
            } else {
                ""
            }
            arr.put(
                JSONObject()
                    .put("name", t.name)
                    .put("displayName", t.displayName)
                    .put("description", t.description)
                    .put("supportsPlugins", t.supportsPlugins)
                    .put("supportsMods", t.supportsMods)
                    .put("defaultJavaVersion", t.defaultJavaVersion)
                    .put("unsupportedOnHost", unsupportedOnHost)
                    .put("unsupportedReason", unsupportedReason)
            )
        }
        DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("types", arr))
    }

    suspend fun handleSoftwareVersions(out: OutputStream, typeParam: String?) {
        val type = runCatching { ServerType.valueOf((typeParam ?: "PAPER").uppercase()) }
            .getOrElse {
                DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Invalid server type"))
                return
            }
        val versions = softwareManager.fetchAvailableVersions(type)
        DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("type", type.name).put("versions", JSONArray(versions)))
    }

    fun handleCreateServer(out: OutputStream, body: String, currentUser: PanelUser, effectiveIp: String) {
        val j = DesktopWebJsonUtils.parseJson(body)
        val name = j.optString("name", "").trim()
        val type = runCatching { ServerType.valueOf(j.optString("type", "PAPER").uppercase()) }
            .getOrElse {
                DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Invalid server type"))
                return
            }
        val version = j.optString("version", "").trim()
        val port = j.optInt("port", 25565)
        val ramMb = j.optInt("ramMb", DesktopHostTelemetry.getMemoryInfo().defaultRamMb)
        val motd = j.optString("motd", "A MineServe ${DesktopPlatform.shortName} Server").ifBlank { "A MineServe ${DesktopPlatform.shortName} Server" }
        val eula = j.optBoolean("eulaAccepted", false)
        if (name.isBlank() || version.isBlank() || !eula) {
            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Name, version, and EULA acceptance are required."))
            return
        }
        if (DesktopPlatform.isMacOs && type == ServerType.BEDROCK_BDS) {
            DesktopWebJsonUtils.sendJson(
                out,
                400,
                "Bad Request",
                JSONObject().put("error", "Mojang does not publish a native macOS Bedrock Dedicated Server binary. Use Paper + GeyserMC instead.")
            )
            return
        }

        val jobId = UUID.randomUUID().toString().take(8)
        jobs[jobId] = AsyncJobState("running", 5, "Resolving ${type.displayName} $version...")
        userRepository.recordAudit(currentUser, "SERVER_CREATE", name, "${type.displayName} $version", effectiveIp)

        scopeProvider()?.launch {
            try {
                val buildInfo = softwareManager.resolveLatestBuild(type, version)
                val jarName = when {
                    type == ServerType.FORGE || type == ServerType.NEOFORGE -> "installer.jar"
                    type == ServerType.BEDROCK_BDS -> DesktopPlatform.bedrockBinaryName
                    else -> "server.jar"
                }
                val server = serverRepository.createServer(
                    name = name,
                    type = type,
                    version = version,
                    port = port.coerceIn(1, 65535),
                    ramMb = ramMb.coerceAtLeast(256),
                    motd = motd,
                    jarFileName = jarName,
                    serverBuild = buildInfo?.first,
                    eulaAccepted = true
                )
                softwareManager.provisionServer(server, buildInfo?.second) { msg, pct ->
                    jobs[jobId] = AsyncJobState("running", pct.coerceIn(15, 99), msg, server.id)
                }
                jobs[jobId] = AsyncJobState("done", 100, "Server created successfully!", server.id)
            } catch (e: Exception) {
                jobs[jobId] = AsyncJobState("error", 0, e.message ?: "Server creation failed")
            }
        }
        DesktopWebJsonUtils.sendJson(out, 202, "Accepted", JSONObject().put("jobId", jobId))
    }

    fun handleGetJob(out: OutputStream, jobId: String) {
        val job = jobs[jobId]
        if (job == null) {
            DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "Job not found"))
        } else {
            val obj = JSONObject()
                .put("status", job.status)
                .put("progress", job.progress)
                .put("message", job.message)
            if (job.serverId != null) obj.put("serverId", job.serverId)
            DesktopWebJsonUtils.sendJson(out, 200, "OK", obj)
        }
    }

    suspend fun handleBuildStatus(out: OutputStream, server: MinecraftServer) {
        val resolved = softwareManager.resolveLatestBuild(server.type, server.version)
        val latestBuild = resolved?.first.orEmpty()
        val currentBuild = server.serverBuild.orEmpty()
        DesktopWebJsonUtils.sendJson(
            out, 200, "OK",
            JSONObject()
                .put("type", server.type.name)
                .put("currentVersion", server.version)
                .put("currentBuild", currentBuild)
                .put("latestBuild", latestBuild)
                .put("updateAvailable", latestBuild.isNotBlank() && latestBuild != currentBuild)
        )
    }

    fun handleUpgradeServer(out: OutputStream, server: MinecraftServer, body: String, currentUser: PanelUser, effectiveIp: String) {
        val j = DesktopWebJsonUtils.parseJson(body)
        val newVer = j.optString("newVersion", "").trim().ifBlank { server.version }
        val createBackup = j.optBoolean("createBackup", true)
        val jobId = UUID.randomUUID().toString().take(8)
        jobs[jobId] = AsyncJobState("running", 2, "Preparing upgrade to $newVer...", server.id)
        userRepository.recordAudit(currentUser, "SERVER_UPGRADE", server.name, "Target: $newVer", effectiveIp)
        scopeProvider()?.launch {
            val ok = softwareManager.upgradeServerVersion(server, newVer, createBackup, processManager) { msg, pct ->
                jobs[jobId] = AsyncJobState("running", pct.coerceIn(1, 99), msg, server.id)
            }
            jobs[jobId] = if (ok) {
                AsyncJobState("done", 100, "Upgraded ${server.name} to $newVer!", server.id)
            } else {
                AsyncJobState("error", 0, "Failed to upgrade to $newVer.", server.id)
            }
        }
        DesktopWebJsonUtils.sendJson(out, 202, "Accepted", JSONObject().put("jobId", jobId))
    }

    fun handleImportServerZip(
        out: OutputStream,
        queryParams: Map<String, String>,
        zipFile: File,
        user: PanelUser,
        effectiveIp: String
    ) {
        val name = (queryParams["name"] ?: "").trim()
        val type = runCatching { ServerType.valueOf((queryParams["type"] ?: "PAPER").uppercase()) }.getOrDefault(ServerType.PAPER)
        val version = (queryParams["version"] ?: "Custom").trim().ifBlank { "Custom" }
        val port = queryParams["port"]?.toIntOrNull() ?: 25565
        val ramMb = queryParams["ramMb"]?.toIntOrNull() ?: 2048
        val eula = queryParams["eulaAccepted"]?.toBooleanStrictOrNull() ?: false
        if (name.isBlank() || !eula) {
            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Server name and EULA acceptance are required."))
            return
        }
        val srv = serverRepository.createServer(
            name = name,
            type = type,
            version = version,
            port = port.coerceIn(1, 65535),
            ramMb = ramMb.coerceAtLeast(256),
            motd = "Imported MineServe Server",
            jarFileName = if (type == ServerType.BEDROCK_BDS) DesktopPlatform.bedrockBinaryName else "server.jar",
            eulaAccepted = true
        )
        val dir = serverRepository.getServerDirectory(srv.id)
        val res = ServerArchiveImporter.importServerZip(
            zipFile = zipFile,
            targetServerDir = dir,
            requestedType = type,
            bedrockBinaryName = DesktopPlatform.bedrockBinaryName
        )
        val info = res.getOrElse { err ->
            serverRepository.deleteServer(srv.id)
            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", err.message ?: "Failed to import server zip"))
            return
        }
        val nextType = info.detectedType ?: srv.type
        if (info.jarFileName != srv.jarFileName || nextType != srv.type) {
            serverRepository.updateServer(srv.copy(jarFileName = info.jarFileName, type = nextType))
        }
        userRepository.recordAudit(user, "SERVER_IMPORT", srv.name, "Imported zip (${info.jarFileName})", effectiveIp)
        DesktopWebJsonUtils.sendJson(
            out, 200, "OK",
            JSONObject()
                .put("success", true)
                .put("serverId", srv.id)
                .put("name", srv.name)
                .put("jarFileName", info.jarFileName)
                .put("extractedCount", info.extractedCount)
        )
    }

    fun handleStartModpackImport(
        out: OutputStream,
        serverId: String,
        queryParams: Map<String, String>,
        mrpackFile: File,
        user: PanelUser,
        effectiveIp: String
    ): Boolean {
        val srv = serverRepository.getServer(serverId)
        if (srv == null) {
            mrpackFile.delete()
            DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "Server not found"))
            return false
        }
        if (processManager.isServerRunning(serverId)) {
            mrpackFile.delete()
            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Stop the server before importing a modpack."))
            return false
        }
        if (!srv.type.supportsMods && !srv.type.supportsPlugins) {
            mrpackFile.delete()
            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "This server software does not support modpacks."))
            return false
        }
        val force = queryParams["force"]?.equals("true", ignoreCase = true) == true
        val safeName = File(queryParams["name"] ?: "modpack.mrpack").name.ifBlank { "modpack.mrpack" }
        val validation = ContentUploadValidator.validateModpackUpload(
            file = mrpackFile,
            originalFileName = safeName,
            serverType = srv.type,
            serverVersion = srv.version
        )
        if (validation.hasIssues) {
            if (!force) {
                mrpackFile.delete()
                val payload = WebAdminPayloadBuilders.buildContentValidationJson(validation)
                WebHttpUtils.sendResponse(out, 409, "Conflict", "application/json; charset=utf-8", payload.toByteArray(Charsets.UTF_8))
                return false
            }
            if (!validation.allowOverride) {
                mrpackFile.delete()
                DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", validation.summaryMessage))
                return false
            }
        }

        val jobId = UUID.randomUUID().toString()
        val job = DesktopModpackJob(id = jobId, serverId = serverId)
        modpackJobs[jobId] = job
        val serverDir = serverRepository.getServerDirectory(serverId)
        userRepository.recordAudit(user, "MODPACK_IMPORT", srv.name, "Started .mrpack import", effectiveIp)

        scopeProvider()?.launch {
            try {
                var indexJsonStr: String? = null
                ZipInputStream(BufferedInputStream(FileInputStream(mrpackFile))).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name.replace('\\', '/')
                        if (name == "modrinth.index.json") {
                            indexJsonStr = zis.bufferedReader(Charsets.UTF_8).readText()
                        } else if ((name.startsWith("overrides/") || name.startsWith("server-overrides/")) && !entry.isDirectory) {
                            val rel = if (name.startsWith("server-overrides/")) {
                                name.removePrefix("server-overrides/")
                            } else {
                                name.removePrefix("overrides/")
                            }
                            val target = File(serverDir, rel)
                            if (FileStorageUtils.isPathInside(target, serverDir)) {
                                target.parentFile?.mkdirs()
                                FileOutputStream(target).use { zis.copyTo(it) }
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }

                val rawIndex = indexJsonStr ?: throw IllegalArgumentException("Invalid .mrpack archive: modrinth.index.json is missing.")
                val indexObj = JSONObject(rawIndex)
                val packName = indexObj.optString("name", "Modpack")
                val versionId = indexObj.optString("versionId", "")
                val filesArr = indexObj.optJSONArray("files") ?: JSONArray()

                data class ModFileSpec(val path: String, val downloads: List<String>)
                val toDownload = mutableListOf<ModFileSpec>()
                for (i in 0 until filesArr.length()) {
                    val fObj = filesArr.optJSONObject(i) ?: continue
                    val env = fObj.optJSONObject("env")
                    val serverEnv = env?.optString("server", "required") ?: "required"
                    if (serverEnv.equals("unsupported", ignoreCase = true)) continue
                    val fPath = fObj.optString("path", "").trim()
                    val dls = DesktopWebJsonUtils.parseStringArray(fObj.optJSONArray("downloads"))
                    if (fPath.isNotBlank() && dls.isNotEmpty()) {
                        toDownload.add(ModFileSpec(fPath, dls))
                    }
                }

                val total = toDownload.size.coerceAtLeast(1)
                for ((idx, spec) in toDownload.withIndex()) {
                    val dest = File(serverDir, spec.path)
                    if (!FileStorageUtils.isPathInside(dest, serverDir)) continue
                    dest.parentFile?.mkdirs()
                    val fname = dest.name
                    job.message = "Downloading Mods (${idx + 1}/${toDownload.size})"
                    job.currentFile = fname
                    job.progressPercent = (((idx + 1) * 100) / total).coerceIn(1, 99)

                    var ok = false
                    for (url in spec.downloads) {
                        if (runCatching { softwareManager.downloadFile(url, dest) }.getOrDefault(false)) {
                            ok = true
                            break
                        }
                    }
                    if (!ok) CoreLog.w(TAG, "[Modpack] Failed downloading $fname from all mirrors")
                }

                val disabledClientMods = ServerModFilter.disableClientOnlyMods(serverDir)
                val disabledSuffix = if (disabledClientMods.isNotEmpty()) {
                    ", auto-disabled ${disabledClientMods.size} client-only mod(s)"
                } else ""

                job.status = "DONE"
                job.progressPercent = 100
                job.currentFile = ""
                job.message = "Imported $packName${if (versionId.isNotBlank()) " ($versionId)" else ""} (${toDownload.size} files$disabledSuffix)"
            } catch (e: Exception) {
                CoreLog.e(TAG, "Modpack import failed", e)
                job.status = "ERROR"
                job.error = e.message ?: "Modpack import failed."
            } finally {
                mrpackFile.delete()
            }
        }

        DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true).put("jobId", jobId))
        return true
    }

    fun handleGetModpackJob(out: OutputStream, serverId: String, jobId: String) {
        val job = modpackJobs[jobId]?.takeIf { it.serverId == serverId }
        if (job == null) {
            DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "Modpack import job not found"))
        } else {
            val obj = JSONObject()
                .put("jobId", job.id)
                .put("status", job.status)
                .put("message", job.message)
                .put("currentFile", job.currentFile)
                .put("progressPercent", job.progressPercent)
            if (job.error != null) obj.put("error", job.error)
            DesktopWebJsonUtils.sendJson(out, 200, "OK", obj)
        }
    }

}
