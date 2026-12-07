package com.devwithzachary.mineserve.desktop

import com.devwithzachary.mineserve.api.ModrinthApiClient
import com.devwithzachary.mineserve.auth.PanelUser
import com.devwithzachary.mineserve.auth.UserRepository
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.net.http.WebAdminPayloadBuilders
import com.devwithzachary.mineserve.net.http.WebHttpUtils
import com.devwithzachary.mineserve.util.ContentUploadValidator
import java.io.File
import java.io.OutputStream
import org.json.JSONArray
import org.json.JSONObject


internal class DesktopWebPluginHandlers(
    private val serverRepository: DesktopServerRepository,
    private val processManager: DesktopProcessManager,
    private val softwareManager: DesktopServerSoftwareManager,
    private val userRepository: UserRepository
) {
    private val modrinthApi = ModrinthApiClient()

    suspend fun handlePluginsRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        queryParams: Map<String, String>,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String
    ) {
        val isMod = server.type.supportsMods && !server.type.supportsPlugins
        val folderName = if (isMod) "mods" else "plugins"
        val dir = File(serverRepository.getServerDirectory(server.id), folderName).apply { mkdirs() }

        when {
            sub == null && method == "GET" -> {
                val arr = JSONArray()
                (dir.listFiles() ?: emptyArray())
                    .filter { it.isFile && (it.name.endsWith(".jar", true) || it.name.endsWith(".jar.disabled", true)) }
                    .sortedBy { it.name.lowercase() }
                    .forEach { f ->
                        val enabled = f.name.endsWith(".jar", true)
                        val cleanName = f.name.removeSuffix(".disabled").removeSuffix(".jar")
                        arr.put(
                            JSONObject()
                                .put("id", f.name)
                                .put("fileName", f.name)
                                .put("name", cleanName)
                                .put("displayName", cleanName)
                                .put("enabled", enabled)
                                .put("isMod", isMod)
                                .put("sizeBytes", f.length())
                        )
                    }
                DesktopWebJsonUtils.sendJson(
                    out, 200, "OK",
                    JSONObject()
                        .put("folder", folderName)
                        .put("supportsPlugins", server.type.supportsPlugins)
                        .put("supportsMods", server.type.supportsMods)
                        .put("items", arr)
                )
            }
            sub == "toggle" && method == "POST" -> {
                val fname = File(DesktopWebJsonUtils.parseJson(body).optString("fileName", "")).name
                val src = File(dir, fname)
                if (!src.exists()) {
                    DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "File not found"))
                    return
                }
                val dst = if (fname.endsWith(".disabled")) File(dir, fname.removeSuffix(".disabled")) else File(dir, "$fname.disabled")
                val ok = src.renameTo(dst)
                if (ok) userRepository.recordAudit(currentUser, "PLUGIN_TOGGLE", server.name, dst.name, effectiveIp)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", ok))
            }
            sub == "delete" && method == "POST" -> {
                val fname = File(DesktopWebJsonUtils.parseJson(body).optString("fileName", "")).name
                val ok = File(dir, fname).delete()
                if (ok) userRepository.recordAudit(currentUser, "PLUGIN_DELETE", server.name, fname, effectiveIp)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", ok))
            }
            sub == "search" && method == "GET" -> {
                val query = queryParams["q"] ?: ""
                val loaderFilter = server.type.modrinthLoader
                val results = runCatching {
                    modrinthApi.search(query = query, isMod = isMod, loaderFilter = loaderFilter, gameVersion = server.version)
                }.getOrDefault(emptyList())
                val arr = JSONArray()
                results.forEach { p ->
                    arr.put(
                        JSONObject()
                            .put("id", p.id)
                            .put("projectId", p.id)
                            .put("slug", p.slug)
                            .put("name", p.name)
                            .put("title", p.name)
                            .put("description", p.description)
                            .put("downloads", p.downloads)
                            .put("author", p.author)
                            .put("iconUrl", p.iconUrl ?: "")
                    )
                }
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("results", arr))
            }
            sub == "details" && method == "GET" -> {
                val cleanId = (queryParams["projectId"] ?: "").trim()
                if (!cleanId.matches(Regex("^[A-Za-z0-9_-]{1,128}$"))) {
                    DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Invalid projectId"))
                    return
                }
                val details = runCatching { modrinthApi.getProjectDetails(cleanId) }.getOrNull()
                if (details == null) {
                    DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "Project details not found on Modrinth."))
                    return
                }
                DesktopWebJsonUtils.sendJson(
                    out, 200, "OK",
                    JSONObject()
                        .put("id", details.id)
                        .put("slug", details.slug)
                        .put("title", details.title)
                        .put("description", details.description)
                        .put("body", details.body)
                        .put("iconUrl", details.iconUrl ?: "")
                        .put("downloads", details.downloads)
                        .put("followers", details.followers)
                        .put("categories", JSONArray(details.categories))
                        .put("loaders", JSONArray(details.loaders))
                        .put("gameVersions", JSONArray(details.gameVersions))
                        .put("sourceUrl", details.sourceUrl ?: "")
                        .put("wikiUrl", details.wikiUrl ?: "")
                        .put("issuesUrl", details.issuesUrl ?: "")
                        .put("projectUrl", "https://modrinth.com/project/${details.slug}")
                )
            }
            sub == "install" && method == "POST" -> {
                val j = DesktopWebJsonUtils.parseJson(body)
                val projectId = j.optString("projectId", "").ifBlank { j.optString("id", "") }.trim()
                val loaderFilter = server.type.modrinthLoader
                val fileInfo = runCatching {
                    modrinthApi.resolveDownloadUrl(projectId, isMod, loaderFilter, server.version)
                }.getOrNull()
                if (fileInfo == null) {
                    DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "No compatible version found on Modrinth."))
                    return
                }
                val (fileName, downloadUrl) = fileInfo
                val dest = File(dir, fileName)
                val ok = softwareManager.downloadFile(downloadUrl, dest)
                if (ok) userRepository.recordAudit(currentUser, "PLUGIN_INSTALL", server.name, fileName, effectiveIp)
                DesktopWebJsonUtils.sendJson(out, if (ok) 200 else 500, if (ok) "OK" else "Internal Server Error", JSONObject().put("success", ok).put("fileName", fileName))
            }
            else -> DesktopWebJsonUtils.sendJson(out, 404, "Not Found", JSONObject().put("error", "Unknown plugins route"))
        }
    }

    fun handlePluginUpload(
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
        val safeName = File(queryParams["name"] ?: "").name.trim()
        val force = queryParams["force"]?.equals("true", ignoreCase = true) == true
        if (safeName.isBlank() || !safeName.endsWith(".jar", ignoreCase = true)) {
            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Only .jar files are supported."))
            return
        }
        val validation = ContentUploadValidator.validatePluginOrModUpload(
            file = tmpFile,
            originalFileName = safeName,
            serverType = srv.type,
            serverVersion = srv.version
        )
        if (validation.hasIssues) {
            if (!force) {
                val payload = WebAdminPayloadBuilders.buildContentValidationJson(validation)
                WebHttpUtils.sendResponse(out, 409, "Conflict", "application/json; charset=utf-8", payload.toByteArray(Charsets.UTF_8))
                return
            }
            if (!validation.allowOverride) {
                DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", validation.summaryMessage))
                return
            }
        }
        val folder = if (srv.type.supportsMods && !srv.type.supportsPlugins) "mods" else "plugins"
        val dest = File(File(serverRepository.getServerDirectory(srv.id), folder).apply { mkdirs() }, safeName)
        tmpFile.copyTo(dest, overwrite = true)
        userRepository.recordAudit(user, "PLUGIN_UPLOAD", srv.name, safeName, effectiveIp)
        DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true).put("fileName", safeName).put("folder", folder))
    }


}
