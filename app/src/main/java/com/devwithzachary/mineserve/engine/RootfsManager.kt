package com.devwithzachary.mineserve.engine

import android.content.Context
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.devwithzachary.mineserve.api.MineServeHttpClient
import com.devwithzachary.mineserve.service.MineServeForegroundService
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

sealed class RootfsSetupState {
    data object Idle : RootfsSetupState()
    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val progressPercent: Int,
        val downloadPercent: Int = progressPercent
    ) : RootfsSetupState()
    data class Extracting(
        val message: String,
        val progressPercent: Int = 0,
        val logs: List<String> = emptyList(),
        val stageTitle: String? = null
    ) : RootfsSetupState()
    data class Success(val rootfsDir: File, val logs: List<String> = emptyList()) : RootfsSetupState()
    data class Error(val message: String, val logs: List<String> = emptyList()) : RootfsSetupState()
}

data class ExpectedRootfsInfo(
    val ubuntuArch: String,
    val androidAbi: String,
    val fileName: String,
    val releasesUrl: String,
    val directDownloadUrl: String
)

internal data class AptProgressSnapshot(
    val percent: Int,
    val statusMessage: String
)

internal class AptInstallProgressTracker(
    private val startPercent: Int = 25,
    private val maxPercent: Int = 99
) {
    private enum class Phase {
        UPDATE,
        RESOLVING,
        DOWNLOADING,
        UNPACKING,
        CONFIGURING,
        FINALIZING
    }

    companion object {
        private val PACKAGE_SUMMARY_REGEX = Regex("""(\d+)\s+upgraded,\s+(\d+)\s+newly installed""")
        private val APT_GET_LINE_REGEX = Regex("""^Get:\d+\s+""")
        private val UNPACKING_REGEX = Regex("""^Unpacking\s+([^\s:(]+)""")
        private val SETTING_UP_REGEX = Regex("""^Setting up\s+([^\s:(]+)""")
        private val TRIGGERS_REGEX = Regex("""^Processing triggers for\s+([^\s:(]+)""")
    }

    private var phase = Phase.UPDATE
    private var currentPercent = startPercent
    private var currentStatus = "Updating package index..."
    private var updateLines = 0
    private var expectedPackages = 45
    private var downloadedPackages = 0
    private var unpackedPackages = 0
    private var configuredPackages = 0
    private var triggerCount = 0

    fun onLine(rawLine: String): AptProgressSnapshot {
        val line = rawLine.trim()
        if (line.isEmpty()) {
            return AptProgressSnapshot(currentPercent, currentStatus)
        }

        val summaryMatch = PACKAGE_SUMMARY_REGEX.find(line)
        if (summaryMatch != null) {
            val upgraded = summaryMatch.groupValues[1].toIntOrNull() ?: 0
            val newlyInstalled = summaryMatch.groupValues[2].toIntOrNull() ?: 0
            val total = upgraded + newlyInstalled
            if (total > 0) {
                expectedPackages = total
            }
            phase = Phase.DOWNLOADING
            advanceTo(38, "Preparing to download $expectedPackages packages...")
            return AptProgressSnapshot(currentPercent, currentStatus)
        }

        when {
            line.startsWith("Processing triggers for ") -> {
                phase = Phase.FINALIZING
                triggerCount++
                val triggerName = TRIGGERS_REGEX.find(line)?.groupValues?.getOrNull(1)
                val next = (95 + triggerCount).coerceAtMost(98)
                val msg = if (triggerName != null) {
                    "Processing triggers: $triggerName..."
                } else {
                    "Processing package triggers..."
                }
                advanceTo(next, msg)
            }
            line.contains("Updating certificates in ", ignoreCase = true) ||
                (phase == Phase.FINALIZING && line.equals("done.", ignoreCase = true)) -> {
                phase = Phase.FINALIZING
                advanceTo(99, "Finalizing Java certificates...")
            }
            line.startsWith("Setting up ") -> {
                phase = Phase.CONFIGURING
                configuredPackages++
                val pkg = SETTING_UP_REGEX.find(line)?.groupValues?.getOrNull(1)
                val ratio = (configuredPackages.toFloat() / expectedPackages.coerceAtLeast(1)).coerceIn(0f, 1f)
                val next = 72 + (ratio * 23f).toInt()
                val msg = if (pkg != null) {
                    "Configuring $pkg ($configuredPackages/$expectedPackages)..."
                } else {
                    "Configuring OpenJDK packages ($configuredPackages/$expectedPackages)..."
                }
                advanceTo(next, msg)
            }
            line.startsWith("Unpacking ") -> {
                phase = Phase.UNPACKING
                unpackedPackages++
                val pkg = UNPACKING_REGEX.find(line)?.groupValues?.getOrNull(1)
                val ratio = (unpackedPackages.toFloat() / expectedPackages.coerceAtLeast(1)).coerceIn(0f, 1f)
                val next = 52 + (ratio * 20f).toInt()
                val msg = if (pkg != null) {
                    "Unpacking $pkg ($unpackedPackages/$expectedPackages)..."
                } else {
                    "Unpacking OpenJDK packages ($unpackedPackages/$expectedPackages)..."
                }
                advanceTo(next, msg)
            }
            line.startsWith("Preparing to unpack ") || line.startsWith("Selecting previously unselected package ") -> {
                if (phase.ordinal < Phase.UNPACKING.ordinal) {
                    phase = Phase.UNPACKING
                    advanceTo(52, "Unpacking OpenJDK packages...")
                }
            }
            line.startsWith("Fetched ") -> {
                if (phase == Phase.DOWNLOADING) {
                    phase = Phase.UNPACKING
                    advanceTo(52, "Download complete. Unpacking packages...")
                } else if (phase == Phase.UPDATE) {
                    advanceTo(34, "Package index updated...")
                }
            }
            line.startsWith("Need to get ") -> {
                phase = Phase.DOWNLOADING
                advanceTo(38, "Downloading OpenJDK packages...")
            }
            line.startsWith("Reading state information") -> {
                if (phase.ordinal <= Phase.RESOLVING.ordinal) {
                    phase = Phase.RESOLVING
                    advanceTo(37, "Resolving OpenJDK dependencies...")
                }
            }
            line.startsWith("Building dependency tree") -> {
                if (phase.ordinal <= Phase.RESOLVING.ordinal) {
                    phase = Phase.RESOLVING
                    advanceTo(36, "Building package dependency tree...")
                }
            }
            line.startsWith("Reading package lists") -> {
                if (phase == Phase.UPDATE) {
                    phase = Phase.RESOLVING
                    advanceTo(35, "Reading package lists...")
                }
            }
            APT_GET_LINE_REGEX.containsMatchIn(line) -> {
                if (phase == Phase.DOWNLOADING) {
                    downloadedPackages++
                    val ratio = (downloadedPackages.toFloat() / expectedPackages.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val next = 38 + (ratio * 14f).toInt()
                    advanceTo(next, "Downloading packages ($downloadedPackages/$expectedPackages)...")
                } else if (phase == Phase.UPDATE) {
                    updateLines++
                    val next = 25 + ((updateLines * 8) / 12).coerceAtMost(8)
                    advanceTo(next, "Updating Ubuntu package index...")
                }
            }
            phase == Phase.UPDATE && (line.startsWith("Hit:") || line.startsWith("Ign:")) -> {
                updateLines++
                val next = 25 + ((updateLines * 8) / 12).coerceAtMost(8)
                advanceTo(next, "Updating Ubuntu package index...")
            }
        }

        return AptProgressSnapshot(currentPercent, currentStatus)
    }

    private fun advanceTo(percent: Int, status: String) {
        currentPercent = maxOf(currentPercent, percent).coerceIn(startPercent, maxPercent)
        currentStatus = status
    }
}

class RootfsManager(private val context: Context, private val pRootEngine: PRootEngine) {

    companion object {
        private const val TAG = "RootfsManager"
        private const val KEY_PART_URL = "rootfs_part_url"
        private const val KEY_EXTERNAL_DOWNLOAD_CONSENT = "external_runtime_download_consent"

        // Official Ubuntu 24.04 LTS (Noble) Base images
        private const val UBUNTU_24_RELEASES_URL = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/"
        private const val UBUNTU_24_ARM64 = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.4-base-arm64.tar.gz"
        private const val UBUNTU_24_AMD64 = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.4-base-amd64.tar.gz"
        private const val UBUNTU_24_ARMHF = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.4-base-armhf.tar.gz"

        // Fallback 22.04 LTS (Jammy) Base images
        private const val UBUNTU_22_ARM64 = "https://cdimage.ubuntu.com/ubuntu-base/releases/22.04/release/ubuntu-base-22.04.5-base-arm64.tar.gz"
        private const val UBUNTU_22_AMD64 = "https://cdimage.ubuntu.com/ubuntu-base/releases/22.04/release/ubuntu-base-22.04.5-base-amd64.tar.gz"
        private const val UBUNTU_22_ARMHF = "https://cdimage.ubuntu.com/ubuntu-base/releases/22.04/release/ubuntu-base-22.04.5-base-armhf.tar.gz"

        fun getExpectedRootfsInfo(
            abi: String = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        ): ExpectedRootfsInfo {
            val (ubuntuArch, directUrl) = when {
                abi.contains("arm64") -> "arm64" to UBUNTU_24_ARM64
                abi.contains("x86_64") -> "amd64" to UBUNTU_24_AMD64
                abi.contains("armeabi") || abi.contains("armv7") -> "armhf" to UBUNTU_24_ARMHF
                else -> "arm64" to UBUNTU_24_ARM64
            }
            return ExpectedRootfsInfo(
                ubuntuArch = ubuntuArch,
                androidAbi = abi,
                fileName = directUrl.substringAfterLast('/'),
                releasesUrl = UBUNTU_24_RELEASES_URL,
                directDownloadUrl = directUrl
            )
        }
    }

    private val prefs = context.getSharedPreferences("mineserve_rootfs_prefs", Context.MODE_PRIVATE)
    private val downloadClient by lazy {
        MineServeHttpClient.client.newBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.MINUTES)
            .build()
    }
    val rootfsDir: File get() = pRootEngine.rootfsDir

    private val _setupState = MutableStateFlow<RootfsSetupState>(RootfsSetupState.Idle)
    val setupState: StateFlow<RootfsSetupState> = _setupState.asStateFlow()

    private val _isInstalled = MutableStateFlow(isInstalled())
    val isInstalledState: StateFlow<Boolean> = _isInstalled.asStateFlow()

    fun isInstalled(): Boolean = pRootEngine.isRootfsInstalled()

    fun isBaseRootfsExtracted(): Boolean = pRootEngine.isBaseRootfsExtracted()

    fun hasIncompleteSetup(): Boolean {
        return rootfsDir.exists() &&
            (File(rootfsDir, "etc/os-release").exists() || File(rootfsDir, "usr").exists()) &&
            !isInstalled()
    }

    fun refreshInstalledState() {
        _isInstalled.value = isInstalled()
    }

    fun hasExternalDownloadConsent(): Boolean =
        prefs.getBoolean(KEY_EXTERNAL_DOWNLOAD_CONSENT, false)

    fun recordExternalDownloadConsent() {
        prefs.edit().putBoolean(KEY_EXTERNAL_DOWNLOAD_CONSENT, true).apply()
    }

    suspend fun performRootfsSetup(
        javaRuntimeManager: JavaRuntimeManager,
        forceReinstall: Boolean = false,
        onSuccess: suspend () -> Unit = {}
    ) {
        MineServeForegroundService.isRootfsSetupActive = true
        MineServeForegroundService.rootfsSetupStatusText = "Preparing Ubuntu runtime..."
        MineServeForegroundService.start(context)
        try {
            if (!forceReinstall && isBaseRootfsExtracted()) {
                val setupLogs = mutableListOf(
                    "Ubuntu rootfs is already extracted.",
                    "Configuring DNS resolvers and APT environment..."
                )
                _setupState.value = RootfsSetupState.Extracting(
                    message = "Preparing OpenJDK 21 installation...",
                    progressPercent = 25,
                    logs = setupLogs.toList(),
                    stageTitle = "Installing OpenJDK 21"
                )
                MineServeForegroundService.rootfsSetupStatusText = "Installing OpenJDK 21 (25%)..."
                withContext(Dispatchers.IO) {
                    configureSystemFiles(isInitialSetup = false)
                }
                installDefaultJavaDuringSetup(javaRuntimeManager, setupLogs, onSuccess)
                return
            }

            _isInstalled.value = false
            setupRootfs().collect { state ->
                when (state) {
                    is RootfsSetupState.Downloading -> {
                        MineServeForegroundService.rootfsSetupStatusText = "Downloading Ubuntu runtime (${state.progressPercent}%)"
                        _setupState.value = state
                    }
                    is RootfsSetupState.Extracting -> {
                        val prefix = state.stageTitle ?: "Setting up runtime"
                        MineServeForegroundService.rootfsSetupStatusText = "$prefix (${state.progressPercent}%)"
                        _setupState.value = state
                    }
                    is RootfsSetupState.Success -> {
                        val setupLogs = state.logs.toMutableList()
                        installDefaultJavaDuringSetup(javaRuntimeManager, setupLogs, onSuccess)
                    }
                    is RootfsSetupState.Error -> {
                        _isInstalled.value = isInstalled()
                        _setupState.value = state
                    }
                    else -> {
                        _setupState.value = state
                    }
                }
            }
        } finally {
            MineServeForegroundService.isRootfsSetupActive = false
            MineServeForegroundService.rootfsSetupStatusText = null
        }
    }

    suspend fun importLocalRootfs(
        uri: Uri,
        javaRuntimeManager: JavaRuntimeManager,
        onSuccess: suspend () -> Unit = {}
    ) {
        MineServeForegroundService.isRootfsSetupActive = true
        MineServeForegroundService.rootfsSetupStatusText = "Importing local rootfs archive..."
        MineServeForegroundService.start(context)
        _isInstalled.value = false
        val logList = mutableListOf("Importing local Ubuntu rootfs archive...")
        try {
            _setupState.value = RootfsSetupState.Extracting(
                message = "Copying local rootfs archive...",
                progressPercent = 2,
                logs = logList.toList(),
                stageTitle = "Importing Local Archive"
            )
            val archiveFile = File(context.cacheDir, "ubuntu_base_import.tar.gz")
            withContext(Dispatchers.IO) {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IOException("Unable to open selected file.")
                input.use { src ->
                    FileOutputStream(archiveFile).use { dst ->
                        val buf = ByteArray(65536)
                        while (true) {
                            val r = src.read(buf)
                            if (r == -1) break
                            dst.write(buf, 0, r)
                        }
                        dst.flush()
                    }
                }
                if (!archiveFile.exists() || archiveFile.length() == 0L) {
                    throw IOException("Selected file is empty.")
                }
                logList.add("Copied archive (${archiveFile.length() / (1024 * 1024)} MB). Extracting...")
                _setupState.value = RootfsSetupState.Extracting(
                    message = "Extracting local rootfs...",
                    progressPercent = 10,
                    logs = logList.toList(),
                    stageTitle = "Extracting Ubuntu Runtime"
                )
                if (rootfsDir.exists()) {
                    rootfsDir.deleteRecursively()
                }
                rootfsDir.mkdirs()
                extractTarGzInJava(archiveFile, rootfsDir) { status, pct ->
                    val mapped = (10 + (pct * 0.13f)).toInt().coerceIn(10, 23)
                    MineServeForegroundService.rootfsSetupStatusText = "Extracting Ubuntu runtime ($mapped%)"
                    _setupState.value = RootfsSetupState.Extracting(
                        message = status,
                        progressPercent = mapped,
                        logs = logList.toList(),
                        stageTitle = "Extracting Ubuntu Runtime"
                    )
                }
                archiveFile.delete()
                logList.add("Configuring DNS resolvers and APT environment...")
                _setupState.value = RootfsSetupState.Extracting(
                    message = "Configuring system files and permissions...",
                    progressPercent = 24,
                    logs = logList.toList(),
                    stageTitle = "Configuring Linux Environment"
                )
                configureSystemFiles(isInitialSetup = true)
            }
            installDefaultJavaDuringSetup(javaRuntimeManager, logList, onSuccess)
        } catch (e: Exception) {
            Log.e(TAG, "Failed importing local rootfs", e)
            logList.add("ERROR: ${e.message}")
            _isInstalled.value = isInstalled()
            _setupState.value = RootfsSetupState.Error(e.localizedMessage ?: "Failed to import local rootfs archive", logList.toList())
        } finally {
            MineServeForegroundService.isRootfsSetupActive = false
            MineServeForegroundService.rootfsSetupStatusText = null
        }
    }

    private suspend fun installDefaultJavaDuringSetup(
        javaRuntimeManager: JavaRuntimeManager,
        setupLogs: MutableList<String>,
        onSuccess: suspend () -> Unit
    ) {
        fun appendSetupLog(msg: String) {
            if (setupLogs.size >= 200) {
                setupLogs.removeAt(0)
            }
            setupLogs.add(msg)
        }

        val progressTracker = AptInstallProgressTracker(startPercent = 25, maxPercent = 99)

        appendSetupLog("Installing OpenJDK 21 runtime environment...")
        _setupState.value = RootfsSetupState.Extracting(
            message = "Updating Ubuntu package index...",
            progressPercent = 25,
            logs = setupLogs.toList(),
            stageTitle = "Installing OpenJDK 21"
        )
        MineServeForegroundService.rootfsSetupStatusText = "Installing OpenJDK 21 (25%)"

        var javaSucceeded = false
        var javaErrorMsg: String? = null

        javaRuntimeManager.installJava(21).collect { javaState ->
            when (javaState) {
                is JavaInstallState.Progress -> {
                    appendSetupLog(javaState.message)
                    val snapshot = progressTracker.onLine(javaState.message)
                    MineServeForegroundService.rootfsSetupStatusText =
                        "Installing OpenJDK 21 (${snapshot.percent}%): ${snapshot.statusMessage}"
                    _setupState.value = RootfsSetupState.Extracting(
                        message = snapshot.statusMessage,
                        progressPercent = snapshot.percent,
                        logs = setupLogs.toList(),
                        stageTitle = "Installing OpenJDK 21"
                    )
                }
                is JavaInstallState.Success -> {
                    Log.d(TAG, "Default Java 21 installed successfully")
                    appendSetupLog("OpenJDK 21 runtime installed at ${javaState.javaPath}")
                    javaSucceeded = true
                }
                is JavaInstallState.Error -> {
                    Log.e(TAG, "Java 21 install failed: ${javaState.errorMessage}")
                    appendSetupLog("ERROR: ${javaState.errorMessage}")
                    javaErrorMsg = javaState.errorMessage
                }
            }
        }

        if (javaSucceeded) {
            try {
                File(rootfsDir, ".runtime_initialized").writeText("1\n")
            } catch (e: Exception) { Log.w(TAG, "Failed to write runtime marker", e) }
            _isInstalled.value = isInstalled()
            _setupState.value = RootfsSetupState.Success(rootfsDir, setupLogs.toList())
            onSuccess()
        } else {
            _isInstalled.value = isInstalled()
            val errMsg = javaErrorMsg ?: "Failed to install OpenJDK 21 inside the container."
            _setupState.value = RootfsSetupState.Error(
                message = "OpenJDK 21 installation failed: $errMsg",
                logs = setupLogs.toList()
            )
        }
    }

    private fun getArchRootfsUrls(): List<String> {
        val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a"
        return when {
            abi.contains("arm64") -> listOf(UBUNTU_24_ARM64, UBUNTU_22_ARM64)
            abi.contains("x86_64") -> listOf(UBUNTU_24_AMD64, UBUNTU_22_AMD64)
            abi.contains("armeabi") || abi.contains("armv7") -> listOf(UBUNTU_24_ARMHF, UBUNTU_22_ARMHF)
            else -> listOf(UBUNTU_24_ARM64, UBUNTU_22_ARM64)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun walkFileTreeSize(target: File): Long {
        var bytes = 0L
        java.nio.file.Files.walkFileTree(
            target.toPath(),
            object : java.nio.file.SimpleFileVisitor<java.nio.file.Path>() {
                override fun visitFile(file: java.nio.file.Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                    try {
                        bytes += attrs.size()
                    } catch (_: Exception) { /* Skip unreadable entry while sizing */ }
                    return java.nio.file.FileVisitResult.CONTINUE
                }

                override fun visitFileFailed(file: java.nio.file.Path, exc: java.io.IOException?): java.nio.file.FileVisitResult {
                    return java.nio.file.FileVisitResult.CONTINUE
                }

                override fun preVisitDirectory(dir: java.nio.file.Path, attrs: java.nio.file.attribute.BasicFileAttributes): java.nio.file.FileVisitResult {
                    return java.nio.file.FileVisitResult.CONTINUE
                }
            }
        )
        return bytes
    }

    suspend fun getStorageUsedMb(): Long = withContext(Dispatchers.IO) {
        val targets = listOf(rootfsDir, File(context.filesDir, "servers"))
        var totalBytes = 0L

        for (target in targets) {
            if (!target.exists()) continue
            var calculated = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    totalBytes += walkFileTreeSize(target)
                    calculated = true
                } catch (_: Exception) { /* Fall back to manual traversal */ }
            }
            if (!calculated) {
                // Fallback: iterative folder traversal
                val queue = ArrayDeque<File>()
                queue.add(target)
                while (queue.isNotEmpty()) {
                    val current = queue.removeFirst()
                    val children = try { current.listFiles() } catch (_: Exception) { null }
                    if (children != null) {
                        for (child in children) {
                            if (child.isDirectory) {
                                queue.add(child)
                            } else {
                                try { totalBytes += child.length() } catch (_: Exception) { /* Skip unreadable file during sizing */ }
                            }
                        }
                    }
                }
            }
        }

        (totalBytes / (1024 * 1024)).coerceAtLeast(1L)
    }

    fun setupRootfs(): Flow<RootfsSetupState> = channelFlow {
        send(RootfsSetupState.Downloading(0L, 100L, 0))
        val archiveFile = File(context.cacheDir, "ubuntu_base.tar.gz")
        val partFile = File(context.cacheDir, "ubuntu_base.tar.gz.part")
        val urlsToTry = getArchRootfsUrls()

        val logList = mutableListOf<String>()
        fun emitLog(msg: String) {
            logList.add(msg)
            Log.d(TAG, msg)
        }

        try {
            if (!rootfsDir.exists()) {
                rootfsDir.mkdirs()
            }

            var downloaded = false
            var downloadError: String? = null

            for (downloadUrl in urlsToTry) {
                try {
                    val lastUrl = prefs.getString(KEY_PART_URL, null)
                    if (lastUrl != null && lastUrl != downloadUrl && partFile.exists()) {
                        partFile.delete()
                    }
                    prefs.edit().putString(KEY_PART_URL, downloadUrl).apply()

                    val existingBytes = if (partFile.exists()) partFile.length() else 0L
                    if (existingBytes > 0L) {
                        emitLog("Resuming Ubuntu download from ${existingBytes / (1024 * 1024)} MB: $downloadUrl...")
                    } else {
                        emitLog("Connecting to Ubuntu mirror: $downloadUrl...")
                    }

                    val reqBuilder = MineServeHttpClient.newRequestBuilder(downloadUrl)
                    if (existingBytes > 0L) {
                        reqBuilder.header("Range", "bytes=$existingBytes-")
                    }

                    downloadClient.newCall(reqBuilder.build()).execute().use { response ->
                        if (response.code == 416 && existingBytes > 0L) {
                            if (archiveFile.exists()) archiveFile.delete()
                            partFile.renameTo(archiveFile)
                            downloaded = true
                            emitLog("Resumed archive already complete (${archiveFile.length() / (1024 * 1024)} MB)")
                        } else if (response.isSuccessful) {
                            val isPartial = response.code == 206 && existingBytes > 0L
                            val body = response.body ?: throw IOException("Empty response body from $downloadUrl")
                            val remainingLength = body.contentLength()
                            val startOffset = if (isPartial) existingBytes else 0L
                            val totalLength = if (remainingLength > 0) startOffset + remainingLength else -1L

                            body.byteStream().use { inputStream ->
                                FileOutputStream(partFile, isPartial).use { outputStream ->
                                    val buffer = ByteArray(65536)
                                    var totalRead = startOffset
                                    var read: Int
                                    var lastProgressUpdate = 0L

                                    while (inputStream.read(buffer).also { read = it } != -1) {
                                        totalRead += read
                                        outputStream.write(buffer, 0, read)

                                        val now = System.currentTimeMillis()
                                        if (now - lastProgressUpdate > 150) {
                                            lastProgressUpdate = now
                                            val dlPercent = if (totalLength > 0) ((totalRead * 100) / totalLength).toInt().coerceIn(0, 100) else 0
                                            val overallPercent = (dlPercent * 0.10f).toInt().coerceIn(0, 10)
                                            send(RootfsSetupState.Downloading(totalRead, totalLength.coerceAtLeast(1L), overallPercent, dlPercent))
                                        }
                                    }
                                    outputStream.flush()
                                }
                            }
                            if (archiveFile.exists()) archiveFile.delete()
                            if (!partFile.renameTo(archiveFile)) {
                                partFile.copyTo(archiveFile, overwrite = true)
                                partFile.delete()
                            }
                            prefs.edit().remove(KEY_PART_URL).apply()
                            downloaded = true
                            emitLog("Downloaded Ubuntu rootfs (${archiveFile.length() / (1024 * 1024)} MB)")
                        } else {
                            emitLog("Mirror returned HTTP ${response.code}, trying next mirror...")
                        }
                    }
                    if (downloaded) break
                } catch (e: Exception) {
                    emitLog("Mirror interrupted (${e.message}), partial download preserved for resume...")
                    downloadError = e.message
                }
            }

            if (!downloaded || !archiveFile.exists() || archiveFile.length() == 0L) {
                throw IllegalStateException("Failed to download Ubuntu rootfs archive: $downloadError")
            }

            emitLog("Extracting Ubuntu rootfs structure...")
            send(
                RootfsSetupState.Extracting(
                    message = "Extracting Ubuntu filesystem...",
                    progressPercent = 10,
                    logs = logList.toList(),
                    stageTitle = "Extracting Ubuntu Runtime"
                )
            )

            if (rootfsDir.exists()) {
                rootfsDir.deleteRecursively()
            }
            rootfsDir.mkdirs()

            extractTarGzInJava(archiveFile, rootfsDir) { status, percent ->
                val mapped = (10 + (percent * 0.13f)).toInt().coerceIn(10, 23)
                send(
                    RootfsSetupState.Extracting(
                        message = status,
                        progressPercent = mapped,
                        logs = logList.toList(),
                        stageTitle = "Extracting Ubuntu Runtime"
                    )
                )
            }
            archiveFile.delete()

            emitLog("Configuring DNS resolvers, APT sandbox, and system permissions...")
            send(
                RootfsSetupState.Extracting(
                    message = "Configuring system files and permissions...",
                    progressPercent = 24,
                    logs = logList.toList(),
                    stageTitle = "Configuring Linux Environment"
                )
            )
            configureSystemFiles(isInitialSetup = true)

            emitLog("Rootfs setup completed successfully!")
            send(RootfsSetupState.Success(rootfsDir, logList.toList()))

        } catch (e: Exception) {
            Log.e(TAG, "Error installing rootfs", e)
            emitLog("Installation error: ${e.message}")
            send(RootfsSetupState.Error(e.localizedMessage ?: "Failed to install Ubuntu rootfs", logList.toList()))
        }
    }.flowOn(Dispatchers.IO)

    fun ensureSystemFilesConfigured() {
        configureSystemFiles(isInitialSetup = false)
    }

    private fun configureSystemFiles(isInitialSetup: Boolean = false) {
        try {
            val etcDir = File(rootfsDir, "etc").apply { if (!exists()) mkdirs() }
            
            // DNS configuration (Cloudflare, Google, and Android Emulator SLIRP DNS 10.0.2.3)
            val resolvConf = File(etcDir, "resolv.conf")
            resolvConf.writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\nnameserver 10.0.2.3\n")

            // Hosts
            val hosts = File(etcDir, "hosts")
            if (!hosts.exists() || hosts.length() == 0L) {
                hosts.writeText("127.0.0.1 localhost mineserve\n::1 localhost ip6-localhost ip6-loopback\n")
            }

            // Timezone configuration (sync with host device local timezone)
            val deviceTz = try { java.util.TimeZone.getDefault().id.takeIf { it.isNotBlank() } ?: "UTC" } catch (_: Exception) { "UTC" }
            val timezoneFile = File(etcDir, "timezone")
            timezoneFile.writeText("$deviceTz\n")

            val zoneinfoFile = File(rootfsDir, "usr/share/zoneinfo/$deviceTz")
            val localtimeFile = File(etcDir, "localtime")
            if (zoneinfoFile.exists()) {
                try {
                    localtimeFile.delete()
                    zoneinfoFile.copyTo(localtimeFile, overwrite = true)
                } catch (e: Exception) { Log.w(TAG, "Failed to sync localtime", e) }
            }

            // User & Group configuration for mineserve unprivileged user (UID/GID 1000) and _apt user
            val passwdFile = File(etcDir, "passwd")
            if (passwdFile.exists()) {
                val lines = passwdFile.readLines().toMutableList()
                if (lines.none { it.startsWith("root:") }) {
                    lines.add(0, "root:x:0:0:root:/root:/bin/bash")
                }
                if (lines.none { it.startsWith("_apt:") }) {
                    lines.add("_apt:x:42:65534::/nonexistent:/usr/sbin/nologin")
                }
                if (lines.none { it.startsWith("mineserve:") }) {
                    val has1000 = lines.any { it.contains(":1000:1000:") }
                    if (has1000) {
                        val index = lines.indexOfFirst { it.contains(":1000:1000:") }
                        lines[index] = "mineserve:x:1000:1000:MineServe Server User:/home/mineserve:/bin/bash"
                    } else {
                        lines.add("mineserve:x:1000:1000:MineServe Server User:/home/mineserve:/bin/bash")
                    }
                }
                passwdFile.writeText(lines.joinToString("\n") + "\n")
            } else {
                passwdFile.writeText("root:x:0:0:root:/root:/bin/bash\n_apt:x:42:65534::/nonexistent:/usr/sbin/nologin\nmineserve:x:1000:1000:MineServe Server User:/home/mineserve:/bin/bash\n")
            }

            val groupFile = File(etcDir, "group")
            if (groupFile.exists()) {
                val lines = groupFile.readLines().toMutableList()
                if (lines.none { it.startsWith("root:") }) {
                    lines.add(0, "root:x:0:")
                }
                if (lines.none { it.startsWith("nogroup:") }) {
                    lines.add("nogroup:x:65534:")
                }
                if (lines.none { it.startsWith("mineserve:") }) {
                    val has1000 = lines.any { it.contains(":1000:") }
                    if (has1000) {
                        val index = lines.indexOfFirst { it.contains(":1000:") }
                        lines[index] = "mineserve:x:1000:"
                    } else {
                        lines.add("mineserve:x:1000:")
                    }
                }
                groupFile.writeText(lines.joinToString("\n") + "\n")
            } else {
                groupFile.writeText("root:x:0:\nnogroup:x:65534:\nmineserve:x:1000:\n")
            }

            val shadowFile = File(etcDir, "shadow")
            if (shadowFile.exists()) {
                val lines = shadowFile.readLines().toMutableList()
                if (lines.none { it.startsWith("mineserve:") }) {
                    lines.add("mineserve:*:19000:0:99999:7:::")
                    shadowFile.writeText(lines.joinToString("\n") + "\n")
                }
            } else {
                shadowFile.writeText("root:*:19000:0:99999:7:::\nmineserve:*:19000:0:99999:7:::\n")
            }

            if (isInitialSetup) {
                // Clean any stale APT or DPKG lock files during initial rootfs setup only
                // (never delete active lock files during concurrent server startups)
                val staleLocks = listOf(
                    File(rootfsDir, "var/lib/dpkg/lock"),
                    File(rootfsDir, "var/lib/dpkg/lock-frontend"),
                    File(rootfsDir, "var/lib/apt/lists/lock"),
                    File(rootfsDir, "var/cache/apt/archives/lock")
                )
                for (lf in staleLocks) {
                    try {
                        if (lf.exists()) lf.delete()
                    } catch (_: Exception) { /* Ignore stale lockfile cleanup failure */ }
                }
            }

            // Create and permit /home/mineserve
            val homeMineserve = File(rootfsDir, "home/mineserve").apply { if (!exists()) mkdirs() }
            homeMineserve.setReadable(true, false)
            homeMineserve.setWritable(true, false)
            homeMineserve.setExecutable(true, false)

            // Temp directories with open permissions
            val tmpDir = File(rootfsDir, "tmp").apply { if (!exists()) mkdirs() }
            tmpDir.setReadable(true, false)
            tmpDir.setWritable(true, false)
            tmpDir.setExecutable(true, false)

            val varTmpDir = File(rootfsDir, "var/tmp").apply { if (!exists()) mkdirs() }
            varTmpDir.setReadable(true, false)
            varTmpDir.setWritable(true, false)
            varTmpDir.setExecutable(true, false)

            // Servers directory for isolated Minecraft instances
            val serversDir = File(rootfsDir, "servers").apply { if (!exists()) mkdirs() }
            serversDir.setReadable(true, false)
            serversDir.setWritable(true, false)
            serversDir.setExecutable(true, false)

            // APT sandboxing for PRoot
            val aptConfigDir = File(etcDir, "apt/apt.conf.d").apply { if (!exists()) mkdirs() }
            val aptConfig = File(aptConfigDir, "99mineserve")
            aptConfig.writeText(
                "APT::Sandbox::User \"root\";\n" +
                "Dpkg::Use-Pty \"0\";\n" +
                "Acquire::Retries \"3\";\n" +
                "Acquire::http::Pipeline-Depth \"0\";\n" +
                "Acquire::http::No-Cache \"true\";\n" +
                "Acquire::BrokenProxy \"true\";\n" +
                "Acquire::PDiffs \"false\";\n" +
                "Acquire::ForceIPv4 \"true\";\n"
            )

            // DPKG configuration
            val dpkgConfigDir = File(etcDir, "dpkg/dpkg.cfg.d").apply { if (!exists()) mkdirs() }
            val dpkgConfig = File(dpkgConfigDir, "00-mineserve")
            dpkgConfig.writeText("force-unsafe-io\nforce-overwrite\nforce-confold\nforce-confdef\n")

            // Policy-rc.d to prevent service start failures during apt-get in PRoot
            val policyRcd = File(rootfsDir, "usr/sbin/policy-rc.d").apply { parentFile?.mkdirs() }
            policyRcd.writeText("#!/bin/sh\nexit 101\n")
            policyRcd.setExecutable(true, false)
            policyRcd.setReadable(true, false)

            // Ensure /bin/sh and /bin/bash exist and are executable
            val binDir = File(rootfsDir, "bin").apply { if (!exists()) mkdirs() }
            val usrBinDir = File(rootfsDir, "usr/bin").apply { if (!exists()) mkdirs() }

            val binSh = File(binDir, "sh")
            val binBash = File(binDir, "bash")
            val usrBinSh = File(usrBinDir, "sh")
            val usrBinBash = File(usrBinDir, "bash")

            if (!binSh.exists() && usrBinSh.exists()) {
                try { android.system.Os.symlink("/usr/bin/sh", binSh.absolutePath) } catch (e: Exception) { Log.w(TAG, "Failed to create /bin/sh symlink", e) }
            }
            if (!binBash.exists() && usrBinBash.exists()) {
                try { android.system.Os.symlink("/usr/bin/bash", binBash.absolutePath) } catch (e: Exception) { Log.w(TAG, "Failed to create /bin/bash symlink", e) }
            }

            binSh.setExecutable(true, false)
            binBash.setExecutable(true, false)
            usrBinSh.setExecutable(true, false)
            usrBinBash.setExecutable(true, false)

            if (isInitialSetup) {
                fixAllPermissions(rootfsDir)
            }

        } catch (e: Exception) {
            Log.e(TAG, "Failed to configure system files", e)
        }
    }

    private fun fixAllPermissions(dir: File) {
        try {
            dir.listFiles()?.forEach { file ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    try {
                        if (java.nio.file.Files.isSymbolicLink(file.toPath())) return@forEach
                    } catch (_: Exception) { /* Treat unreadable path as non-symlink */ }
                }
                file.setReadable(true, false)
                if (file.isDirectory) {
                    file.setWritable(true, false)
                    file.setExecutable(true, false)
                    fixAllPermissions(file)
                } else {
                    val name = file.name
                    val path = file.absolutePath
                    if (path.contains("/bin/") || path.contains("/sbin/") || path.contains("/lib/") || path.contains("/libexec/") || name.endsWith(".so") || name.contains(".so.") || name.endsWith(".sh")) {
                        file.setExecutable(true, false)
                    }
                }
            }
        } catch (e: Exception) { Log.w(TAG, "Failed to update rootfs permissions", e) }
    }

    private fun extractTarGzInJava(
        tarGzFile: File,
        targetDir: File,
        onProgress: (suspend (String, Int) -> Unit)? = null
    ) {
        val targetCanon = targetDir.canonicalPath
        val targetPrefix = targetCanon + File.separator
        val buffer = ByteArray(512)
        var longName: String? = null
        var extractedFiles = 0
        var lastUpdate = System.currentTimeMillis()

        GZIPInputStream(BufferedInputStream(tarGzFile.inputStream(), 65536)).use { gzipIn ->
            while (true) {
                var bytesRead = 0
                while (bytesRead < 512) {
                    val r = gzipIn.read(buffer, bytesRead, 512 - bytesRead)
                    if (r == -1) break
                    bytesRead += r
                }
                if (bytesRead < 512) break

                var isEmpty = true
                for (i in 0 until 512) {
                    if (buffer[i] != 0.toByte()) {
                        isEmpty = false
                        break
                    }
                }
                if (isEmpty) break

                val rawName = String(buffer, 0, 100, Charsets.US_ASCII).trimEnd('\u0000', ' ')
                val prefix = String(buffer, 345, 155, Charsets.US_ASCII).trimEnd('\u0000', ' ')
                val typeFlag = buffer[156].toInt().toChar()
                val size = parseOctal(buffer, 124, 12)

                var entryName = longName ?: if (prefix.isNotEmpty()) "$prefix/$rawName" else rawName
                longName = null

                if (entryName.isEmpty()) {
                    skipBytes(gzipIn, size)
                    continue
                }

                if (typeFlag == 'L') {
                    val nameBytes = ByteArray(size.toInt())
                    readFully(gzipIn, nameBytes)
                    longName = String(nameBytes, Charsets.UTF_8).trimEnd('\u0000', ' ', '\n', '\r')
                    val remainder = (512 - (size % 512)) % 512
                    if (remainder > 0) skipBytes(gzipIn, remainder)
                    continue
                }

                if (entryName.startsWith("/")) {
                    entryName = entryName.substring(1)
                }

                val destFile = File(targetDir, entryName)
                val destCanon = destFile.canonicalPath
                if (destCanon != targetCanon && !destCanon.startsWith(targetPrefix)) {
                    throw SecurityException("Tar entry is outside target directory: $entryName")
                }
                extractedFiles++

                val now = System.currentTimeMillis()
                if (onProgress != null && now - lastUpdate > 100) {
                    lastUpdate = now
                    val fileName = entryName.takeLast(30)
                    val percent = ((extractedFiles * 100) / 12000).coerceIn(0, 95)
                    kotlinx.coroutines.runBlocking {
                        onProgress("Extracting: $fileName", percent)
                    }
                }

                when (typeFlag) {
                    '5' -> { // Directory
                        destFile.mkdirs()
                        destFile.setReadable(true, false)
                        destFile.setWritable(true, false)
                        destFile.setExecutable(true, false)
                        skipBytes(gzipIn, (512 - (size % 512)) % 512)
                    }

                    '0', '\u0000' -> { // Regular file
                        destFile.parentFile?.apply {
                            mkdirs()
                            setReadable(true, false)
                            setWritable(true, false)
                            setExecutable(true, false)
                        }
                        FileOutputStream(destFile).use { out ->
                            copyBytes(gzipIn, out, size)
                        }
                        destFile.setReadable(true, false)
                        val mode = parseOctal(buffer, 100, 8)
                        val isExec = entryName.contains("bin/") ||
                                entryName.endsWith(".sh") ||
                                entryName.contains("lib/") ||
                                entryName.contains(".so") ||
                                entryName.contains("libexec/") ||
                                (mode and 73L != 0L) // 0111 in octal
                        if (isExec) {
                            destFile.setExecutable(true, false)
                        }
                        val remainder = (512 - (size % 512)) % 512
                        if (remainder > 0) skipBytes(gzipIn, remainder)
                    }

                    '1', '2' -> { // Symlink / Hardlink
                        destFile.parentFile?.mkdirs()
                        val rawLink = String(buffer, 157, 100, Charsets.US_ASCII).trimEnd('\u0000', ' ')
                        if (rawLink.isNotEmpty()) {
                            val isTopLevel = (destFile.parentFile?.absolutePath == targetDir.absolutePath)
                            val isAbsoluteRootfsPath = rawLink.startsWith("usr/") || rawLink.startsWith("etc/") || rawLink.startsWith("var/") || rawLink.startsWith("opt/")
                            val linkTarget = if (!isTopLevel && isAbsoluteRootfsPath) "/$rawLink" else rawLink
                            try {
                                if (destFile.exists()) {
                                    destFile.delete()
                                }
                                android.system.Os.symlink(linkTarget, destFile.absolutePath)
                            } catch (e: Exception) {
                                Log.w(TAG, "Symlink creation for ${destFile.name} -> $linkTarget: ${e.message}")
                            }
                        }
                        val remainder = (512 - (size % 512)) % 512
                        if (remainder > 0) skipBytes(gzipIn, remainder)
                    }

                    else -> {
                        val remainder = (512 - (size % 512)) % 512
                        skipBytes(gzipIn, size + remainder)
                    }
                }
            }
        }
    }

    private fun parseOctal(buffer: ByteArray, offset: Int, length: Int): Long {
        var result = 0L
        val end = offset + length
        for (i in offset until end) {
            val b = buffer[i].toInt() and 0xFF
            if (b == 0 || b == ' '.code) continue
            if (b in '0'.code..'7'.code) {
                result = (result shl 3) + (b - '0'.code)
            }
        }
        return result
    }

    private fun readFully(input: InputStream, buffer: ByteArray) {
        var read = 0
        while (read < buffer.size) {
            val r = input.read(buffer, read, buffer.size - read)
            if (r == -1) break
            read += r
        }
    }

    private fun copyBytes(input: InputStream, output: FileOutputStream, count: Long) {
        var remaining = count
        val buf = ByteArray(16384)
        while (remaining > 0) {
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val r = input.read(buf, 0, toRead)
            if (r == -1) break
            output.write(buf, 0, r)
            remaining -= r
        }
    }

    private fun skipBytes(input: InputStream, count: Long) {
        var remaining = count
        val buf = ByteArray(16384)
        while (remaining > 0) {
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val r = input.read(buf, 0, toRead)
            if (r == -1) break
            remaining -= r
        }
    }
}
