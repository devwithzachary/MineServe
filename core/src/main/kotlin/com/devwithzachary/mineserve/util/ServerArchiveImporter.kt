package com.devwithzachary.mineserve.util

import com.devwithzachary.mineserve.model.ServerType
import java.io.File

data class ImportedServerInfo(
    val jarFileName: String,
    val extractedCount: Int,
    val detectedType: ServerType? = null
)

/**
 * Shared full-server `.zip` importer for Desktop and WebUI.
 * Extracts into an isolated staging directory so pre-created placeholder files
 * never block wrapper-folder unwrapping, validates that a runnable server exists,
 * and returns clear guidance when a user imports a world save or resource pack.
 */
object ServerArchiveImporter {

    private val STANDARD_SERVER_SUBDIRS = setOf(
        "world", "world_nether", "world_the_end", "mods", "plugins",
        "libraries", "config", "logs", "versions", "worlds",
        "behavior_packs", "resource_packs"
    )

    private val PREFERRED_JAR_PREFIXES = listOf(
        "fabric-server-launch",
        "paper",
        "purpur",
        "folia",
        "velocity",
        "bungeecord",
        "waterfall",
        "forge",
        "neoforge",
        "minecraft_server"
    )

    fun importServerZip(
        zipFile: File,
        targetServerDir: File,
        requestedType: ServerType,
        bedrockBinaryName: String
    ): Result<ImportedServerInfo> {
        val parent = targetServerDir.parentFile ?: targetServerDir
        val staging = File(parent, ".import_stage_${System.currentTimeMillis()}_${zipFile.name.hashCode()}").apply {
            mkdirs()
        }
        return try {
            val extractRes = FileStorageUtils.extractZipSafe(zipFile, staging, deleteZipAfter = false)
            if (extractRes.isFailure) {
                return Result.failure(
                    extractRes.exceptionOrNull() ?: IllegalArgumentException("Unable to extract zip archive.")
                )
            }
            val extractedCount = extractRes.getOrDefault(0)
            val contentRoot = unwrapSingleWrapperDirs(staging)

            val (detectedJar, detectedType) = validateAndDetectServer(
                contentRoot = contentRoot,
                requestedType = requestedType,
                bedrockBinaryName = bedrockBinaryName
            ).getOrElse { err ->
                return Result.failure(err)
            }

            targetServerDir.mkdirs()
            copyContentsOverwrite(contentRoot, targetServerDir)
            File(targetServerDir, "eula.txt").writeText("eula=true\n")

            Result.success(
                ImportedServerInfo(
                    jarFileName = detectedJar,
                    extractedCount = extractedCount,
                    detectedType = detectedType
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            staging.deleteRecursively()
        }
    }

    private fun unwrapSingleWrapperDirs(root: File): File {
        var current = root
        repeat(3) {
            val visible = current.listFiles()?.filter { entry ->
                val name = entry.name
                name != "__MACOSX" && !name.startsWith("._") && name != ".DS_Store"
            } ?: return current
            if (visible.size != 1) return current
            val only = visible.first()
            if (!only.isDirectory) return current
            if (STANDARD_SERVER_SUBDIRS.contains(only.name.lowercase())) return current
            current = only
        }
        return current
    }

    private fun validateAndDetectServer(
        contentRoot: File,
        requestedType: ServerType,
        bedrockBinaryName: String
    ): Result<Pair<String, ServerType?>> {
        if (requestedType == ServerType.BEDROCK_BDS) {
            val hasBds = File(contentRoot, "bedrock_server.exe").isFile ||
                File(contentRoot, "bedrock_server").isFile
            if (!hasBds) {
                detectNonServerReason(contentRoot)?.let { return Result.failure(IllegalArgumentException(it)) }
                return Result.failure(
                    IllegalArgumentException(
                        "No $bedrockBinaryName binary was found in this .zip archive."
                    )
                )
            }
            val resolved = if (File(contentRoot, bedrockBinaryName).isFile) bedrockBinaryName else "bedrock_server"
            return Result.success(resolved to null)
        }

        val allJars = contentRoot.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".jar", ignoreCase = true) }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
        val nonInstallerJars = allJars.filterNot { it.name.contains("installer", ignoreCase = true) }
        val candidateJars = nonInstallerJars.ifEmpty { allJars }

        val librariesDir = File(contentRoot, "libraries")
        val hasNeoForgeArgs = hasModLoaderArgs(File(librariesDir, "net/neoforged"))
        val hasForgeArgs = hasModLoaderArgs(File(librariesDir, "net/minecraftforge"))
        val hasAnyArgs = hasNeoForgeArgs || hasForgeArgs || hasModLoaderArgs(librariesDir)

        if (candidateJars.isEmpty() && !hasAnyArgs) {
            val reason = detectNonServerReason(contentRoot)
                ?: "No server .jar or Forge/NeoForge launch files were found in this .zip archive. Make sure you selected a full server archive (not a world save or mod file)."
            return Result.failure(IllegalArgumentException(reason))
        }

        val preferredJar = pickPreferredJar(candidateJars)
        val detectedType = when {
            hasNeoForgeArgs -> ServerType.NEOFORGE
            hasForgeArgs -> ServerType.FORGE
            preferredJar?.name?.startsWith("fabric-server-launch", ignoreCase = true) == true -> ServerType.FABRIC
            else -> null
        }
        val jarName = preferredJar?.name ?: "server.jar"
        return Result.success(jarName to detectedType)
    }

    private fun pickPreferredJar(jars: List<File>): File? {
        if (jars.isEmpty()) return null
        jars.firstOrNull { it.name.equals("server.jar", ignoreCase = true) }?.let { return it }
        for (prefix in PREFERRED_JAR_PREFIXES) {
            jars.firstOrNull { it.name.lowercase().startsWith(prefix) }?.let { return it }
        }
        return jars.first()
    }

    private fun hasModLoaderArgs(dir: File): Boolean {
        if (!dir.exists() || !dir.isDirectory) return false
        return dir.walkTopDown().any { it.isFile && (it.name == "win_args.txt" || it.name == "unix_args.txt") }
    }

    private fun detectNonServerReason(contentRoot: File): String? {
        val hasDirectWorld = File(contentRoot, "level.dat").isFile || File(contentRoot, "region").isDirectory
        val hasChildWorld = contentRoot.listFiles()?.any { child ->
            child.isDirectory && (File(child, "level.dat").isFile || File(child, "region").isDirectory)
        } == true
        if (hasDirectWorld || hasChildWorld) {
            return "This .zip is a Minecraft World save, not a full server. Create a server first, then import this file in World & Map -> Import World."
        }
        if (File(contentRoot, "pack.mcmeta").isFile) {
            return "This .zip is a Resource Pack or Data Pack (pack.mcmeta), not a server. Add it to your Minecraft client or set resource-pack in server.properties."
        }
        return null
    }

    private fun copyContentsOverwrite(srcDir: File, dstDir: File) {
        val entries = srcDir.listFiles() ?: return
        for (entry in entries) {
            val target = File(dstDir, entry.name)
            if (entry.isDirectory) {
                target.mkdirs()
                copyContentsOverwrite(entry, target)
            } else {
                target.parentFile?.mkdirs()
                entry.copyTo(target, overwrite = true)
            }
        }
    }
}
