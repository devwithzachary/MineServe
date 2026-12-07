package com.devwithzachary.mineserve.util

import com.devwithzachary.mineserve.model.ServerType
import java.io.File
import java.util.zip.ZipFile
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

enum class ContentUploadSeverity {
    OK,
    WARNING,
    ERROR
}

enum class DetectedContentKind(val label: String) {
    BUKKIT_PAPER_PLUGIN("Bukkit / Paper Plugin"),
    FOLIA_PLUGIN("Folia Plugin"),
    VELOCITY_PLUGIN("Velocity Plugin"),
    BUNGEECORD_PLUGIN("BungeeCord Plugin"),
    FABRIC_MOD("Fabric / Quilt Mod"),
    FORGE_MOD("Forge Mod"),
    NEOFORGE_MOD("NeoForge Mod"),
    MODRINTH_MODPACK("Modrinth Modpack (.mrpack)"),
    RESOURCE_OR_SHADER_PACK("Client Resource / Shader Pack"),
    BEDROCK_ADDON_PACK("Bedrock Pack (.mcpack / .mcaddon)"),
    DATAPACK("Minecraft Datapack"),
    UNKNOWN_ARCHIVE("Unknown Archive")
}

data class ContentValidationIssue(
    val code: String,
    val severity: ContentUploadSeverity,
    val title: String,
    val message: String
)

data class ContentValidationResult(
    val fileName: String,
    val detectedKinds: List<DetectedContentKind>,
    val detectedModpackLoader: String? = null,
    val detectedMinecraftVersion: String? = null,
    val issues: List<ContentValidationIssue>,
    val allowOverride: Boolean = true
) {
    val hasBlockingError: Boolean get() = issues.any { it.severity == ContentUploadSeverity.ERROR }
    val hasWarning: Boolean get() = issues.any { it.severity == ContentUploadSeverity.WARNING }
    val hasIssues: Boolean get() = issues.isNotEmpty()
    val summaryMessage: String
        get() = issues.joinToString("\n\n") { "${it.title}: ${it.message}" }
}

object ContentUploadValidator {
    private val json = Json { ignoreUnknownKeys = true }
    private val foliaSupportedRegex = Regex("""^\s*folia-supported\s*:\s*true\b""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    private val apiVersionRegex = Regex("""^\s*api-version\s*:""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
    private val neoforgeModIdRegex = Regex("""modId\s*=\s*"neoforge"""", RegexOption.IGNORE_CASE)
    private val forgeModIdRegex = Regex("""modId\s*=\s*"forge"""", RegexOption.IGNORE_CASE)

    fun validatePluginOrModUpload(
        file: File,
        originalFileName: String,
        serverType: ServerType,
        serverVersion: String = ""
    ): ContentValidationResult {
        val cleanName = originalFileName.ifBlank { file.name }
        if (!serverType.supportsPlugins && !serverType.supportsMods) {
            return ContentValidationResult(
                fileName = cleanName,
                detectedKinds = emptyList(),
                issues = listOf(
                    ContentValidationIssue(
                        code = "UNSUPPORTED_SERVER",
                        severity = ContentUploadSeverity.ERROR,
                        title = "Unsupported Server Software",
                        message = "${serverType.displayName} does not load external plugins or mods."
                    )
                ),
                allowOverride = false
            )
        }

        val issues = mutableListOf<ContentValidationIssue>()
        val detectedKinds = linkedSetOf<DetectedContentKind>()

        val opened = runCatching {
            ZipFile(file).use { zip ->
                val entries = zip.entries().asSequence().map { it.name.replace('\\', '/') }.toList()
                val lowerEntries = entries.associateBy { it.lowercase() }

                fun readEntryText(name: String): String? {
                    val actual = lowerEntries[name.lowercase()] ?: return null
                    val entry = zip.getEntry(actual) ?: return null
                    return runCatching { zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).readText() }.getOrNull()
                }

                if ("modrinth.index.json" in lowerEntries) {
                    detectedKinds.add(DetectedContentKind.MODRINTH_MODPACK)
                    issues.add(
                        ContentValidationIssue(
                            code = "MODPACK_IN_JAR_UPLOAD",
                            severity = ContentUploadSeverity.ERROR,
                            title = "Modpack Uploaded as Plugin/Mod",
                            message = "'$cleanName' is a Modrinth modpack archive. Use the Import .mrpack button instead."
                        )
                    )
                    return@use
                }

                val paperYml = readEntryText("paper-plugin.yml")
                val pluginYml = readEntryText("plugin.yml")
                if (paperYml != null || pluginYml != null) {
                    detectedKinds.add(DetectedContentKind.BUKKIT_PAPER_PLUGIN)
                    val isFolia = (paperYml != null && foliaSupportedRegex.containsMatchIn(paperYml)) ||
                        (pluginYml != null && foliaSupportedRegex.containsMatchIn(pluginYml))
                    if (isFolia) {
                        detectedKinds.add(DetectedContentKind.FOLIA_PLUGIN)
                    }
                }
                if ("velocity-plugin.json" in lowerEntries) {
                    detectedKinds.add(DetectedContentKind.VELOCITY_PLUGIN)
                }
                if ("bungee.yml" in lowerEntries) {
                    detectedKinds.add(DetectedContentKind.BUNGEECORD_PLUGIN)
                }
                if ("fabric.mod.json" in lowerEntries || "quilt.mod.json" in lowerEntries) {
                    detectedKinds.add(DetectedContentKind.FABRIC_MOD)
                }
                if ("meta-inf/neoforge.mods.toml" in lowerEntries) {
                    detectedKinds.add(DetectedContentKind.NEOFORGE_MOD)
                }
                val modsToml = readEntryText("META-INF/mods.toml")
                if (modsToml != null) {
                    val declaresNeo = neoforgeModIdRegex.containsMatchIn(modsToml)
                    val declaresForge = forgeModIdRegex.containsMatchIn(modsToml)
                    if (declaresNeo) detectedKinds.add(DetectedContentKind.NEOFORGE_MOD)
                    if (declaresForge || !declaresNeo) detectedKinds.add(DetectedContentKind.FORGE_MOD)
                } else if ("mcmod.info" in lowerEntries) {
                    detectedKinds.add(DetectedContentKind.FORGE_MOD)
                }

                val hasLoaderDescriptors = detectedKinds.isNotEmpty()
                if (!hasLoaderDescriptors) {
                    val bedrockManifest = readEntryText("manifest.json")
                    val looksLikeBedrockPack = cleanName.endsWith(".mcpack", ignoreCase = true) ||
                        cleanName.endsWith(".mcaddon", ignoreCase = true) ||
                        (bedrockManifest != null && bedrockManifest.contains("\"format_version\"") && bedrockManifest.contains("\"header\""))
                    if (looksLikeBedrockPack) {
                        detectedKinds.add(DetectedContentKind.BEDROCK_ADDON_PACK)
                        issues.add(
                            ContentValidationIssue(
                                code = "BEDROCK_PACK_ON_JAVA",
                                severity = ContentUploadSeverity.ERROR,
                                title = "Bedrock Add-On Pack",
                                message = "'$cleanName' is a Minecraft Bedrock pack and cannot be loaded as a Java server plugin or mod."
                            )
                        )
                        return@use
                    }

                    val hasPackMcmeta = "pack.mcmeta" in lowerEntries
                    val hasShadersProps = "shaders/shaders.properties" in lowerEntries
                    val hasAssetsOrShaders = entries.any { it.startsWith("assets/", ignoreCase = true) || it.startsWith("shaders/", ignoreCase = true) }
                    val hasData = entries.any { it.startsWith("data/", ignoreCase = true) }

                    when {
                        hasShadersProps || (hasPackMcmeta && hasAssetsOrShaders && !hasData) -> {
                            detectedKinds.add(DetectedContentKind.RESOURCE_OR_SHADER_PACK)
                            issues.add(
                                ContentValidationIssue(
                                    code = "CLIENT_ONLY_PACK",
                                    severity = ContentUploadSeverity.ERROR,
                                    title = "Client Resource or Shader Pack",
                                    message = "'$cleanName' is a client-side resource or shader pack, not a server plugin or mod."
                                )
                            )
                            return@use
                        }
                        hasPackMcmeta && hasData -> {
                            detectedKinds.add(DetectedContentKind.DATAPACK)
                            issues.add(
                                ContentValidationIssue(
                                    code = "DATAPACK_WRONG_FOLDER",
                                    severity = ContentUploadSeverity.WARNING,
                                    title = "Datapack Uploaded to Plugins/Mods",
                                    message = "'$cleanName' looks like a Minecraft datapack. Datapacks belong in world/datapacks/ instead of plugins/ or mods/."
                                )
                            )
                            return@use
                        }
                        else -> {
                            detectedKinds.add(DetectedContentKind.UNKNOWN_ARCHIVE)
                            issues.add(
                                ContentValidationIssue(
                                    code = "MISSING_DESCRIPTOR",
                                    severity = ContentUploadSeverity.WARNING,
                                    title = "No Plugin or Mod Descriptor Found",
                                    message = "'$cleanName' does not contain plugin.yml, fabric.mod.json, mods.toml, or proxy descriptors. It may not load on ${serverType.displayName}."
                                )
                            )
                        }
                    }
                } else {
                    checkLoaderCompatibility(cleanName, serverType, detectedKinds, pluginYml, paperYml, issues)
                }
            }
        }

        if (opened.isFailure) {
            return ContentValidationResult(
                fileName = cleanName,
                detectedKinds = emptyList(),
                issues = listOf(
                    ContentValidationIssue(
                        code = "INVALID_ARCHIVE",
                        severity = ContentUploadSeverity.ERROR,
                        title = "Invalid or Corrupt Archive",
                        message = "'$cleanName' is not a valid JAR/ZIP archive."
                    )
                ),
                allowOverride = false
            )
        }

        val clientOnlyReason = ServerModFilter.detectClientOnlyReason(file, cleanName)
        if (clientOnlyReason != null) {
            issues.add(
                ContentValidationIssue(
                    code = "CLIENT_ONLY_MOD",
                    severity = ContentUploadSeverity.WARNING,
                    title = "Client-Side Mod Detected",
                    message = "'$cleanName' appears to be client-only ($clientOnlyReason) and will crash or be auto-disabled on a dedicated server."
                )
            )
        }

        return ContentValidationResult(
            fileName = cleanName,
            detectedKinds = detectedKinds.toList(),
            detectedMinecraftVersion = serverVersion.takeIf { it.isNotBlank() },
            issues = issues
        )
    }

    fun validateModpackUpload(
        file: File,
        originalFileName: String,
        serverType: ServerType,
        serverVersion: String = ""
    ): ContentValidationResult {
        val cleanName = originalFileName.ifBlank { file.name }
        if (!serverType.supportsPlugins && !serverType.supportsMods) {
            return ContentValidationResult(
                fileName = cleanName,
                detectedKinds = emptyList(),
                issues = listOf(
                    ContentValidationIssue(
                        code = "UNSUPPORTED_SERVER",
                        severity = ContentUploadSeverity.ERROR,
                        title = "Unsupported Server Software",
                        message = "${serverType.displayName} does not support modpacks."
                    )
                ),
                allowOverride = false
            )
        }

        val parsed = runCatching {
            ZipFile(file).use { zip ->
                val indexEntry = zip.getEntry("modrinth.index.json")
                    ?: return@use null
                val raw = zip.getInputStream(indexEntry).bufferedReader(Charsets.UTF_8).readText()
                val obj = json.parseToJsonElement(raw).jsonObject
                val deps = obj["dependencies"]?.jsonObject
                    ?.mapValues { it.value.jsonPrimitive.content }
                    ?: emptyMap()
                val files = obj["files"]?.jsonArray ?: emptyList()
                val serverCompatCount = files.count { el ->
                    val env = el.jsonObject["env"]?.jsonObject?.get("server")?.jsonPrimitive?.content
                    !env.equals("unsupported", ignoreCase = true)
                }
                Triple(deps, serverCompatCount, files.size)
            }
        }

        if (parsed.isFailure || parsed.getOrNull() == null) {
            return ContentValidationResult(
                fileName = cleanName,
                detectedKinds = emptyList(),
                issues = listOf(
                    ContentValidationIssue(
                        code = "INVALID_MODPACK",
                        severity = ContentUploadSeverity.ERROR,
                        title = "Invalid Modpack Archive",
                        message = "'$cleanName' does not contain a valid modrinth.index.json manifest."
                    )
                ),
                allowOverride = false
            )
        }

        val (deps, serverCompatCount, totalCount) = parsed.getOrNull()!!
        return validateModpackMetadata(
            dependencies = deps,
            serverCompatibleFileCount = serverCompatCount,
            totalFileCount = totalCount,
            packName = cleanName,
            serverType = serverType,
            serverVersion = serverVersion
        )
    }

    fun validateModpackMetadata(
        dependencies: Map<String, String>,
        serverCompatibleFileCount: Int,
        totalFileCount: Int,
        packName: String,
        serverType: ServerType,
        serverVersion: String = ""
    ): ContentValidationResult {
        val issues = mutableListOf<ContentValidationIssue>()
        val targetMc = dependencies["minecraft"]
        val packLoader = when {
            dependencies.containsKey("fabric-loader") || dependencies.containsKey("quilt-loader") -> "fabric"
            dependencies.containsKey("neoforge") -> "neoforge"
            dependencies.containsKey("forge") -> "forge"
            else -> null
        }

        if (packLoader != null && serverType != ServerType.CUSTOM) {
            val expectedLoader = serverType.modrinthLoader
            if (expectedLoader != packLoader) {
                val packLabel = when (packLoader) {
                    "fabric" -> "Fabric"
                    "neoforge" -> "NeoForge"
                    "forge" -> "Forge"
                    else -> packLoader
                }
                issues.add(
                    ContentValidationIssue(
                        code = "LOADER_MISMATCH",
                        severity = ContentUploadSeverity.ERROR,
                        title = "Modpack Loader Mismatch",
                        message = "'$packName' targets $packLabel, which is incompatible with this ${serverType.displayName} server."
                    )
                )
            }
        }

        if (totalFileCount > 0 && serverCompatibleFileCount == 0) {
            issues.add(
                ContentValidationIssue(
                    code = "CLIENT_ONLY_MODPACK",
                    severity = ContentUploadSeverity.WARNING,
                    title = "Client-Only Modpack",
                    message = "All $totalFileCount files in '$packName' are marked unsupported on dedicated servers."
                )
            )
        }

        if (serverVersion.isNotBlank() && !targetMc.isNullOrBlank() && targetMc != serverVersion) {
            issues.add(
                ContentValidationIssue(
                    code = "VERSION_MISMATCH",
                    severity = ContentUploadSeverity.WARNING,
                    title = "Minecraft Version Mismatch",
                    message = "'$packName' targets Minecraft $targetMc, while this server is running $serverVersion."
                )
            )
        }

        return ContentValidationResult(
            fileName = packName,
            detectedKinds = listOf(DetectedContentKind.MODRINTH_MODPACK),
            detectedModpackLoader = packLoader,
            detectedMinecraftVersion = targetMc,
            issues = issues
        )
    }

    private fun checkLoaderCompatibility(
        cleanName: String,
        serverType: ServerType,
        detectedKinds: Set<DetectedContentKind>,
        pluginYml: String?,
        paperYml: String?,
        issues: MutableList<ContentValidationIssue>
    ) {
        val isCompatible = when (serverType) {
            ServerType.PAPER, ServerType.PURPUR, ServerType.BEDROCK_GEYSER ->
                DetectedContentKind.BUKKIT_PAPER_PLUGIN in detectedKinds || DetectedContentKind.FOLIA_PLUGIN in detectedKinds
            ServerType.FOLIA ->
                if (DetectedContentKind.FOLIA_PLUGIN in detectedKinds) {
                    true
                } else if (DetectedContentKind.BUKKIT_PAPER_PLUGIN in detectedKinds) {
                    issues.add(
                        ContentValidationIssue(
                            code = "FOLIA_UNDECLARED",
                            severity = ContentUploadSeverity.WARNING,
                            title = "Folia Support Not Declared",
                            message = "'$cleanName' is a Bukkit/Paper plugin without 'folia-supported: true'. Folia may refuse to load it."
                        )
                    )
                    true
                } else {
                    false
                }
            ServerType.VELOCITY -> DetectedContentKind.VELOCITY_PLUGIN in detectedKinds
            ServerType.BUNGEECORD -> {
                if (DetectedContentKind.BUNGEECORD_PLUGIN in detectedKinds) {
                    true
                } else if (DetectedContentKind.BUKKIT_PAPER_PLUGIN in detectedKinds) {
                    val looksBukkitOnly = (paperYml != null) || (pluginYml != null && apiVersionRegex.containsMatchIn(pluginYml))
                    !looksBukkitOnly
                } else {
                    false
                }
            }
            ServerType.FABRIC -> DetectedContentKind.FABRIC_MOD in detectedKinds
            ServerType.FORGE -> DetectedContentKind.FORGE_MOD in detectedKinds
            ServerType.NEOFORGE -> DetectedContentKind.NEOFORGE_MOD in detectedKinds
            ServerType.CUSTOM -> true
            ServerType.VANILLA, ServerType.BEDROCK_BDS -> false
        }

        if (!isCompatible) {
            val foundLabels = detectedKinds.joinToString(" / ") { it.label }
            issues.add(
                ContentValidationIssue(
                    code = "LOADER_MISMATCH",
                    severity = ContentUploadSeverity.ERROR,
                    title = "Wrong Server Software",
                    message = "'$cleanName' is built for $foundLabels and will not load on a ${serverType.displayName} server."
                )
            )
        }
    }
}
