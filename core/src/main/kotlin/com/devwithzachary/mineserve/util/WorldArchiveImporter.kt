package com.devwithzachary.mineserve.util

import com.devwithzachary.mineserve.model.DimensionType
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

/**
 * Shared Minecraft world `.zip` / `.mcworld` importer for Android, Desktop, and WebUI.
 * Handles nested wrapper directories, sibling Nether/End folders, Zip-Slip checks,
 * macOS metadata filtering, and clear errors for resource packs or mismatched editions.
 */
object WorldArchiveImporter {

    private data class ArchiveScan(
        val levelDatPath: String?,
        val hasJavaRegion: Boolean,
        val hasBedrockDb: Boolean,
        val hasPackMcmeta: Boolean,
        val regionParentPrefix: String?,
        val dbParentPrefix: String?
    )

    fun importWorldFromZip(
        serverDir: File,
        zipFile: File,
        levelName: String = "world",
        isBedrockServer: Boolean = false,
        onProgress: (status: String, percent: Int) -> Unit = { _, _ -> }
    ): Result<Int> {
        return try {
            onProgress("Analyzing world archive contents...", 25)
            val scan = scanArchive(zipFile)

            val hasLevelDat = scan.levelDatPath != null
            if (!hasLevelDat && !scan.hasJavaRegion && !scan.hasBedrockDb) {
                if (scan.hasPackMcmeta) {
                    return Result.failure(
                        IllegalArgumentException(
                            "This archive is a Minecraft Resource Pack or Data Pack (pack.mcmeta), not a world save. Install it on your Minecraft client or set its download URL via resource-pack in server.properties."
                        )
                    )
                }
                return Result.failure(
                    IllegalArgumentException(
                        "The selected archive does not appear to be a valid Minecraft world (missing level.dat or region directory)."
                    )
                )
            }

            if (!isBedrockServer && scan.hasBedrockDb && !scan.hasJavaRegion) {
                return Result.failure(
                    IllegalArgumentException(
                        "This archive is in Minecraft Bedrock (LevelDB) format. Java Edition servers require Anvil (.mca) region files. Convert it using Chunker (chunker.app) before importing, or use a Bedrock Dedicated Server."
                    )
                )
            }

            if (isBedrockServer && scan.hasJavaRegion && !scan.hasBedrockDb) {
                return Result.failure(
                    IllegalArgumentException(
                        "This archive is a Java Edition world, not a Bedrock (LevelDB) world. Convert it using Chunker (chunker.app) before importing to Bedrock."
                    )
                )
            }

            val rootPrefix = resolveRootPrefix(scan)

            onProgress("Clearing existing world data...", 40)
            val targetWorldDir = if (isBedrockServer) {
                File(serverDir, "worlds/$levelName")
            } else {
                DimensionType.OVERWORLD.getDimensionDir(serverDir, levelName)
            }
            if (targetWorldDir.exists()) {
                targetWorldDir.deleteRecursively()
            }
            targetWorldDir.mkdirs()

            if (!isBedrockServer) {
                val netherDir = DimensionType.NETHER.getDimensionDir(serverDir, levelName)
                if (netherDir.exists() && netherDir != targetWorldDir) {
                    netherDir.deleteRecursively()
                }
                val endDir = DimensionType.THE_END.getDimensionDir(serverDir, levelName)
                if (endDir.exists() && endDir != targetWorldDir) {
                    endDir.deleteRecursively()
                }
            }

            onProgress("Extracting world files...", 60)
            val extractedCount = extractWorldEntries(
                zipFile = zipFile,
                rootPrefix = rootPrefix,
                targetWorldDir = targetWorldDir,
                serverDir = serverDir,
                levelName = levelName
            )

            if (extractedCount == 0) {
                return Result.failure(
                    IllegalArgumentException("No world files could be extracted from ${zipFile.name}.")
                )
            }

            Result.success(extractedCount)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun scanArchive(zipFile: File): ArchiveScan {
        var shallowestLevelDat: String? = null
        var hasJavaRegion = false
        var hasBedrockDb = false
        var hasPackMcmeta = false
        var regionParentPrefix: String? = null
        var dbParentPrefix: String? = null

        ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zipIn ->
            var entry = zipIn.nextEntry
            while (entry != null) {
                val name = entry.name.replace('\\', '/').trimStart('/')
                if (name.isNotEmpty() && !isJunkEntry(name)) {
                    if (name == "level.dat" || name.endsWith("/level.dat")) {
                        val depth = name.count { it == '/' }
                        val bestDepth = shallowestLevelDat?.count { it == '/' } ?: Int.MAX_VALUE
                        if (depth < bestDepth) {
                            shallowestLevelDat = name
                        }
                    }
                    if (name == "pack.mcmeta" || name.endsWith("/pack.mcmeta")) {
                        hasPackMcmeta = true
                    }
                    if (name.contains("/region/") || name.startsWith("region/") || name.endsWith(".mca")) {
                        hasJavaRegion = true
                        if (regionParentPrefix == null) {
                            val idx = name.indexOf("region/")
                            if (idx >= 0) {
                                regionParentPrefix = name.substring(0, idx)
                            }
                        }
                    }
                    if (name.contains("/db/") || name.startsWith("db/")) {
                        hasBedrockDb = true
                        if (dbParentPrefix == null) {
                            val idx = name.indexOf("db/")
                            if (idx >= 0) {
                                dbParentPrefix = name.substring(0, idx)
                            }
                        }
                    }
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
        }

        return ArchiveScan(
            levelDatPath = shallowestLevelDat,
            hasJavaRegion = hasJavaRegion,
            hasBedrockDb = hasBedrockDb,
            hasPackMcmeta = hasPackMcmeta,
            regionParentPrefix = regionParentPrefix,
            dbParentPrefix = dbParentPrefix
        )
    }

    private fun resolveRootPrefix(scan: ArchiveScan): String {
        val levelDatPath = scan.levelDatPath
        return when {
            levelDatPath != null && levelDatPath.contains('/') -> levelDatPath.substringBeforeLast('/') + "/"
            levelDatPath == "level.dat" -> ""
            scan.regionParentPrefix != null -> scan.regionParentPrefix
            scan.dbParentPrefix != null -> scan.dbParentPrefix
            else -> ""
        }
    }

    private fun extractWorldEntries(
        zipFile: File,
        rootPrefix: String,
        targetWorldDir: File,
        serverDir: File,
        levelName: String
    ): Int {
        var extractedCount = 0
        val netherDestRoot = File(serverDir, "${levelName}_nether")
        val endDestRoot = File(serverDir, "${levelName}_the_end")

        ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zipIn ->
            var entry = zipIn.nextEntry
            while (entry != null) {
                val rawName = entry.name.replace('\\', '/').trimStart('/')
                if (rawName.isNotEmpty() && !isJunkEntry(rawName)) {
                    when {
                        rootPrefix.isEmpty() || rawName.startsWith(rootPrefix) -> {
                            val relPath = if (rootPrefix.isNotEmpty()) rawName.removePrefix(rootPrefix) else rawName
                            if (relPath.isNotEmpty() && writeSafeEntry(zipIn, entry.isDirectory, targetWorldDir, relPath)) {
                                if (!entry.isDirectory) extractedCount++
                            }
                        }
                        rawName.contains("_nether/") -> {
                            val cleanRel = rawName.substringAfter("_nether/")
                            if (cleanRel.isNotEmpty() && writeSafeEntry(zipIn, entry.isDirectory, netherDestRoot, cleanRel)) {
                                if (!entry.isDirectory) extractedCount++
                            }
                        }
                        rawName.contains("_the_end/") -> {
                            val cleanRel = rawName.substringAfter("_the_end/")
                            if (cleanRel.isNotEmpty() && writeSafeEntry(zipIn, entry.isDirectory, endDestRoot, cleanRel)) {
                                if (!entry.isDirectory) extractedCount++
                            }
                        }
                    }
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
        }
        return extractedCount
    }

    private fun writeSafeEntry(
        zipIn: ZipInputStream,
        isDirectory: Boolean,
        destRoot: File,
        relPath: String
    ): Boolean {
        val destFile = File(destRoot, relPath)
        if (!FileStorageUtils.isPathInside(destFile, destRoot)) {
            return false
        }
        if (isDirectory) {
            destFile.mkdirs()
        } else {
            destFile.parentFile?.mkdirs()
            FileOutputStream(destFile).use { out -> zipIn.copyTo(out) }
        }
        return true
    }

    private fun isJunkEntry(normalizedPath: String): Boolean {
        if (normalizedPath == "__MACOSX" || normalizedPath.startsWith("__MACOSX/")) return true
        val fileName = normalizedPath.substringAfterLast('/')
        return fileName == ".DS_Store" || fileName.startsWith("._")
    }
}
