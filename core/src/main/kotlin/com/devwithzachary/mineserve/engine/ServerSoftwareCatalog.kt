package com.devwithzachary.mineserve.engine

import com.devwithzachary.mineserve.api.BedrockApiClient
import com.devwithzachary.mineserve.api.BungeeCordApiClient
import com.devwithzachary.mineserve.api.FabricApiClient
import com.devwithzachary.mineserve.api.ForgeApiClient
import com.devwithzachary.mineserve.api.MojangApiClient
import com.devwithzachary.mineserve.api.NeoForgeApiClient
import com.devwithzachary.mineserve.api.PaperApiClient
import com.devwithzachary.mineserve.api.PurpurApiClient
import com.devwithzachary.mineserve.model.ServerType

/**
 * Shared server software version and latest-build lookup across all supported engines.
 */
object ServerSoftwareCatalog {

    private val paperApi = PaperApiClient()
    private val purpurApi = PurpurApiClient()
    private val mojangApi = MojangApiClient()
    private val fabricApi = FabricApiClient()
    private val forgeApi = ForgeApiClient()
    private val neoForgeApi = NeoForgeApiClient()
    private val bungeeApi = BungeeCordApiClient()
    private val bedrockApi = BedrockApiClient()

    suspend fun fetchAvailableVersions(
        type: ServerType,
        bedrockDownloadType: String = "serverBedrockLinux"
    ): List<String> {
        return when (type) {
            ServerType.PAPER, ServerType.BEDROCK_GEYSER -> paperApi.getProjectVersions("paper")
            ServerType.FOLIA -> paperApi.getProjectVersions("folia")
            ServerType.VELOCITY -> paperApi.getProjectVersions("velocity")
            ServerType.PURPUR -> purpurApi.getVersions()
            ServerType.VANILLA -> mojangApi.getReleaseVersions()
            ServerType.FABRIC -> fabricApi.getGameVersions()
            ServerType.FORGE -> forgeApi.getVersions()
            ServerType.NEOFORGE -> neoForgeApi.getVersions()
            ServerType.BUNGEECORD -> bungeeApi.getVersions()
            ServerType.BEDROCK_BDS -> bedrockApi.getBdsVersions(bedrockDownloadType)
            ServerType.CUSTOM -> emptyList()
        }
    }

    suspend fun resolveLatestBuild(
        type: ServerType,
        version: String,
        bedrockDownloadType: String = "serverBedrockLinux"
    ): Pair<String, String>? {
        return when (type) {
            ServerType.PAPER, ServerType.BEDROCK_GEYSER -> paperApi.getLatestBuildInfo("paper", version)
            ServerType.FOLIA -> paperApi.getLatestBuildInfo("folia", version)
            ServerType.VELOCITY -> paperApi.getLatestBuildInfo("velocity", version)
            ServerType.PURPUR -> purpurApi.getLatestBuildInfo(version)
            ServerType.VANILLA -> mojangApi.getServerJarDownloadUrl(version)?.let { "Release" to it }
            ServerType.FABRIC -> {
                val loader = fabricApi.getLatestLoaderVersion()
                val url = fabricApi.getFabricServerJarUrl(version)
                "Loader $loader" to url
            }
            ServerType.FORGE -> {
                val url = forgeApi.getDownloadUrl(version) ?: return null
                val build = forgeApi.getPromoVersion(version) ?: "Latest"
                "Forge $build" to url
            }
            ServerType.NEOFORGE -> "Installer" to neoForgeApi.getDownloadUrl(version)
            ServerType.BUNGEECORD -> bungeeApi.getLatestBuildInfo()
            ServerType.BEDROCK_BDS -> bedrockApi.getLatestBdsBuild(bedrockDownloadType)
            ServerType.CUSTOM -> null
        }
    }
}
