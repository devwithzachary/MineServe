package com.devwithzachary.mineserve.net.http

import com.devwithzachary.mineserve.api.UpdateCheckResult
import com.devwithzachary.mineserve.model.ChangelogPlatform
import com.devwithzachary.mineserve.model.ConsoleMacro
import com.devwithzachary.mineserve.model.MineServeAboutData
import com.devwithzachary.mineserve.model.MineServeWhatsNewCatalog
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.net.PortConflictCheckResult
import com.devwithzachary.mineserve.util.ContentValidationResult
import com.devwithzachary.mineserve.util.QrCodeUtils
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class WebSharePublicInfo(
    val available: Boolean,
    val status: String,
    val method: String,
    val host: String = "",
    val port: Int = 0,
    val address: String = "",
    val panelUrl: String = "",
    val claimUrl: String = "",
    val message: String = "",
    val bedrockPort: Int = 0,
    val bedrockAvailable: Boolean = true
)

/**
 * Shared JSON payload builders and parsers for the embedded Web Admin API
 * across Android (`WebAdminServer`) and Desktop (`DesktopWebServer`).
 */
object WebAdminPayloadBuilders {

    fun buildAboutJson(
        platform: ChangelogPlatform,
        versionName: String,
        versionCode: Int,
        isPlayStore: Boolean
    ): String {
        val links = buildJsonObject {
            put("website", MineServeAboutData.WEBSITE_URL)
            put("githubRepo", MineServeAboutData.GITHUB_REPO_URL)
            put("githubIssues", MineServeAboutData.GITHUB_ISSUES_URL)
            put("discord", MineServeAboutData.DISCORD_URL)
            put("privacy", MineServeAboutData.PRIVACY_URL)
            put("license", MineServeAboutData.LICENSE_NAME)
            if (!isPlayStore) {
                put("githubReleases", MineServeAboutData.GITHUB_RELEASES_URL)
                put("patreon", MineServeAboutData.PATREON_URL)
                put("buyMeACoffee", MineServeAboutData.BUYMEACOFFEE_URL)
            }
        }
        val supporters = buildJsonArray {
            if (!isPlayStore) {
                MineServeAboutData.SUPPORTERS.forEach { supporter ->
                    add(
                        buildJsonObject {
                            put("name", supporter.name)
                            put("tier", supporter.tier)
                        }
                    )
                }
            }
        }
        val credits = buildJsonArray {
            MineServeAboutData.getCreditsForPlatform(platform).forEach { credit ->
                add(
                    buildJsonObject {
                        put("name", credit.name)
                        put("category", credit.category.name)
                        put("categoryLabel", credit.category.label)
                        put("description", credit.description)
                        put("url", credit.url)
                        put("license", credit.license)
                        put("tag", credit.tag)
                    }
                )
            }
        }
        val changelog = buildJsonArray {
            MineServeAboutData.getChangelogForPlatform(platform).forEach { entry ->
                add(
                    buildJsonObject {
                        put("version", entry.version)
                        put("date", entry.date)
                        put("initialExpanded", entry.initialExpanded)
                        put(
                            "highlights",
                            buildJsonArray {
                                entry.highlights.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
                            }
                        )
                    }
                )
            }
        }
        return buildJsonObject {
            put("version", versionName)
            put("versionCode", versionCode)
            put("platform", platform.name.lowercase())
            put("isPlayStore", isPlayStore)
            put("links", links)
            put("supporters", supporters)
            put("credits", credits)
            put("changelog", changelog)
        }.toString()
    }

    fun buildWhatsNewJson(
        platform: ChangelogPlatform,
        showOnUpdateEnabled: Boolean,
        lastSeenVersion: String,
        shouldAutoShow: Boolean
    ): String {
        val release = MineServeWhatsNewCatalog.getForPlatform(platform)
        val features = buildJsonArray {
            release.features.forEach { feature ->
                add(
                    buildJsonObject {
                        put("badge", feature.badge)
                        put("title", feature.title)
                        put("summary", feature.summary)
                        put(
                            "stepsToFind",
                            buildJsonArray {
                                feature.stepsToFind.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) }
                            }
                        )
                        put("iconKey", feature.iconKey)
                    }
                )
            }
        }
        return buildJsonObject {
            put("majorVersion", release.majorVersion)
            put("displayVersion", release.displayVersion)
            put("headline", release.headline)
            put("subtitle", release.subtitle)
            put("features", features)
            put("showOnUpdateEnabled", showOnUpdateEnabled)
            put("lastSeenVersion", lastSeenVersion)
            put("shouldAutoShow", shouldAutoShow)
        }.toString()
    }

    fun buildPlayStoreManagedUpdateJson(currentVersion: String): String = buildJsonObject {
        put("status", "MANAGED_BY_PLAY_STORE")
        put("currentVersion", currentVersion)
        put("message", "App updates are managed via Google Play Store.")
    }.toString()

    fun buildUpdateCheckJson(result: UpdateCheckResult, currentVersion: String): String = when (result) {
        is UpdateCheckResult.UpToDate -> buildJsonObject {
            put("status", "UP_TO_DATE")
            put("currentVersion", currentVersion)
            put("latestTag", result.latestTag.ifBlank { "v$currentVersion" })
            put("htmlUrl", MineServeAboutData.GITHUB_RELEASES_URL)
        }
        is UpdateCheckResult.UpdateAvailable -> buildJsonObject {
            put("status", "UPDATE_AVAILABLE")
            put("currentVersion", currentVersion)
            put("latestTag", result.release.tagName)
            put("releaseName", result.release.name)
            put("releaseNotes", result.release.body)
            put("htmlUrl", result.release.htmlUrl)
            put("publishedAt", result.release.publishedAt)
        }
        is UpdateCheckResult.Error -> buildJsonObject {
            put("status", "ERROR")
            put("currentVersion", currentVersion)
            put("error", result.message)
            put("htmlUrl", MineServeAboutData.GITHUB_RELEASES_URL)
        }
    }.toString()

    fun parseConsoleMacrosJson(body: String, maxCount: Int = 40): List<ConsoleMacro> {
        val root = runCatching {
            if (body.isBlank()) return emptyList()
            Json.parseToJsonElement(body).jsonObject
        }.getOrNull() ?: return emptyList()
        val array = root["macros"] as? JsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            val label = obj["label"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val command = obj["command"]?.jsonPrimitive?.contentOrNull?.trimStart().orEmpty()
            if (label.isBlank() || command.isBlank()) return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                .ifBlank { UUID.randomUUID().toString().take(8) }
            val autoExecute = obj["autoExecute"]?.jsonPrimitive?.booleanOrNull ?: true
            ConsoleMacro(
                id = id,
                label = label,
                command = command,
                autoExecute = autoExecute
            )
        }.take(maxCount)
    }

    fun buildConsoleMacrosJson(macros: List<ConsoleMacro>): String = buildJsonObject {
        put(
            "macros",
            buildJsonArray {
                macros.forEach { macro ->
                    add(
                        buildJsonObject {
                            put("id", macro.id)
                            put("label", macro.label)
                            put("command", macro.command)
                            put("autoExecute", macro.autoExecute)
                        }
                    )
                }
            }
        )
    }.toString()

    fun buildServerShareJson(
        server: MinecraftServer,
        localIp: String,
        publicInfo: WebSharePublicInfo,
        localBedrockPort: Int = when (server.type) {
            ServerType.BEDROCK_BDS -> server.port
            ServerType.BEDROCK_GEYSER -> 19132
            else -> 0
        }
    ): String {
        val lanAvailable = localIp.isNotBlank()
        val isCrossPlay = server.type == ServerType.BEDROCK_GEYSER
        val isBedrockOnly = server.type == ServerType.BEDROCK_BDS
        val supportsBedrock = isBedrockOnly || isCrossPlay || localBedrockPort > 0
        val lanBedrockAvailable = lanAvailable && supportsBedrock && localBedrockPort > 0
        val effectiveLanBedrockPort = if (lanBedrockAvailable) localBedrockPort else 0
        val lanAddress = if (lanAvailable) "$localIp:${server.port}" else ""
        val lanBedrockLink = if (lanBedrockAvailable) {
            QrCodeUtils.buildBedrockDeepLink(server.name, localIp, effectiveLanBedrockPort)
        } else {
            ""
        }
        val lanInvite = if (lanAvailable) {
            QrCodeUtils.buildInviteText(
                serverName = server.name,
                serverType = server.type.displayName,
                version = server.version,
                host = localIp,
                port = server.port,
                isPublic = false,
                displayAddress = lanAddress,
                bedrockPort = effectiveLanBedrockPort,
                includeJava = !isBedrockOnly,
                includeBedrock = lanBedrockAvailable
            )
        } else {
            ""
        }
        val lanJson = buildJsonObject {
            put("available", lanAvailable)
            put("host", localIp)
            put("port", if (lanAvailable) server.port else 0)
            put("javaPort", if (lanAvailable && !isBedrockOnly) server.port else 0)
            put("bedrockPort", effectiveLanBedrockPort)
            put("bedrockAvailable", lanBedrockAvailable)
            put("address", lanAddress)
            put("bedrockLink", lanBedrockLink)
            put("inviteText", lanInvite)
            put("qrSvg", if (lanBedrockLink.isNotBlank()) QrCodeUtils.generateSvg(lanBedrockLink) else "")
        }

        val effectivePublicBedrockPort = when {
            !supportsBedrock || !publicInfo.available || !publicInfo.bedrockAvailable -> 0
            publicInfo.bedrockPort > 0 -> publicInfo.bedrockPort
            else -> publicInfo.port
        }
        val pubBedrockAvailable = supportsBedrock &&
            publicInfo.available &&
            publicInfo.bedrockAvailable &&
            effectivePublicBedrockPort > 0
        val publicBedrockLink = if (pubBedrockAvailable && publicInfo.host.isNotBlank()) {
            QrCodeUtils.buildBedrockDeepLink(server.name, publicInfo.host, effectivePublicBedrockPort)
        } else {
            ""
        }
        val publicInvite = if (publicInfo.available && publicInfo.host.isNotBlank() && publicInfo.port > 0) {
            QrCodeUtils.buildInviteText(
                serverName = server.name,
                serverType = server.type.displayName,
                version = server.version,
                host = publicInfo.host,
                port = publicInfo.port,
                isPublic = true,
                methodLabel = publicInfo.method,
                displayAddress = publicInfo.address.ifBlank { "${publicInfo.host}:${publicInfo.port}" },
                bedrockPort = if (effectivePublicBedrockPort > 0) effectivePublicBedrockPort else publicInfo.port,
                includeJava = !isBedrockOnly,
                includeBedrock = pubBedrockAvailable
            )
        } else {
            ""
        }
        val publicJson = buildJsonObject {
            put("available", publicInfo.available)
            put("status", publicInfo.status)
            put("method", publicInfo.method)
            put("host", publicInfo.host)
            put("port", publicInfo.port)
            put("javaPort", if (!isBedrockOnly) publicInfo.port else 0)
            put("bedrockPort", effectivePublicBedrockPort)
            put("bedrockAvailable", pubBedrockAvailable)
            put("address", publicInfo.address)
            put("panelUrl", publicInfo.panelUrl)
            put("claimUrl", publicInfo.claimUrl)
            put("message", publicInfo.message)
            put("bedrockLink", publicBedrockLink)
            put("inviteText", publicInvite)
            put("qrSvg", if (publicBedrockLink.isNotBlank()) QrCodeUtils.generateSvg(publicBedrockLink) else "")
        }

        return buildJsonObject {
            put("serverName", server.name)
            put("serverType", server.type.displayName)
            put("version", server.version)
            put("port", server.port)
            put("isCrossPlay", isCrossPlay)
            put("isBedrockOnly", isBedrockOnly)
            put("supportsBedrock", supportsBedrock)
            put("lan", lanJson)
            put("public", publicJson)
        }.toString()
    }

    fun buildPortConflictJson(result: PortConflictCheckResult): String {
        return buildJsonObject {
            put("error", result.message)
            put("portConflict", true)
            put("serverId", result.serverId)
            put("serverName", result.serverName)
            put("port", result.port)
            put("protocol", result.protocolLabel)
            put("kind", result.kind.name)
            put("conflictingServerName", result.conflictingServerName ?: "")
            put("conflictingServerStatus", result.conflictingServerStatus?.name ?: "")
            put("suggestedPort", result.suggestedPort)
        }.toString()
    }

    fun buildContentValidationJson(result: ContentValidationResult): String {
        return buildJsonObject {
            put("error", result.summaryMessage)
            put("validationWarning", true)
            put("hasBlockingError", result.hasBlockingError)
            put("allowOverride", result.allowOverride)
            put("fileName", result.fileName)
            put(
                "detectedKinds",
                buildJsonArray {
                    result.detectedKinds.forEach { add(kotlinx.serialization.json.JsonPrimitive(it.label)) }
                }
            )
            put(
                "issues",
                buildJsonArray {
                    result.issues.forEach { issue ->
                        add(
                            buildJsonObject {
                                put("code", issue.code)
                                put("severity", issue.severity.name)
                                put("title", issue.title)
                                put("message", issue.message)
                            }
                        )
                    }
                }
            )
        }.toString()
    }
}
