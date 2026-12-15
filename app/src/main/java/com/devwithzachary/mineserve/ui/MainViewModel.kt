package com.devwithzachary.mineserve.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.devwithzachary.mineserve.BuildConfig
import com.devwithzachary.mineserve.api.GitHubRelease
import com.devwithzachary.mineserve.api.GitHubUpdateChecker
import com.devwithzachary.mineserve.api.UpdateCheckResult
import com.devwithzachary.mineserve.backup.cloud.CloudBackupManager
import com.devwithzachary.mineserve.cloud.CloudBackupItem
import com.devwithzachary.mineserve.engine.JavaInstallState
import com.devwithzachary.mineserve.engine.JavaRuntimeManager
import com.devwithzachary.mineserve.engine.PRootEngine
import com.devwithzachary.mineserve.engine.RootfsManager
import com.devwithzachary.mineserve.engine.RootfsSetupState
import com.devwithzachary.mineserve.engine.ServerProcessManager
import com.devwithzachary.mineserve.engine.ServerSchedulerManager
import com.devwithzachary.mineserve.engine.ServerSoftwareManager
import com.devwithzachary.mineserve.modpack.ModpackIndex
import com.devwithzachary.mineserve.modpack.ModpackInstallProgress
import com.devwithzachary.mineserve.modpack.ModpackInstaller
import com.devwithzachary.mineserve.model.BackupEntry
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.PluginModEntry
import com.devwithzachary.mineserve.model.ServerBuildInfo
import com.devwithzachary.mineserve.model.ServerMetrics
import com.devwithzachary.mineserve.model.ServerPlayerLists
import com.devwithzachary.mineserve.model.ServerProperties
import com.devwithzachary.mineserve.model.ServerStatus
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.net.PortConflictCheckResult
import com.devwithzachary.mineserve.net.PreFlightPortChecker
import com.devwithzachary.mineserve.repository.BackupRepository
import com.devwithzachary.mineserve.repository.PluginRepository
import com.devwithzachary.mineserve.repository.ServerRepository
import com.devwithzachary.mineserve.repository.ThemePreferences
import com.devwithzachary.mineserve.repository.UpdatePreferences
import com.devwithzachary.mineserve.designsystem.theme.ThemeMode
import com.devwithzachary.mineserve.service.MineServeForegroundService
import com.devwithzachary.mineserve.tunnel.TunnelManager
import com.devwithzachary.mineserve.tunnel.TunnelState
import com.devwithzachary.mineserve.util.ContentUploadValidator
import com.devwithzachary.mineserve.util.ContentValidationResult
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PendingAndroidContentUpload(
    val serverId: String,
    val serverLabel: String,
    val stagedFile: File,
    val originalFileName: String,
    val isMod: Boolean,
    val validation: ContentValidationResult,
    val onResult: (Boolean) -> Unit
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "MainViewModel"
    }

    val pRootEngine = PRootEngine(application)
    val rootfsManager = RootfsManager(application, pRootEngine)
    val javaRuntimeManager = JavaRuntimeManager(application, pRootEngine)
    val processManager = ServerProcessManager.getInstance(application, pRootEngine, javaRuntimeManager)
    val serverRepository = ServerRepository(application, pRootEngine)
    val backupRepository = BackupRepository(application)
    val pluginRepository = PluginRepository()
    val serverSoftwareManager = ServerSoftwareManager(serverRepository, backupRepository, processManager, application)
    val tunnelManager = TunnelManager.getInstance(application)
    val cloudManager = com.devwithzachary.mineserve.cloud.MineServeCloudManager.getInstance(application)
    val updateChecker = GitHubUpdateChecker()
    val updatePreferences = UpdatePreferences(application)
    val themePreferences = ThemePreferences(application)
    val schedulerManager = ServerSchedulerManager.getInstance(application, serverRepository, backupRepository)
    val webAdminManager = com.devwithzachary.mineserve.admin.web.WebAdminManager.getInstance(
        application,
        serverRepository,
        processManager,
        serverSoftwareManager,
        backupRepository,
        pluginRepository,
        tunnelManager,
        com.devwithzachary.mineserve.net.portforward.PortForwardManager.getInstance(application)
    )

    val servers: StateFlow<List<MinecraftServer>> = serverRepository.servers
    val serverStatuses: StateFlow<Map<String, ServerStatus>> = processManager.serverStatuses
    val serverMetrics: StateFlow<Map<String, ServerMetrics>> = processManager.serverMetrics
    val refreshTriggers: StateFlow<Map<String, Long>> = processManager.refreshTriggers
    val tunnelStates: StateFlow<Map<String, TunnelState>> = tunnelManager.tunnelStates
    val webAdminState: StateFlow<com.devwithzachary.mineserve.admin.web.WebAdminState> = webAdminManager.state
    val webAdminConfig: StateFlow<com.devwithzachary.mineserve.admin.web.WebAdminConfig> = webAdminManager.config
    val cloudState: StateFlow<com.devwithzachary.mineserve.cloud.CloudAccountState> = cloudManager.state

    private val _isCheckGitHubUpdatesEnabled = MutableStateFlow(updatePreferences.isCheckGitHubUpdatesEnabled)
    val isCheckGitHubUpdatesEnabled: StateFlow<Boolean> = _isCheckGitHubUpdatesEnabled.asStateFlow()

    private val _isShowWhatsNewOnUpdateEnabled = MutableStateFlow(updatePreferences.isShowWhatsNewOnUpdateEnabled)
    val isShowWhatsNewOnUpdateEnabled: StateFlow<Boolean> = _isShowWhatsNewOnUpdateEnabled.asStateFlow()

    private val _themeMode = MutableStateFlow(themePreferences.themeMode)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _useDynamicColor = MutableStateFlow(themePreferences.useDynamicColor)
    val useDynamicColor: StateFlow<Boolean> = _useDynamicColor.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        themePreferences.themeMode = mode
        _themeMode.value = mode
    }

    fun setUseDynamicColor(enabled: Boolean) {
        themePreferences.useDynamicColor = enabled
        _useDynamicColor.value = enabled
    }

    private val _availableUpdate = MutableStateFlow<GitHubRelease?>(null)
    val availableUpdate: StateFlow<GitHubRelease?> = _availableUpdate.asStateFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    val isCheckingUpdate: StateFlow<Boolean> = _isCheckingUpdate.asStateFlow()

    private val _updateCheckStatus = MutableStateFlow<String?>(null)
    val updateCheckStatus: StateFlow<String?> = _updateCheckStatus.asStateFlow()

    val isRootfsInstalled: StateFlow<Boolean> = rootfsManager.isInstalledState
    val rootfsSetupState: StateFlow<RootfsSetupState> = rootfsManager.setupState

    private val _installingJavaVersion = MutableStateFlow<Int?>(null)
    val installingJavaVersion: StateFlow<Int?> = _installingJavaVersion.asStateFlow()

    private val _javaInstallError = MutableStateFlow<String?>(null)
    val javaInstallError: StateFlow<String?> = _javaInstallError.asStateFlow()

    private val _pendingPortConflict = MutableStateFlow<PortConflictCheckResult?>(null)
    val pendingPortConflict: StateFlow<PortConflictCheckResult?> = _pendingPortConflict.asStateFlow()

    private val _pendingContentUpload = MutableStateFlow<PendingAndroidContentUpload?>(null)
    val pendingContentUpload: StateFlow<PendingAndroidContentUpload?> = _pendingContentUpload.asStateFlow()

    private val _storageUsedMb = MutableStateFlow(0L)
    val storageUsedMb: StateFlow<Long> = _storageUsedMb.asStateFlow()

    private val _serverPropertiesMap = MutableStateFlow<Map<String, ServerProperties>>(emptyMap())
    val serverPropertiesMap: StateFlow<Map<String, ServerProperties>> = _serverPropertiesMap.asStateFlow()

    private val _serverBackupsMap = MutableStateFlow<Map<String, List<BackupEntry>>>(emptyMap())
    val serverBackupsMap: StateFlow<Map<String, List<BackupEntry>>> = _serverBackupsMap.asStateFlow()

    private val _serverPluginsMap = MutableStateFlow<Map<String, List<PluginModEntry>>>(emptyMap())
    val serverPluginsMap: StateFlow<Map<String, List<PluginModEntry>>> = _serverPluginsMap.asStateFlow()

    private val _serverStorageMap = MutableStateFlow<Map<String, Long>>(emptyMap())
    val serverStorageMap: StateFlow<Map<String, Long>> = _serverStorageMap.asStateFlow()

    init {
        // Connect background foreground service callbacks
        MineServeForegroundService.onStopAllServersRequested = {
            for ((id, status) in processManager.serverStatuses.value) {
                if (status == ServerStatus.RUNNING || status == ServerStatus.STARTING) {
                    processManager.stopServer(id)
                }
            }
        }

        MineServeForegroundService.activeServerInfoProvider = {
            val count = processManager.getAnyRunningServerCount()
            if (count > 0) "$count Minecraft server(s) running" else "Server engine idle"
        }

        schedulerManager.processManagerProvider = { processManager }
        schedulerManager.startServerCallback = { server: MinecraftServer -> startServer(server) }
        schedulerManager.start()

        processManager.onServerWakeRequested = { server: MinecraftServer ->
            startServer(server)
        }

        refreshData()

        if (rootfsManager.hasIncompleteSetup() && (BuildConfig.IS_PLAY_STORE || rootfsManager.hasExternalDownloadConsent())) {
            startRootfsSetup(forceReinstall = false, recordConsent = false)
        }

        if (!BuildConfig.IS_PLAY_STORE && updatePreferences.isCheckGitHubUpdatesEnabled) {
            checkForGitHubUpdates(isManual = false)
        }
    }

    fun refreshData() {
        viewModelScope.launch {
            val loaded = serverRepository.loadServers()
            for (s in loaded) {
                loadServerDetails(s.id)
            }
            rootfsManager.refreshInstalledState()
            _storageUsedMb.value = rootfsManager.getStorageUsedMb()
        }
    }

    fun loadServerDetails(serverId: String) {
        viewModelScope.launch {
            val serverDir = serverRepository.getServerDirectory(serverId)
            val props = serverRepository.loadServerProperties(serverId)
            val backups = backupRepository.listBackups(serverDir)
            val plugins = pluginRepository.listPluginsAndMods(serverDir)
            val storageBytes = serverRepository.getServerStorageBytes(serverId)

            val pMap = _serverPropertiesMap.value.toMutableMap()
            pMap[serverId] = props
            _serverPropertiesMap.value = pMap

            val bMap = _serverBackupsMap.value.toMutableMap()
            bMap[serverId] = backups
            _serverBackupsMap.value = bMap

            val plMap = _serverPluginsMap.value.toMutableMap()
            plMap[serverId] = plugins
            _serverPluginsMap.value = plMap

            val sMap = _serverStorageMap.value.toMutableMap()
            sMap[serverId] = storageBytes
            _serverStorageMap.value = sMap
        }
    }

    fun startRootfsSetup(forceReinstall: Boolean = false, recordConsent: Boolean = true) {
        if (recordConsent) {
            rootfsManager.recordExternalDownloadConsent()
        }
        viewModelScope.launch {
            rootfsManager.performRootfsSetup(javaRuntimeManager, forceReinstall = forceReinstall) {
                refreshData()
            }
        }
    }

    fun importLocalRootfs(uri: Uri) {
        viewModelScope.launch {
            rootfsManager.importLocalRootfs(uri, javaRuntimeManager) {
                refreshData()
            }
        }
    }

    fun installJava(version: Int = 21) {
        viewModelScope.launch {
            _installingJavaVersion.value = version
            _javaInstallError.value = null
            javaRuntimeManager.installJava(version).collect { state ->
                when (state) {
                    is JavaInstallState.Success -> {
                        Log.d(TAG, "Java $version installed successfully")
                        _installingJavaVersion.value = null
                        _javaInstallError.value = null
                        refreshData()
                    }
                    is JavaInstallState.Error -> {
                        Log.e(TAG, "Java $version install failed: ${state.errorMessage}")
                        _installingJavaVersion.value = null
                        _javaInstallError.value = "Java $version installation failed: ${state.errorMessage}"
                    }
                    else -> {}
                }
            }
        }
    }

    fun startServer(server: MinecraftServer) {
        val freshServer = servers.value.firstOrNull { it.id == server.id } ?: server
        Log.d(TAG, "startServer: requested start for server ${freshServer.name} (${freshServer.id})")
        val serverDir = serverRepository.getServerDirectory(freshServer.id)
        MineServeForegroundService.start(getApplication())
        processManager.startServer(freshServer, serverDir)
    }

    fun requestStartServer(server: MinecraftServer) {
        viewModelScope.launch(Dispatchers.IO) {
            val freshServer = servers.value.firstOrNull { it.id == server.id } ?: server
            val result = PreFlightPortChecker.check(
                server = freshServer,
                allServers = servers.value,
                statuses = serverStatuses.value
            )
            if (result.hasConflict) {
                _pendingPortConflict.value = result
            } else {
                startServer(freshServer)
            }
        }
    }

    fun dismissPortConflict() {
        _pendingPortConflict.value = null
    }

    fun forceStartFromPortConflict(serverId: String) {
        _pendingPortConflict.value = null
        val freshServer = servers.value.firstOrNull { it.id == serverId } ?: return
        startServer(freshServer)
    }

    fun changePortAndStart(serverId: String, newPort: Int) {
        if (newPort !in 1..65535) return
        viewModelScope.launch(Dispatchers.IO) {
            val freshServer = servers.value.firstOrNull { it.id == serverId } ?: return@launch
            val updated = freshServer.copy(port = newPort)
            serverRepository.updateServer(updated)
            val props = serverRepository.loadServerProperties(serverId)
            serverRepository.saveServerProperties(serverId, props.copy(serverPort = newPort))
            refreshData()
            loadServerDetails(serverId)
            _pendingPortConflict.value = null
            requestStartServer(updated)
        }
    }

    fun stopServer(serverId: String) {
        processManager.stopServer(serverId)
    }

    fun sendCommand(serverId: String, command: String) {
        processManager.sendCommand(serverId, command)
    }

    fun resizeTerminal(serverId: String, cols: Int, rows: Int) {
        processManager.resizeTerminal(serverId, cols, rows)
    }

    suspend fun downloadAndCreateServer(
        name: String,
        type: ServerType,
        version: String,
        port: Int,
        ramMb: Int,
        motd: String,
        eulaAccepted: Boolean = false,
        localJarUri: Uri? = null,
        onProgress: (String, Int) -> Unit
    ): MinecraftServer? = withContext(Dispatchers.IO) {
        var createdServerId: String? = null
        try {
            val buildInfo = if (localJarUri == null) {
                onProgress("Resolving download URL for ${type.displayName} $version...", 10)
                serverSoftwareManager.resolveLatestBuild(type, version)
            } else {
                onProgress("Preparing local server file...", 10)
                null
            }
            val jarUrl = buildInfo?.second

            val isInstaller = type == ServerType.NEOFORGE || type == ServerType.FORGE
            val jarFileName = when {
                isInstaller -> "installer.jar"
                type == ServerType.BEDROCK_BDS -> "bedrock_server"
                else -> "server.jar"
            }
            val server = serverRepository.createServer(
                name = name,
                type = type,
                version = version,
                port = port,
                ramMb = ramMb,
                motd = motd,
                jarFileName = jarFileName,
                serverBuild = buildInfo?.first,
                eulaAccepted = eulaAccepted || type.isBedrockNative
            )
            createdServerId = server.id

            val serverDir = serverRepository.getServerDirectory(server.id)
            serverSoftwareManager.provisionServerSoftware(server, serverDir, jarUrl, localJarUri, onProgress)

            onProgress("Server created successfully!", 100)
            loadServerDetails(server.id)
            server
        } catch (e: Exception) {
            Log.e(TAG, "Error creating server", e)
            createdServerId?.let { id ->
                runCatching { serverRepository.deleteServer(id) }
            }
            null
        }
    }

    suspend fun resolveLatestBuild(type: ServerType, version: String): Pair<String, String>? =
        serverSoftwareManager.resolveLatestBuild(type, version)

    suspend fun fetchAvailableVersionsForServer(type: ServerType): List<String> =
        serverSoftwareManager.fetchAvailableVersionsForServer(type)

    suspend fun checkForServerBuildUpdate(server: MinecraftServer): ServerBuildInfo? =
        serverSoftwareManager.checkForServerBuildUpdate(server)

    suspend fun updateServerBuild(
        serverId: String,
        createBackup: Boolean,
        onProgress: (String, Int) -> Unit
    ): Boolean {
        val server = servers.value.firstOrNull { it.id == serverId } ?: return false
        val success = serverSoftwareManager.updateServerBuild(server, createBackup, onProgress)
        if (success) {
            loadServerDetails(serverId)
            refreshData()
        }
        return success
    }

    suspend fun upgradeServerVersion(
        serverId: String,
        newVersion: String,
        createBackup: Boolean,
        onProgress: (String, Int) -> Unit
    ): Boolean {
        val server = servers.value.firstOrNull { it.id == serverId } ?: return false
        val success = serverSoftwareManager.upgradeServerVersion(server, newVersion, createBackup, onProgress)
        if (success) {
            loadServerDetails(serverId)
            refreshData()
        }
        return success
    }

    fun handleCloudAuthUri(uri: Uri?, onResult: (Boolean) -> Unit = {}) {
        if (uri == null || uri.scheme != "mineserve" || uri.host != "auth") return
        viewModelScope.launch {
            val ok = cloudManager.handleAuthDeepLink(uri)
            onResult(ok)
        }
    }

    fun refreshCloudAccount() {
        viewModelScope.launch {
            cloudManager.refreshProfile()
        }
    }

    fun signOutCloudAccount() {
        cloudManager.signOut()
    }

    fun requestCloudOtp(email: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            val result = cloudManager.requestEmailOtp(email)
            withContext(Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    fun verifyCloudOtp(email: String, code: String, onResult: (Result<com.devwithzachary.mineserve.cloud.CloudAccountProfile>) -> Unit) {
        viewModelScope.launch {
            val result = cloudManager.verifyEmailOtp(email, code)
            withContext(Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    fun verifyGooglePlayPurchase(
        purchaseToken: String,
        productId: String,
        basePlanId: String?,
        onResult: (Result<com.devwithzachary.mineserve.cloud.CloudAccountProfile>) -> Unit
    ) {
        viewModelScope.launch {
            val result = cloudManager.verifyGooglePlayPurchase(purchaseToken, productId, basePlanId)
            withContext(Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    fun deleteServer(serverId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            processManager.forceStopAndCleanup(serverId)
            serverRepository.deleteServer(serverId)
            refreshData()
            withContext(Dispatchers.Main) {
                onDeleted()
            }
        }
    }

    fun saveProperties(serverId: String, properties: ServerProperties) {
        viewModelScope.launch {
            serverRepository.saveServerProperties(serverId, properties)
            loadServerDetails(serverId)
        }
    }

    suspend fun loadPlayerLists(serverId: String): ServerPlayerLists {
        return serverRepository.loadPlayerLists(serverId)
    }

    suspend fun addWhitelistPlayer(serverId: String, name: String): Boolean {
        if (processManager.isServerRunning(serverId)) {
            sendCommand(serverId, "whitelist add $name")
            sendCommand(serverId, "whitelist reload")
        }
        return serverRepository.addWhitelistPlayer(serverId, name)
    }

    suspend fun removeWhitelistPlayer(serverId: String, name: String): Boolean {
        if (processManager.isServerRunning(serverId)) {
            sendCommand(serverId, "whitelist remove $name")
            sendCommand(serverId, "whitelist reload")
        }
        return serverRepository.removeWhitelistPlayer(serverId, name)
    }

    suspend fun addOp(serverId: String, name: String, level: Int = 4): Boolean {
        if (processManager.isServerRunning(serverId)) {
            sendCommand(serverId, "op $name")
        }
        return serverRepository.addOp(serverId, name, level)
    }

    suspend fun removeOp(serverId: String, name: String): Boolean {
        if (processManager.isServerRunning(serverId)) {
            sendCommand(serverId, "deop $name")
        }
        return serverRepository.removeOp(serverId, name)
    }

    suspend fun addBannedPlayer(serverId: String, name: String, reason: String = "Banned by an operator."): Boolean {
        if (processManager.isServerRunning(serverId)) {
            val cmd = if (reason.isNotBlank()) "ban $name $reason" else "ban $name"
            sendCommand(serverId, cmd)
        }
        return serverRepository.addBannedPlayer(serverId, name, reason.ifBlank { "Banned by an operator." })
    }

    suspend fun removeBannedPlayer(serverId: String, name: String): Boolean {
        if (processManager.isServerRunning(serverId)) {
            sendCommand(serverId, "pardon $name")
        }
        return serverRepository.removeBannedPlayer(serverId, name)
    }

    suspend fun addBannedIp(serverId: String, ip: String, reason: String = "Banned by an operator."): Boolean {
        if (processManager.isServerRunning(serverId)) {
            val cmd = if (reason.isNotBlank()) "ban-ip $ip $reason" else "ban-ip $ip"
            sendCommand(serverId, cmd)
        }
        return serverRepository.addBannedIp(serverId, ip, reason.ifBlank { "Banned by an operator." })
    }

    suspend fun removeBannedIp(serverId: String, ip: String): Boolean {
        if (processManager.isServerRunning(serverId)) {
            sendCommand(serverId, "pardon-ip $ip")
        }
        return serverRepository.removeBannedIp(serverId, ip)
    }

    suspend fun listDirectory(serverId: String, relativePath: String = ""): List<com.devwithzachary.mineserve.model.FileEntry> {
        return serverRepository.listDirectory(serverId, relativePath)
    }

    suspend fun createFile(serverId: String, relativePath: String, fileName: String, content: String = ""): Boolean {
        val success = serverRepository.createFile(serverId, relativePath, fileName, content)
        if (success) loadServerDetails(serverId)
        return success
    }

    suspend fun createDirectory(serverId: String, relativePath: String, dirName: String): Boolean {
        val success = serverRepository.createDirectory(serverId, relativePath, dirName)
        if (success) loadServerDetails(serverId)
        return success
    }

    suspend fun deleteFile(serverId: String, relativePath: String): Boolean {
        val success = serverRepository.deleteFileOrDirectory(serverId, relativePath)
        if (success) loadServerDetails(serverId)
        return success
    }

    suspend fun renameFile(serverId: String, relativePath: String, newName: String): Boolean {
        val success = serverRepository.renameFileOrDirectory(serverId, relativePath, newName)
        if (success) loadServerDetails(serverId)
        return success
    }

    suspend fun duplicateFile(serverId: String, relativePath: String): Boolean {
        val success = serverRepository.duplicateFile(serverId, relativePath)
        if (success) loadServerDetails(serverId)
        return success
    }

    suspend fun readFile(serverId: String, relativePath: String): String {
        return serverRepository.readFile(serverId, relativePath)
    }

    suspend fun writeFile(serverId: String, relativePath: String, content: String): Boolean {
        val success = serverRepository.writeFile(serverId, relativePath, content)
        if (success && (relativePath == "server.properties" || relativePath.endsWith("/server.properties"))) {
            loadServerDetails(serverId)
        }
        return success
    }

    suspend fun importFile(serverId: String, relativePath: String, uri: android.net.Uri): Boolean {
        val success = serverRepository.importFile(serverId, relativePath, uri)
        if (success) loadServerDetails(serverId)
        return success
    }

    suspend fun exportFile(serverId: String, relativePath: String): Boolean {
        return serverRepository.exportFileToDownloads(serverId, relativePath)
    }

    suspend fun unzipFile(
        serverId: String,
        relativePath: String,
        destinationPath: String = "",
        deleteZipAfter: Boolean = false
    ): Result<Int> {
        val result = serverRepository.unzipFile(serverId, relativePath, destinationPath, deleteZipAfter)
        if (result.isSuccess) {
            loadServerDetails(serverId)
        }
        return result
    }

    suspend fun searchFiles(serverId: String, query: String): List<com.devwithzachary.mineserve.model.FileEntry> {
        return serverRepository.searchFiles(serverId, query)
    }

    suspend fun analyzeCrash(serverId: String): com.devwithzachary.mineserve.model.CrashDiagnosticReport? {
        val serverDir = serverRepository.getServerDirectory(serverId)
        return com.devwithzachary.mineserve.engine.CrashLogAnalyzer.analyzeServer(serverDir)
    }

    suspend fun applyQuickFix(serverId: String, action: com.devwithzachary.mineserve.model.QuickFixAction): Boolean {
        val serverDir = serverRepository.getServerDirectory(serverId)
        val currentServer = servers.value.firstOrNull { it.id == serverId } ?: return false

        return when (action.actionType) {
            com.devwithzachary.mineserve.model.QuickFixType.ACCEPT_EULA -> {
                val eulaFile = File(serverDir, "eula.txt")
                try {
                    eulaFile.writeText("eula=true\n# Accepted via MineServe Quick Fix\n")
                    true
                } catch (e: Exception) {
                    false
                }
            }
            com.devwithzachary.mineserve.model.QuickFixType.CHANGE_JAVA_VERSION -> {
                val newVer = action.payload.toIntOrNull() ?: 21
                updateServer(currentServer.copy(javaVersion = newVer))
                true
            }
            com.devwithzachary.mineserve.model.QuickFixType.INCREASE_RAM -> {
                val newRam = action.payload.toIntOrNull() ?: 3072
                updateServer(currentServer.copy(allocatedRamMb = newRam))
                true
            }
            com.devwithzachary.mineserve.model.QuickFixType.CHANGE_PORT -> {
                val candidate = com.devwithzachary.mineserve.model.findNextAvailablePort(servers.value)
                updateServer(currentServer.copy(port = candidate))
                true
            }
            com.devwithzachary.mineserve.model.QuickFixType.DELETE_FILE -> {
                if (action.payload.isNotBlank()) {
                    deleteFile(serverId, action.payload)
                } else false
            }
            com.devwithzachary.mineserve.model.QuickFixType.OPEN_FILE_EDITOR -> true
        }
    }

    fun createBackup(serverId: String, isWorldOnly: Boolean, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val serverDir = serverRepository.getServerDirectory(serverId)
            val result = backupRepository.createBackup(serverDir, isWorldOnly)
            if (result != null) {
                val server = servers.value.firstOrNull { it.id == serverId }
                if (server != null) {
                    com.devwithzachary.mineserve.net.discord.DiscordWebhookClient.notifyBackupCompleted(
                        server,
                        if (isWorldOnly) "World Backup" else "Full Server Backup",
                        result.fileName
                    )
                    if (server.cloudBackupConfig.enabled && server.cloudBackupConfig.autoSyncOnBackup) {
                        val backupFile = File(File(serverDir, "backups"), result.fileName)
                        CloudBackupManager.getInstance(getApplication()).syncBackupAsync(
                            backupFile,
                            server.cloudBackupConfig,
                            server.id
                        ) { res ->
                            if (res.isSuccess && server.cloudBackupConfig.provider == com.devwithzachary.mineserve.backup.cloud.CloudProviderType.MINESERVE_CLOUD) {
                                loadCloudBackups(serverId)
                                viewModelScope.launch { cloudManager.refreshProfile() }
                            }
                        }
                    }
                }
            }
            loadServerDetails(serverId)
            withContext(Dispatchers.Main) {
                onResult(result != null)
            }
        }
    }

    private val _cloudBackups = MutableStateFlow<List<CloudBackupItem>>(emptyList())
    val cloudBackups: StateFlow<List<CloudBackupItem>> = _cloudBackups.asStateFlow()

    private val _cloudBackupsLoading = MutableStateFlow(false)
    val cloudBackupsLoading: StateFlow<Boolean> = _cloudBackupsLoading.asStateFlow()

    fun loadCloudBackups(serverId: String) {
        if (!cloudManager.state.value.isLinked) {
            _cloudBackups.value = emptyList()
            return
        }
        viewModelScope.launch {
            _cloudBackupsLoading.value = true
            val result = cloudManager.listCloudBackups(serverId)
            result.onSuccess { items ->
                _cloudBackups.value = items
            }
            _cloudBackupsLoading.value = false
        }
    }

    fun restoreCloudBackup(
        serverId: String,
        item: CloudBackupItem,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val serverDir = serverRepository.getServerDirectory(serverId)
            val destFile = File(File(serverDir, "backups"), item.fileName)
            val dlResult = cloudManager.downloadCloudBackup(item.backupId, destFile)
            val finalResult = dlResult.fold(
                onSuccess = { file ->
                    val ok = backupRepository.restoreBackup(serverDir, file)
                    loadServerDetails(serverId)
                    if (ok) Result.success(Unit)
                    else Result.failure(IllegalStateException("Failed to extract downloaded backup."))
                },
                onFailure = { err -> Result.failure(err) }
            )
            withContext(Dispatchers.Main) {
                onResult(finalResult)
            }
        }
    }

    fun deleteCloudBackup(
        serverId: String,
        backupId: String,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = cloudManager.deleteCloudBackup(backupId)
            if (res.isSuccess) {
                loadCloudBackups(serverId)
            }
            withContext(Dispatchers.Main) {
                onResult(res)
            }
        }
    }

    fun syncBackupToCloud(serverId: String, backup: BackupEntry, onResult: (Result<String>) -> Unit = {}) {
        viewModelScope.launch {
            val serverDir = serverRepository.getServerDirectory(serverId)
            val backupFile = File(File(serverDir, "backups"), backup.fileName)
            val server = servers.value.firstOrNull { it.id == serverId }
            if (server != null) {
                CloudBackupManager.getInstance(getApplication()).syncBackupAsync(
                    backupFile,
                    server.cloudBackupConfig,
                    server.id
                ) { res ->
                    if (res.isSuccess && server.cloudBackupConfig.provider == com.devwithzachary.mineserve.backup.cloud.CloudProviderType.MINESERVE_CLOUD) {
                        loadCloudBackups(serverId)
                        viewModelScope.launch { cloudManager.refreshProfile() }
                    }
                    viewModelScope.launch(Dispatchers.Main) {
                        onResult(res)
                    }
                }
            } else {
                withContext(Dispatchers.Main) {
                    onResult(Result.failure(IllegalStateException("Server not found")))
                }
            }
        }
    }

    fun importModpack(
        server: MinecraftServer,
        uri: Uri,
        onProgress: (ModpackInstallProgress) -> Unit,
        onResult: (Result<ModpackIndex>) -> Unit
    ) {
        viewModelScope.launch {
            val serverDir = serverRepository.getServerDirectory(server.id)
            val installer = ModpackInstaller()
            val result = installer.installModpack(getApplication(), uri, serverDir) { progress ->
                viewModelScope.launch(Dispatchers.Main) {
                    onProgress(progress)
                }
            }
            loadServerDetails(server.id)
            withContext(Dispatchers.Main) {
                onResult(result)
            }
        }
    }

    fun restoreBackup(serverId: String, backup: BackupEntry, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val serverDir = serverRepository.getServerDirectory(serverId)
            val backupFile = File(File(serverDir, "backups"), backup.fileName)
            val success = backupRepository.restoreBackup(serverDir, backupFile)
            loadServerDetails(serverId)
            withContext(Dispatchers.Main) {
                onResult(success)
            }
        }
    }

    fun exportBackup(backup: BackupEntry, onResult: (String?) -> Unit = {}) {
        viewModelScope.launch {
            val serverDir = serverRepository.getServerDirectory(backup.serverId)
            val backupFile = File(File(serverDir, "backups"), backup.fileName)
            val path = backupRepository.exportBackupToDownloads(backupFile)
            withContext(Dispatchers.Main) {
                onResult(path)
            }
        }
    }

    fun getBackupShareIntent(backup: BackupEntry): Intent? {
        val serverDir = serverRepository.getServerDirectory(backup.serverId)
        val backupFile = File(File(serverDir, "backups"), backup.fileName)
        return backupRepository.getShareIntent(backupFile)
    }

    fun deleteBackup(serverId: String, backup: BackupEntry, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val serverDir = serverRepository.getServerDirectory(serverId)
            val backupFile = File(File(serverDir, "backups"), backup.fileName)
            val success = backupRepository.deleteBackup(backupFile)
            loadServerDetails(serverId)
            withContext(Dispatchers.Main) {
                onResult(success)
            }
        }
    }

    fun togglePlugin(serverId: String, entry: PluginModEntry) {
        viewModelScope.launch {
            val serverDir = serverRepository.getServerDirectory(serverId)
            pluginRepository.togglePlugin(serverDir, entry)
            loadServerDetails(serverId)
        }
    }

    fun deletePlugin(serverId: String, entry: PluginModEntry) {
        viewModelScope.launch {
            val serverDir = serverRepository.getServerDirectory(serverId)
            pluginRepository.deletePlugin(serverDir, entry)
            loadServerDetails(serverId)
        }
    }

    fun installPluginOrMod(
        serverId: String,
        fileName: String,
        downloadUrl: String,
        isMod: Boolean,
        onResult: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            try {
                val serverDir = serverRepository.getServerDirectory(serverId)
                val targetFolder = if (isMod) File(serverDir, "mods") else File(serverDir, "plugins")
                if (!targetFolder.exists()) targetFolder.mkdirs()
                val dest = File(targetFolder, fileName)
                serverSoftwareManager.downloadFileWithProgress(downloadUrl, dest) { _, _ -> }
                loadServerDetails(serverId)
                onResult(true)
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed installing plugin/mod", e)
                onResult(false)
            }
        }
    }

    fun importPluginOrMod(
        serverId: String,
        uri: android.net.Uri,
        isMod: Boolean,
        onResult: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            var stagedFile: File? = null
            try {
                val app = getApplication<Application>()
                val staged = pluginRepository.stageUriToTempFile(uri, app.cacheDir, app.contentResolver)
                if (staged == null) {
                    onResult(false)
                    return@launch
                }
                stagedFile = staged.first
                val displayName = staged.second
                val srv = servers.value.firstOrNull { it.id == serverId }
                val validation = if (srv != null) {
                    withContext(Dispatchers.IO) {
                        ContentUploadValidator.validatePluginOrModUpload(
                            file = stagedFile,
                            originalFileName = displayName,
                            serverType = srv.type,
                            serverVersion = srv.version
                        )
                    }
                } else {
                    null
                }

                if (validation != null && validation.hasIssues && srv != null) {
                    _pendingContentUpload.value?.stagedFile?.delete()
                    _pendingContentUpload.value = PendingAndroidContentUpload(
                        serverId = serverId,
                        serverLabel = "${srv.name} (${srv.type.displayName} ${srv.version})",
                        stagedFile = stagedFile,
                        originalFileName = displayName,
                        isMod = isMod,
                        validation = validation,
                        onResult = onResult
                    )
                    stagedFile = null
                    return@launch
                }

                val serverDir = serverRepository.getServerDirectory(serverId)
                val ok = pluginRepository.installStagedJar(serverDir, stagedFile, displayName, isMod)
                loadServerDetails(serverId)
                onResult(ok)
            } catch (e: Exception) {
                Log.e("MainViewModel", "Failed importing JAR", e)
                onResult(false)
            } finally {
                stagedFile?.delete()
            }
        }
    }

    fun dismissPendingContentUpload() {
        val pending = _pendingContentUpload.value ?: return
        _pendingContentUpload.value = null
        pending.stagedFile.delete()
    }

    fun confirmPendingContentUpload() {
        val pending = _pendingContentUpload.value ?: return
        _pendingContentUpload.value = null
        if (!pending.validation.allowOverride) {
            pending.stagedFile.delete()
            return
        }
        viewModelScope.launch {
            try {
                val serverDir = serverRepository.getServerDirectory(pending.serverId)
                val ok = pluginRepository.installStagedJar(
                    serverDir = serverDir,
                    stagedFile = pending.stagedFile,
                    fileName = pending.originalFileName,
                    isMod = pending.isMod
                )
                loadServerDetails(pending.serverId)
                pending.onResult(ok)
            } finally {
                pending.stagedFile.delete()
            }
        }
    }

    fun toggleTunnel(server: MinecraftServer) {
        tunnelManager.toggleTunnel(server)
    }

    fun updateServer(server: MinecraftServer) {
        viewModelScope.launch {
            serverRepository.updateServer(server)
            processManager.updateSessionServerConfig(server)
        }
    }

    fun toggleCheckGitHubUpdates(enabled: Boolean) {
        updatePreferences.isCheckGitHubUpdatesEnabled = enabled
        _isCheckGitHubUpdatesEnabled.value = enabled
        if (!enabled) {
            _availableUpdate.value = null
        }
    }

    fun toggleShowWhatsNewOnUpdate(enabled: Boolean) {
        updatePreferences.isShowWhatsNewOnUpdateEnabled = enabled
        _isShowWhatsNewOnUpdateEnabled.value = enabled
    }

    fun shouldAutoShowWhatsNew(): Boolean {
        val currentMajor = UpdatePreferences.extractMajorReleaseKey(BuildConfig.VERSION_NAME)
        val targetMajor = com.devwithzachary.mineserve.model.MineServeWhatsNewCatalog.CURRENT_MAJOR_VERSION
            .ifBlank { currentMajor }
        return updatePreferences.shouldAutoShowWhatsNew(targetMajor)
    }

    fun markWhatsNewSeen() {
        val currentMajor = UpdatePreferences.extractMajorReleaseKey(BuildConfig.VERSION_NAME)
        val targetMajor = com.devwithzachary.mineserve.model.MineServeWhatsNewCatalog.CURRENT_MAJOR_VERSION
            .ifBlank { currentMajor }
        updatePreferences.lastSeenWhatsNewVersion = targetMajor
    }

    fun checkForGitHubUpdates(isManual: Boolean = false) {
        if (BuildConfig.IS_PLAY_STORE) return
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            if (isManual) {
                _updateCheckStatus.value = "Checking GitHub for updates..."
            }
            val result = updateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)
            _isCheckingUpdate.value = false

            when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    if (isManual || updatePreferences.ignoredVersion != result.release.tagName) {
                        _availableUpdate.value = result.release
                    }
                    _updateCheckStatus.value = "Update available: ${result.release.tagName}"
                }
                is UpdateCheckResult.UpToDate -> {
                    _updateCheckStatus.value = "You are on the latest version (v${BuildConfig.VERSION_NAME})"
                }
                is UpdateCheckResult.Error -> {
                    if (isManual) {
                        _updateCheckStatus.value = "Check failed: ${result.message}"
                    }
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        _availableUpdate.value = null
    }

    fun disableGitHubUpdatePrompts() {
        toggleCheckGitHubUpdates(false)
        _availableUpdate.value = null
    }

    fun updateAutomationConfig(serverId: String, config: com.devwithzachary.mineserve.model.ServerAutomationConfig) {
        viewModelScope.launch {
            val currentServer = servers.value.firstOrNull { it.id == serverId } ?: return@launch
            val updated = currentServer.copy(automationConfig = config)
            serverRepository.updateServer(updated)
            if (!config.autoWakeOnPing && processManager.isServerInStandby(serverId)) {
                processManager.exitStandby(serverId)
            } else if (config.autoWakeOnPing && !processManager.isServerRunning(serverId) && !processManager.isServerInStandby(serverId)) {
                enterStandby(updated)
            }
        }
    }

    fun enterStandby(server: MinecraftServer) {
        processManager.enterStandby(server) { wokeServer ->
            startServer(wokeServer)
        }
    }

    fun exitStandby(serverId: String) {
        processManager.exitStandby(serverId)
    }

    fun isServerInStandby(serverId: String): Boolean {
        return processManager.isServerInStandby(serverId)
    }

    // World & Map Management

    suspend fun getWorldSummary(serverId: String): com.devwithzachary.mineserve.model.WorldSummary = withContext(Dispatchers.IO) {
        val serverDir = serverRepository.getServerDirectory(serverId)
        val levelName = _serverPropertiesMap.value[serverId]?.levelName
            ?: serverRepository.loadServerProperties(serverId).levelName
        com.devwithzachary.mineserve.engine.WorldManager.getWorldSummary(serverDir, levelName)
    }

    suspend fun importWorld(
        serverId: String,
        uri: android.net.Uri,
        createBackup: Boolean,
        onProgress: (String, Int) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val serverDir = serverRepository.getServerDirectory(serverId)
        val levelName = _serverPropertiesMap.value[serverId]?.levelName
            ?: serverRepository.loadServerProperties(serverId).levelName

        ensureStoppedWithSafetyBackup(
            serverId = serverId,
            serverDir = serverDir,
            createBackup = createBackup,
            backupPrefix = "pre_import_world",
            stopMessage = "Stopping server to safely import world...",
            backupMessage = "Creating safety backup of current world...",
            onProgress = onProgress
        )

        com.devwithzachary.mineserve.engine.WorldManager.importWorld(
            serverDir = serverDir,
            uri = uri,
            context = getApplication(),
            levelName = levelName,
            onProgress = onProgress
        )
    }

    suspend fun exportWorld(
        serverId: String,
        outputStream: java.io.OutputStream,
        onProgress: (String, Int) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val serverDir = serverRepository.getServerDirectory(serverId)
        val levelName = _serverPropertiesMap.value[serverId]?.levelName
            ?: serverRepository.loadServerProperties(serverId).levelName
        com.devwithzachary.mineserve.engine.WorldManager.exportWorld(
            serverDir = serverDir,
            outputStream = outputStream,
            levelName = levelName,
            onProgress = onProgress
        )
    }

    suspend fun resetDimension(
        serverId: String,
        dimension: com.devwithzachary.mineserve.model.DimensionType,
        createBackup: Boolean
    ): Boolean = withContext(Dispatchers.IO) {
        val serverDir = serverRepository.getServerDirectory(serverId)
        val levelName = _serverPropertiesMap.value[serverId]?.levelName
            ?: serverRepository.loadServerProperties(serverId).levelName

        ensureStoppedWithSafetyBackup(
            serverId = serverId,
            serverDir = serverDir,
            createBackup = createBackup,
            backupPrefix = "pre_reset_${dimension.name.lowercase()}"
        )

        com.devwithzachary.mineserve.engine.WorldManager.resetDimension(
            serverDir = serverDir,
            dimension = dimension,
            levelName = levelName
        )
    }

    suspend fun pruneChunks(
        serverId: String,
        options: com.devwithzachary.mineserve.model.ChunkPruneOptions,
        onProgress: (String, Int) -> Unit
    ): com.devwithzachary.mineserve.model.ChunkPruneResult = withContext(Dispatchers.IO) {
        val serverDir = serverRepository.getServerDirectory(serverId)
        val levelName = _serverPropertiesMap.value[serverId]?.levelName
            ?: serverRepository.loadServerProperties(serverId).levelName

        ensureStoppedWithSafetyBackup(
            serverId = serverId,
            serverDir = serverDir,
            createBackup = options.createBackup,
            backupPrefix = "pre_prune_chunks",
            stopMessage = "Stopping server to safely prune chunks...",
            backupMessage = "Creating safety backup before chunk pruning...",
            onProgress = onProgress
        )

        com.devwithzachary.mineserve.engine.ChunkOptimizer.optimizeWorld(
            serverDir = serverDir,
            options = options,
            levelName = levelName,
            onProgress = onProgress
        )
    }

    private suspend fun ensureStoppedWithSafetyBackup(
        serverId: String,
        serverDir: File,
        createBackup: Boolean,
        backupPrefix: String,
        stopMessage: String? = null,
        backupMessage: String? = null,
        onProgress: ((String, Int) -> Unit)? = null
    ) {
        if (serverStatuses.value[serverId] == ServerStatus.RUNNING) {
            if (stopMessage != null && onProgress != null) {
                onProgress(stopMessage, 2)
            }
            stopServer(serverId)
            while (serverStatuses.value[serverId] == ServerStatus.STOPPING) {
                delay(200)
            }
        }
        if (createBackup) {
            if (backupMessage != null && onProgress != null) {
                onProgress(backupMessage, 5)
            }
            backupRepository.createBackup(
                serverDir = serverDir,
                isWorldOnly = true,
                customName = "${backupPrefix}_${System.currentTimeMillis()}"
            )
        }
    }

    private val _webMapPorts = mutableMapOf<String, Int>()

    fun getWebMapState(serverId: String): com.devwithzachary.mineserve.model.WebMapState {
        val serverDir = serverRepository.getServerDirectory(serverId)
        val installed = com.devwithzachary.mineserve.model.WebMapPluginType.detectInstalled(serverDir)
        val isRunning = serverStatuses.value[serverId] == ServerStatus.RUNNING
        val configuredPort = com.devwithzachary.mineserve.model.WebMapPluginType.detectSquaremapPort(serverDir)
        val port = _webMapPorts[serverId] ?: configuredPort
        return com.devwithzachary.mineserve.model.WebMapState(
            installedPlugin = installed,
            port = port,
            isServerRunning = isRunning
        )
    }

    fun setWebMapPort(serverId: String, port: Int) {
        _webMapPorts[serverId] = port
        val serverDir = serverRepository.getServerDirectory(serverId)
        val currentServer = servers.value.firstOrNull { it.id == serverId }
        val isModServer = currentServer?.type?.supportsMods == true && currentServer.type.supportsPlugins != true
        runCatching {
            com.devwithzachary.mineserve.model.WebMapPluginType.setSquaremapPort(serverDir, isModServer, port)
        }
    }

    fun installWebMapPlugin(
        serverId: String,
        pluginType: com.devwithzachary.mineserve.model.WebMapPluginType,
        onResult: (Boolean) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val currentServer = servers.value.firstOrNull { it.id == serverId }
                val isModServer = currentServer?.type?.supportsMods == true && currentServer.type.supportsPlugins != true
                val loader = when (currentServer?.type) {
                    ServerType.FABRIC -> "fabric"
                    ServerType.FORGE -> "forge"
                    ServerType.NEOFORGE -> "neoforge"
                    ServerType.VELOCITY -> "velocity"
                    ServerType.BUNGEECORD -> "bungeecord"
                    else -> "paper"
                }
                val modrinth = com.devwithzachary.mineserve.api.ModrinthApiClient()
                val resolved = modrinth.resolveDownloadUrl(
                    projectIdOrSlug = pluginType.modrinthSlug,
                    isMod = isModServer,
                    loaderFilter = loader,
                    gameVersion = currentServer?.version
                ) ?: modrinth.resolveDownloadUrl(
                    projectIdOrSlug = pluginType.modrinthSlug,
                    isMod = isModServer,
                    loaderFilter = null,
                    gameVersion = null
                )

                if (resolved == null) {
                    onResult(false)
                    return@launch
                }

                installPluginOrMod(
                    serverId = serverId,
                    fileName = resolved.first,
                    downloadUrl = resolved.second,
                    isMod = isModServer,
                    onResult = { ok ->
                        if (ok) {
                            val serverDir = serverRepository.getServerDirectory(serverId)
                            if (com.devwithzachary.mineserve.model.WebMapPluginType.findSquaremapConfig(serverDir) == null) {
                                runCatching {
                                    com.devwithzachary.mineserve.model.WebMapPluginType.setSquaremapPort(
                                        serverDir = serverDir,
                                        isModServer = isModServer,
                                        port = pluginType.defaultPort
                                    )
                                }
                                _webMapPorts[serverId] = pluginType.defaultPort
                            }
                        }
                        onResult(ok)
                    }
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed installing web map plugin", e)
                onResult(false)
            }
        }
    }

    fun uninstallWebMapPlugin(serverId: String): Boolean {
        val serverDir = serverRepository.getServerDirectory(serverId)
        val files = com.devwithzachary.mineserve.model.WebMapPluginType.findAllInstalledFiles(serverDir)
        if (files.isEmpty()) return false
        val deletedAny = files.map { it.exists() && it.delete() }.any { it }
        if (deletedAny) {
            _webMapPorts.remove(serverId)
            loadServerDetails(serverId)
        }
        return deletedAny
    }
}
