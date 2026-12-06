package com.devwithzachary.mineserve.api

import com.devwithzachary.mineserve.core.CoreLog as Log
import com.devwithzachary.mineserve.model.PluginModEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import java.net.URLEncoder

@Serializable
data class ModrinthProjectDetails(
    val id: String,
    val slug: String,
    val title: String,
    val description: String,
    val body: String = "",
    val iconUrl: String? = null,
    val author: String = "",
    val downloads: Int = 0,
    val followers: Int = 0,
    val categories: List<String> = emptyList(),
    val loaders: List<String> = emptyList(),
    val gameVersions: List<String> = emptyList(),
    val sourceUrl: String? = null,
    val wikiUrl: String? = null,
    val issuesUrl: String? = null
)

@Serializable
data class ModrinthVersionFile(
    val url: String,
    val fileName: String,
    val primary: Boolean,
    val sizeBytes: Long
)

@Serializable
data class ModrinthVersionInfo(
    val id: String,
    val name: String,
    val versionNumber: String,
    val gameVersions: List<String>,
    val loaders: List<String>,
    val files: List<ModrinthVersionFile>
)

class ModrinthApiClient(
    private val client: OkHttpClient = MineServeHttpClient.client,
    private val json: Json = Json { ignoreUnknownKeys = true }
) {
    companion object {
        private const val TAG = "ModrinthApiClient"
        private const val BASE_URL = "https://api.modrinth.com/v2"

        fun compatibleLoaders(targetLoader: String): List<String> = when (targetLoader.lowercase()) {
            "paper" -> listOf("paper", "spigot", "bukkit")
            "purpur" -> listOf("purpur", "paper", "spigot", "bukkit")
            "folia" -> listOf("folia", "paper", "spigot", "bukkit")
            "bungeecord" -> listOf("bungeecord", "waterfall")
            "velocity" -> listOf("velocity")
            else -> listOf(targetLoader.lowercase())
        }

        fun selectBestVersion(
            versions: List<ModrinthVersionInfo>,
            loaderFilter: String?,
            gameVersion: String?
        ): ModrinthVersionInfo? {
            if (versions.isEmpty()) return null
            val targetLoader = loaderFilter?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            if (targetLoader != null) {
                val compatible = compatibleLoaders(targetLoader)
                if (!gameVersion.isNullOrBlank()) {
                    versions.firstOrNull { ver ->
                        ver.loaders.any { it.equals(targetLoader, ignoreCase = true) } &&
                            ver.gameVersions.contains(gameVersion)
                    }?.let { return it }

                    versions.firstOrNull { ver ->
                        ver.loaders.any { loader -> compatible.any { it.equals(loader, ignoreCase = true) } } &&
                            ver.gameVersions.contains(gameVersion)
                    }?.let { return it }
                }

                versions.firstOrNull { ver ->
                    ver.loaders.any { it.equals(targetLoader, ignoreCase = true) }
                }?.let { return it }

                versions.firstOrNull { ver ->
                    ver.loaders.any { loader -> compatible.any { it.equals(loader, ignoreCase = true) } }
                }?.let { return it }
            }
            if (!gameVersion.isNullOrBlank()) {
                versions.firstOrNull { it.gameVersions.contains(gameVersion) }?.let { return it }
            }
            return versions.firstOrNull()
        }
    }

    suspend fun search(
        query: String,
        isMod: Boolean,
        loaderFilter: String? = null,
        gameVersion: String? = null
    ): List<PluginModEntry> = withContext(Dispatchers.IO) {
        try {
            val projectType = if (isMod) "mod" else "plugin"
            val facetList = mutableListOf("[\"project_type:$projectType\"]")

            if (isMod && !loaderFilter.isNullOrBlank()) {
                val cleanLoader = loaderFilter.lowercase()
                if (cleanLoader.contains("fabric")) {
                    facetList.add("[\"categories:fabric\"]")
                } else if (cleanLoader.contains("neoforge")) {
                    facetList.add("[\"categories:neoforge\"]")
                } else if (cleanLoader.contains("forge")) {
                    facetList.add("[\"categories:forge\"]")
                }
            } else if (!isMod) {
                val cleanLoader = loaderFilter?.lowercase().orEmpty()
                when {
                    cleanLoader.contains("velocity") -> facetList.add("[\"categories:velocity\"]")
                    cleanLoader.contains("bungee") -> facetList.add("[\"categories:bungeecord\",\"categories:waterfall\"]")
                    else -> facetList.add("[\"categories:paper\",\"categories:spigot\",\"categories:purpur\",\"categories:folia\",\"categories:bukkit\"]")
                }
            }

            val facetsParam = "[${facetList.joinToString(",")}]"
            val encodedFacets = URLEncoder.encode(facetsParam, "UTF-8")
            val encodedQuery = URLEncoder.encode(query.trim(), "UTF-8")
            val url = "$BASE_URL/search?query=$encodedQuery&facets=$encodedFacets&limit=25"

            Log.d(TAG, "Executing Modrinth search: $url")
            val req = MineServeHttpClient.newGetRequest(url)
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "Search HTTP error: ${resp.code}")
                    return@withContext emptyList()
                }
                val body = resp.body?.string() ?: return@withContext emptyList()
                val obj = json.parseToJsonElement(body).jsonObject
                val hits = obj["hits"]?.jsonArray ?: return@withContext emptyList()

                hits.map {
                    val hit = it.jsonObject
                    val categories = hit["categories"]?.jsonArray?.mapNotNull { c -> c.jsonPrimitive.contentOrNull } ?: emptyList()
                    val slug = hit["slug"]?.jsonPrimitive?.contentOrNull ?: "item"
                    val downloads = hit["downloads"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
                    val iconUrl = hit["icon_url"]?.jsonPrimitive?.contentOrNull?.takeIf { u -> u.isNotBlank() }
                    val title = hit["title"]?.jsonPrimitive?.contentOrNull ?: slug
                    val desc = hit["description"]?.jsonPrimitive?.contentOrNull ?: ""
                    val author = hit["author"]?.jsonPrimitive?.contentOrNull ?: ""
                    val latestVer = hit["latest_version"]?.jsonPrimitive?.contentOrNull ?: ""

                    PluginModEntry(
                        id = hit["project_id"]?.jsonPrimitive?.contentOrNull ?: slug,
                        fileName = "$slug.jar",
                        name = title,
                        version = latestVer,
                        description = desc,
                        author = author,
                        enabled = true,
                        isMod = isMod,
                        iconUrl = iconUrl,
                        downloads = downloads,
                        categories = categories,
                        slug = slug
                    )
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to search Modrinth", e)
            return@withContext emptyList()
        }
    }

    suspend fun getProjectDetails(projectIdOrSlug: String): ModrinthProjectDetails? = withContext(Dispatchers.IO) {
        try {
            val url = "$BASE_URL/project/$projectIdOrSlug"
            val req = MineServeHttpClient.newGetRequest(url)
            val details = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string() ?: return@withContext null
                val obj = json.parseToJsonElement(body).jsonObject

                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: projectIdOrSlug
                val slug = obj["slug"]?.jsonPrimitive?.contentOrNull ?: projectIdOrSlug
                val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: slug
                val desc = obj["description"]?.jsonPrimitive?.contentOrNull ?: ""
                val fullBody = obj["body"]?.jsonPrimitive?.contentOrNull ?: ""
                val iconUrl = obj["icon_url"]?.jsonPrimitive?.contentOrNull?.takeIf { u -> u.isNotBlank() }
                val downloads = obj["downloads"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
                val followers = obj["followers"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0
                val categories = obj["categories"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
                val loaders = obj["loaders"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
                val gameVersions = obj["game_versions"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
                val sourceUrl = obj["source_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val wikiUrl = obj["wiki_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                val issuesUrl = obj["issues_url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }

                ModrinthProjectDetails(
                    id = id,
                    slug = slug,
                    title = title,
                    description = desc,
                    body = fullBody,
                    iconUrl = iconUrl,
                    downloads = downloads,
                    followers = followers,
                    categories = categories,
                    loaders = loaders,
                    gameVersions = gameVersions,
                    sourceUrl = sourceUrl,
                    wikiUrl = wikiUrl,
                    issuesUrl = issuesUrl
                )
            }
            return@withContext details
        } catch (e: Exception) {
            Log.e(TAG, "Failed getting details for $projectIdOrSlug", e)
            null
        }
    }

    suspend fun resolveDownloadUrl(
        projectIdOrSlug: String,
        isMod: Boolean,
        loaderFilter: String? = null,
        gameVersion: String? = null
    ): Pair<String, String>? = withContext(Dispatchers.IO) {
        // Returns Pair(fileName, downloadUrl)
        try {
            val url = "$BASE_URL/project/$projectIdOrSlug/version"
            val req = MineServeHttpClient.newGetRequest(url)
            val versionsArray = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string() ?: return@withContext null
                json.parseToJsonElement(body).jsonArray
            }

            val versionList = versionsArray.mapNotNull { vItem ->
                val vObj = vItem.jsonObject
                val vId = vObj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val vName = vObj["name"]?.jsonPrimitive?.content ?: ""
                val vNum = vObj["version_number"]?.jsonPrimitive?.content ?: ""
                val loaders = vObj["loaders"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
                val gVers = vObj["game_versions"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
                val files = vObj["files"]?.jsonArray?.mapNotNull { fItem ->
                    val fObj = fItem.jsonObject
                    val fUrl = fObj["url"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val fName = fObj["filename"]?.jsonPrimitive?.content ?: "plugin.jar"
                    val isPrimary = fObj["primary"]?.jsonPrimitive?.content == "true"
                    val fSize = fObj["size"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                    ModrinthVersionFile(fUrl, fName, isPrimary, fSize)
                } ?: emptyList()

                ModrinthVersionInfo(vId, vName, vNum, gVers, loaders, files)
            }

            if (versionList.isEmpty()) return@withContext null

            val matchedVersion = selectBestVersion(versionList, loaderFilter, gameVersion)

            val file = matchedVersion?.files?.firstOrNull { it.primary } ?: matchedVersion?.files?.firstOrNull()
            if (file != null) {
                return@withContext Pair(file.fileName, file.url)
            }
            null
        } catch (e: Exception) {
            Log.e(TAG, "Failed resolving download for $projectIdOrSlug", e)
            null
        }
    }
}
