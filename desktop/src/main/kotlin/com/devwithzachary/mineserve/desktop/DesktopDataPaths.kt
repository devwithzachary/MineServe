package com.devwithzachary.mineserve.desktop

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import org.json.JSONObject

class DesktopDataPaths(
    val rootDir: File = defaultDataDir()
) {
    companion object {
        private val LEGACY_USER_DATA_FILES = listOf(
            "servers.json",
            "servers.json.bak",
            "desktop_config.json",
            "desktop_ui.json",
            "console_macros.json",
            "panel_users.json",
            "panel_audit_log.json",
            "cloud_account.json",
            "playit.toml"
        )

        private val LEGACY_USER_DATA_DIRS = listOf(
            "servers",
            "runtimes",
            "bin"
        )

        fun legacyWindowsDataDirFor(
            userHome: String,
            env: Map<String, String>
        ): File {
            val home = userHome.ifBlank { "." }
            val localAppData = env["LOCALAPPDATA"]?.takeIf { it.isNotBlank() }
            return if (localAppData != null) {
                File(localAppData, "MineServe")
            } else {
                File(home, "AppData/Local/MineServe")
            }
        }

        fun defaultDataDirFor(
            os: DesktopOs,
            userHome: String,
            env: Map<String, String>
        ): File {
            val home = userHome.ifBlank { "." }
            return when (os) {
                DesktopOs.MACOS -> File(home, "Library/Application Support/MineServe")
                DesktopOs.WINDOWS -> {
                    val appData = env["APPDATA"]?.takeIf { it.isNotBlank() }
                    if (appData != null) {
                        File(appData, "MineServe")
                    } else {
                        File(home, "AppData/Roaming/MineServe")
                    }
                }
                DesktopOs.LINUX -> {
                    val xdg = env["XDG_DATA_HOME"]?.takeIf { it.isNotBlank() }
                    if (xdg != null) {
                        File(xdg, "mineserve")
                    } else {
                        File(home, ".local/share/mineserve")
                    }
                }
            }
        }

        fun migrateLegacyWindowsDataIfNeeded(legacyDir: File, targetDir: File): Boolean {
            if (!legacyDir.exists() || !legacyDir.isDirectory) return false
            val legacyCanonical = runCatching { legacyDir.canonicalFile }.getOrElse { legacyDir.absoluteFile }
            val targetCanonical = runCatching { targetDir.canonicalFile }.getOrElse { targetDir.absoluteFile }
            if (legacyCanonical == targetCanonical) return false

            val hasLegacyFiles = LEGACY_USER_DATA_FILES.any { File(legacyDir, it).isFile }
            val hasLegacyDirs = LEGACY_USER_DATA_DIRS.any { dirName ->
                val dir = File(legacyDir, dirName)
                dir.isDirectory && (dir.listFiles()?.isNotEmpty() == true)
            }
            if (!hasLegacyFiles && !hasLegacyDirs) return false

            targetDir.mkdirs()
            var migratedAny = false

            for (fileName in LEGACY_USER_DATA_FILES) {
                val src = File(legacyDir, fileName)
                if (!src.isFile) continue
                val dst = File(targetDir, fileName)
                if (!dst.exists() && moveEntrySafely(src, dst)) {
                    migratedAny = true
                }
            }

            for (dirName in LEGACY_USER_DATA_DIRS) {
                val src = File(legacyDir, dirName)
                if (!src.isDirectory || src.listFiles()?.isEmpty() != false) continue
                val dst = File(targetDir, dirName)
                if (!dst.exists() || (dst.isDirectory && dst.listFiles()?.isEmpty() == true)) {
                    if (dst.exists()) dst.delete()
                    if (moveEntrySafely(src, dst)) {
                        migratedAny = true
                    }
                } else if (dst.isDirectory) {
                    val children = src.listFiles() ?: emptyArray()
                    for (child in children) {
                        val childDst = File(dst, child.name)
                        if (!childDst.exists() && moveEntrySafely(child, childDst)) {
                            migratedAny = true
                        }
                    }
                    if (src.listFiles()?.isEmpty() == true) {
                        src.delete()
                    }
                }
            }

            sanitizeMigratedConfigOverrides(
                configFile = File(targetDir, "desktop_config.json"),
                legacyCanonical = legacyCanonical
            )
            return migratedAny
        }

        private fun sanitizeMigratedConfigOverrides(configFile: File, legacyCanonical: File) {
            if (!configFile.isFile) return
            runCatching {
                val obj = JSONObject(configFile.readText())
                var changed = false
                for (key in listOf("serversDir", "runtimesDir")) {
                    val raw = obj.optString(key, "").trim()
                    if (raw.isEmpty()) continue
                    val configured = runCatching { File(raw).canonicalFile }.getOrElse { File(raw).absoluteFile }
                    if (isSameOrChildPath(configured, legacyCanonical)) {
                        obj.remove(key)
                        changed = true
                    }
                }
                if (changed) {
                    configFile.writeText(obj.toString(2))
                }
            }
        }

        private fun isSameOrChildPath(candidate: File, parent: File): Boolean {
            val candPath = candidate.path.trimEnd('/', '\\').lowercase()
            val parentPath = parent.path.trimEnd('/', '\\').lowercase()
            if (candPath == parentPath) return true
            return candPath.startsWith("$parentPath/") || candPath.startsWith("$parentPath\\")
        }

        private fun moveEntrySafely(src: File, dst: File): Boolean {
            dst.parentFile?.mkdirs()
            val moved = runCatching {
                Files.move(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING)
                true
            }.getOrDefault(false)
            if (moved) return true

            if (src.isFile) {
                val copied = runCatching {
                    src.copyTo(dst, overwrite = true)
                    src.delete()
                }.getOrDefault(false)
                return copied
            }

            if (src.isDirectory) {
                val copied = runCatching {
                    src.copyRecursively(dst, overwrite = true)
                    src.deleteRecursively()
                }.getOrDefault(false)
                return copied
            }
            return false
        }

        fun defaultDataDir(): File {
            val userHome = System.getProperty("user.home") ?: "."
            val env = System.getenv()
            val target = defaultDataDirFor(
                os = DesktopPlatform.currentOs,
                userHome = userHome,
                env = env
            )
            if (DesktopPlatform.currentOs == DesktopOs.WINDOWS) {
                val legacy = legacyWindowsDataDirFor(userHome = userHome, env = env)
                runCatching { migrateLegacyWindowsDataIfNeeded(legacy, target) }
            }
            return target
        }
    }

    val defaultServersDir: File get() = File(rootDir, "servers")
    val defaultRuntimesDir: File get() = File(rootDir, "runtimes/java")

    @Volatile private var customServersDir: File? = null
    @Volatile private var customRuntimesDir: File? = null

    val serversDir: File get() = (customServersDir ?: defaultServersDir).apply { mkdirs() }
    val runtimesDir: File get() = (customRuntimesDir ?: defaultRuntimesDir).apply { mkdirs() }
    val binDir: File get() = File(rootDir, "bin").apply { mkdirs() }
    val tmpDir: File get() = File(rootDir, "tmp").apply { mkdirs() }
    val serversJson: File get() = File(rootDir, "servers.json")
    val configJson: File get() = File(rootDir, "desktop_config.json")
    val consoleMacrosJson: File get() = File(rootDir, "console_macros.json")

    init {
        rootDir.mkdirs()
        loadConfiguredDirectories()
        serversDir.mkdirs()
        runtimesDir.mkdirs()
        binDir.mkdirs()
        tmpDir.mkdirs()
    }

    private fun loadConfiguredDirectories() {
        if (!configJson.exists()) return
        runCatching {
            val obj = JSONObject(configJson.readText())
            obj.optString("serversDir", "").trim().takeIf { it.isNotEmpty() }?.let { path ->
                val f = File(path)
                if (f.isAbsolute && !f.isFile) {
                    customServersDir = f
                }
            }
            obj.optString("runtimesDir", "").trim().takeIf { it.isNotEmpty() }?.let { path ->
                val f = File(path)
                if (f.isAbsolute && !f.isFile) {
                    customRuntimesDir = f
                }
            }
        }
    }

    @Synchronized
    fun updateDirectories(serversDirPath: String?, runtimesDirPath: String?): Result<Pair<File, File>> {
        val nextServers = validateDirectoryOverride(serversDirPath, "Servers directory").getOrElse {
            return Result.failure(it)
        }
        val nextRuntimes = validateDirectoryOverride(runtimesDirPath, "Java runtimes directory").getOrElse {
            return Result.failure(it)
        }

        customServersDir = nextServers
        customRuntimesDir = nextRuntimes

        val obj = runCatching {
            if (configJson.exists()) JSONObject(configJson.readText()) else JSONObject()
        }.getOrDefault(JSONObject())

        if (nextServers != null) {
            obj.put("serversDir", nextServers.absolutePath)
        } else {
            obj.remove("serversDir")
        }
        if (nextRuntimes != null) {
            obj.put("runtimesDir", nextRuntimes.absolutePath)
        } else {
            obj.remove("runtimesDir")
        }
        configJson.writeText(obj.toString(2))

        val resolvedServers = serversDir
        val resolvedRuntimes = runtimesDir
        return Result.success(resolvedServers to resolvedRuntimes)
    }

    private fun validateDirectoryOverride(rawPath: String?, label: String): Result<File?> {
        val trimmed = rawPath?.trim().orEmpty()
        if (trimmed.isEmpty()) return Result.success(null)
        val dir = File(trimmed)
        if (!dir.isAbsolute) {
            return Result.failure(IllegalArgumentException("$label must be an absolute path."))
        }
        if (dir.exists() && !dir.isDirectory) {
            return Result.failure(IllegalArgumentException("$label points to an existing file, not a directory."))
        }
        if (!dir.exists() && !dir.mkdirs()) {
            return Result.failure(IllegalArgumentException("Could not create $label: ${dir.absolutePath}"))
        }
        if (!dir.isDirectory || !dir.canWrite()) {
            return Result.failure(IllegalArgumentException("$label is not writable: ${dir.absolutePath}"))
        }
        return Result.success(dir)
    }
}
