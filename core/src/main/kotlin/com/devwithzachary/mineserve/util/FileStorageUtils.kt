package com.devwithzachary.mineserve.util

import com.devwithzachary.mineserve.core.CoreLog as Log
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object FileStorageUtils {

    private const val TAG = "FileStorageUtils"

    fun formatBytes(bytes: Long, includeKb: Boolean = true, gbDecimals: Int = 2): String {
        if (bytes <= 0L) return "0 B"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "%.${gbDecimals}f GB", mb / 1024.0)
        } else if (mb >= 0.1 || !includeKb) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            val kb = bytes / 1024.0
            String.format(Locale.US, "%.1f KB", kb)
        }
    }

    fun calculateDirectorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        var size = 0L
        val files = dir.listFiles() ?: return 0L
        for (f in files) {
            size += if (f.isDirectory) calculateDirectorySize(f) else f.length()
        }
        return size
    }

    fun isValidServerId(serverId: String): Boolean {
        return serverId.isNotBlank() &&
            !serverId.contains("/") &&
            !serverId.contains("\\") &&
            !serverId.contains("..") &&
            serverId != "."
    }

    fun isPathInside(target: File, root: File): Boolean {
        val rootPath = root.canonicalPath
        val targetPath = target.canonicalPath
        return targetPath == rootPath || targetPath.startsWith(rootPath + File.separator)
    }

    fun resolveSafePath(root: File, relativePath: String, allowRoot: Boolean = true): File? {
        if (relativePath.isBlank()) {
            return if (allowRoot) root else null
        }
        val target = File(root, relativePath)
        val rootPath = root.canonicalPath
        val targetPath = target.canonicalPath
        val inside = (allowRoot && targetPath == rootPath) || targetPath.startsWith(rootPath + File.separator)
        return if (inside) target else null
    }

    fun resolveSafeChild(parentDir: File, fileName: String): File? {
        if (fileName.isBlank() || fileName.contains("..") || fileName.contains("/") || fileName.contains("\\")) {
            return null
        }
        val child = File(parentDir, fileName)
        return if (isPathInside(child, parentDir)) child else null
    }

    fun extractZipSafe(
        zipFile: File,
        targetDir: File,
        deleteZipAfter: Boolean = false
    ): Result<Int> {
        if (!zipFile.exists() || !zipFile.isFile) {
            return Result.failure(FileNotFoundException("Archive file does not exist: ${zipFile.absolutePath}"))
        }

        if (!targetDir.exists()) {
            targetDir.mkdirs()
        }

        val targetCanonicalPath = targetDir.canonicalPath
        val targetPrefix = targetCanonicalPath + File.separator
        var extractedCount = 0

        return try {
            ZipInputStream(BufferedInputStream(FileInputStream(zipFile), 65536)).use { zipIn ->
                var entry: ZipEntry? = zipIn.nextEntry
                val buffer = ByteArray(65536)

                while (entry != null) {
                    val entrySegments = entry.name.replace('\\', '/').split('/')
                    if (entrySegments.any { it == "__MACOSX" || it == ".DS_Store" || it.startsWith("._") }) {
                        zipIn.closeEntry()
                        entry = zipIn.nextEntry
                        continue
                    }

                    val outputFile = File(targetDir, entry.name)
                    val outputCanonicalPath = outputFile.canonicalPath

                    // Zip-Slip protection
                    if (outputCanonicalPath != targetCanonicalPath && !outputCanonicalPath.startsWith(targetPrefix)) {
                        throw SecurityException("Zip entry is outside target directory: ${entry.name}")
                    }

                    if (entry.isDirectory) {
                        outputFile.mkdirs()
                    } else {
                        outputFile.parentFile?.mkdirs()
                        FileOutputStream(outputFile).use { outStream ->
                            var read: Int
                            while (zipIn.read(buffer).also { read = it } != -1) {
                                outStream.write(buffer, 0, read)
                            }
                        }
                        extractedCount++
                    }
                    zipIn.closeEntry()
                    entry = zipIn.nextEntry
                }
            }

            if (deleteZipAfter) {
                zipFile.delete()
            }

            Result.success(extractedCount)
        } catch (e: Exception) {
            Log.e(TAG, "Failed extracting zip: ${zipFile.name}", e)
            Result.failure(e)
        }
    }

    fun zipDirectoryToStream(
        sourceDir: File,
        zipOut: ZipOutputStream,
        basePrefix: String = "",
        excludeFilter: ((File) -> Boolean)? = null
    ) {
        val files = sourceDir.listFiles() ?: return
        val buffer = ByteArray(65536)

        for (file in files) {
            if (excludeFilter != null && excludeFilter(file)) {
                continue
            }

            val entryPath = if (basePrefix.isBlank()) file.name else "$basePrefix/${file.name}"
            if (file.isDirectory) {
                zipOut.putNextEntry(ZipEntry("$entryPath/"))
                zipOut.closeEntry()
                zipDirectoryToStream(file, zipOut, entryPath, excludeFilter)
            } else {
                zipOut.putNextEntry(ZipEntry(entryPath))
                FileInputStream(file).use { input ->
                    var count: Int
                    while (input.read(buffer).also { count = it } != -1) {
                        zipOut.write(buffer, 0, count)
                    }
                }
                zipOut.closeEntry()
            }
        }
    }

    fun duplicateFileSafe(rootDir: File, source: File): File? {
        if (!source.exists() || !source.isFile || !isPathInside(source, rootDir)) return null
        return runCatching {
            val parent = source.parentFile ?: rootDir
            val nameWithoutExt = source.nameWithoutExtension
            val ext = if (source.extension.isNotBlank()) ".${source.extension}" else ""
            var copyIndex = 1
            var destFile = File(parent, "${nameWithoutExt}_copy$ext")
            while (destFile.exists()) {
                copyIndex++
                destFile = File(parent, "${nameWithoutExt}_copy$copyIndex$ext")
            }
            if (!isPathInside(destFile, rootDir)) return null
            source.copyTo(destFile)
            destFile
        }.getOrNull()
    }
}

