package com.devwithzachary.mineserve

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.devwithzachary.mineserve.core.CoreLog
import com.devwithzachary.mineserve.core.Logger
import com.devwithzachary.mineserve.designsystem.components.MineServeContentValidationDialog
import com.devwithzachary.mineserve.designsystem.components.MineServePortConflictDialog
import com.devwithzachary.mineserve.model.ServerProperties
import com.devwithzachary.mineserve.model.ServerStatus
import com.devwithzachary.mineserve.ui.MainViewModel
import com.devwithzachary.mineserve.ui.components.GitHubUpdateDialog
import com.devwithzachary.mineserve.ui.screens.about.AboutScreen
import com.devwithzachary.mineserve.ui.screens.cloud.MineServeCloudScreen
import com.devwithzachary.mineserve.ui.screens.credits.CreditsScreen
import com.devwithzachary.mineserve.ui.screens.diagnostics.DiagnosticsScreen
import com.devwithzachary.mineserve.ui.screens.dashboard.DashboardScreen
import com.devwithzachary.mineserve.ui.screens.detail.ServerDetailScreen
import com.devwithzachary.mineserve.ui.screens.settings.AppSettingsScreen
import com.devwithzachary.mineserve.ui.screens.settings.RemoteAdminScreen
import com.devwithzachary.mineserve.ui.screens.splash.SplashScreen
import com.devwithzachary.mineserve.ui.screens.whatsnew.WhatsNewScreen
import com.devwithzachary.mineserve.ui.screens.wizard.CreateServerWizardScreen
import androidx.compose.material3.MaterialTheme
import com.devwithzachary.mineserve.ui.theme.MineServeTheme

sealed class Screen {
    data object Splash : Screen()
    data object Dashboard : Screen()
    data object Wizard : Screen()
    data class Detail(val serverId: String) : Screen()
    data object Settings : Screen()
    data object Cloud : Screen()
    data object Diagnostics : Screen()
    data object RemoteAdmin : Screen()
    data object About : Screen()
    data object Credits : Screen()
    data object WhatsNew : Screen()
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CoreLog.sink = object : Logger {
            override fun d(tag: String, message: String) { Log.d(tag, message) }
            override fun i(tag: String, message: String) { Log.i(tag, message) }
            override fun w(tag: String, message: String, throwable: Throwable?) {
                if (throwable != null) Log.w(tag, message, throwable) else Log.w(tag, message)
            }
            override fun e(tag: String, message: String, throwable: Throwable?) {
                if (throwable != null) Log.e(tag, message, throwable) else Log.e(tag, message)
            }
        }
        enableEdgeToEdge()
        handleIncomingDeepLink(intent)

        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val useDynamicColor by viewModel.useDynamicColor.collectAsStateWithLifecycle()
            MineServeTheme(
                themeMode = themeMode,
                useDynamicColor = useDynamicColor
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    MineServeApp(viewModel = viewModel)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingDeepLink(intent)
    }

    override fun onResume() {
        super.onResume()
        if (viewModel.cloudState.value.isLinked) {
            viewModel.refreshCloudAccount()
        }
    }

    private fun handleIncomingDeepLink(intent: Intent?) {
        val uri = intent?.data ?: return
        viewModel.handleCloudAuthUri(uri) { ok ->
            if (ok) {
                android.widget.Toast.makeText(
                    this,
                    "MineServe Cloud account linked!",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}

@Composable
fun MineServeApp(viewModel: MainViewModel) {
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    val servers by viewModel.servers.collectAsStateWithLifecycle()
    val serverStatuses by viewModel.serverStatuses.collectAsStateWithLifecycle()
    val serverMetrics by viewModel.serverMetrics.collectAsStateWithLifecycle()
    val refreshTriggers by viewModel.refreshTriggers.collectAsStateWithLifecycle()
    val isRootfsInstalled by viewModel.isRootfsInstalled.collectAsStateWithLifecycle()
    val rootfsSetupState by viewModel.rootfsSetupState.collectAsStateWithLifecycle()
    val storageUsedMb by viewModel.storageUsedMb.collectAsStateWithLifecycle()
    val cloudState by viewModel.cloudState.collectAsStateWithLifecycle()
    val cloudBackups by viewModel.cloudBackups.collectAsStateWithLifecycle()
    val isCloudBackupsLoading by viewModel.cloudBackupsLoading.collectAsStateWithLifecycle()
    val serverPropertiesMap by viewModel.serverPropertiesMap.collectAsStateWithLifecycle()
    val serverBackupsMap by viewModel.serverBackupsMap.collectAsStateWithLifecycle()
    val serverPluginsMap by viewModel.serverPluginsMap.collectAsStateWithLifecycle()
    val serverStorageMap by viewModel.serverStorageMap.collectAsStateWithLifecycle()
    val tunnelStates by viewModel.tunnelStates.collectAsStateWithLifecycle()
    val isCheckGitHubUpdatesEnabled by viewModel.isCheckGitHubUpdatesEnabled.collectAsStateWithLifecycle()
    val isShowWhatsNewOnUpdateEnabled by viewModel.isShowWhatsNewOnUpdateEnabled.collectAsStateWithLifecycle()
    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()
    val updateCheckStatus by viewModel.updateCheckStatus.collectAsStateWithLifecycle()
    val installingJavaVersion by viewModel.installingJavaVersion.collectAsStateWithLifecycle()
    val javaInstallError by viewModel.javaInstallError.collectAsStateWithLifecycle()
    val webAdminState by viewModel.webAdminState.collectAsStateWithLifecycle()
    val webAdminConfig by viewModel.webAdminConfig.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val useDynamicColor by viewModel.useDynamicColor.collectAsStateWithLifecycle()
    val pendingPortConflict by viewModel.pendingPortConflict.collectAsStateWithLifecycle()
    val pendingContentUpload by viewModel.pendingContentUpload.collectAsStateWithLifecycle()

    val backStack = remember {
        if (!viewModel.rootfsManager.isInstalled()) {
            // First-time app install: mark current version as seen so What's New doesn't open on fresh install
            viewModel.markWhatsNewSeen()
            mutableStateListOf<Screen>(Screen.Splash)
        } else if (viewModel.shouldAutoShowWhatsNew()) {
            mutableStateListOf<Screen>(Screen.Dashboard, Screen.WhatsNew)
        } else {
            mutableStateListOf<Screen>(Screen.Dashboard)
        }
    }
    val currentScreen = backStack.lastOrNull() ?: Screen.Dashboard

    fun navigateTo(screen: Screen) {
        if (screen is Screen.Dashboard) {
            backStack.clear()
            backStack.add(Screen.Dashboard)
        } else {
            backStack.add(screen)
        }
    }

    fun navigateBack() {
        if (backStack.size > 1) {
            backStack.removeAt(backStack.size - 1)
        }
    }

    BackHandler(enabled = backStack.size > 1 && currentScreen !is Screen.Splash) {
        navigateBack()
    }

    // Permission launcher for Android 13+ Notification permission
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        Log.d("MainActivity", "POST_NOTIFICATIONS granted: $isGranted")
    }

    AnimatedContent(
        targetState = currentScreen,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "screenTransition"
    ) { screen ->
        when (screen) {
            is Screen.Splash -> {
                SplashScreen(
                    isRootfsInstalled = isRootfsInstalled,
                    setupState = rootfsSetupState,
                    onStartSetup = { viewModel.startRootfsSetup() },
                    onContinueToDashboard = {
                        viewModel.markWhatsNewSeen()
                        navigateTo(Screen.Dashboard)
                    },
                    onImportLocalRootfs = { uri -> viewModel.importLocalRootfs(uri) }
                )
            }

            is Screen.Dashboard -> {
                DashboardScreen(
                    servers = servers,
                    serverStatuses = serverStatuses,
                    serverMetrics = serverMetrics,
                    serverStorageMap = serverStorageMap,
                    tunnelStates = tunnelStates,
                    onServerClick = { server ->
                        Log.d("MainActivity", "onServerClick: ${server.id}")
                        viewModel.loadServerDetails(server.id)
                        navigateTo(Screen.Detail(server.id))
                    },
                    onStartServer = { server ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        viewModel.requestStartServer(server)
                    },
                    onStopServer = { serverId ->
                        viewModel.stopServer(serverId)
                    },
                    onConsoleClick = { server ->
                        Log.d("MainActivity", "onConsoleClick: ${server.id}")
                        viewModel.loadServerDetails(server.id)
                        navigateTo(Screen.Detail(server.id))
                    },
                    onCreateServerClick = { navigateTo(Screen.Wizard) },
                    onSettingsClick = { navigateTo(Screen.Settings) },
                    onAboutClick = { navigateTo(Screen.About) },
                    onCreditsClick = { navigateTo(Screen.Credits) },
                    webAdminEnabled = webAdminConfig.enabled,
                    onRemoteAdminClick = { navigateTo(Screen.RemoteAdmin) },
                    isCloudLinked = cloudState.isLinked,
                    onCloudClick = { navigateTo(Screen.Cloud) }
                )
            }

            is Screen.Wizard -> {
                CreateServerWizardScreen(
                    onServerCreated = { createdServer ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        viewModel.refreshData()
                        viewModel.loadServerDetails(createdServer.id)
                        viewModel.startServer(createdServer)
                        backStack.clear()
                        backStack.add(Screen.Dashboard)
                        backStack.add(Screen.Detail(createdServer.id))
                    },
                    onCancel = { navigateBack() },
                    existingServers = servers,
                    onDownloadAndCreateServer = { name, type, version, port, ramMb, motd, eulaAccepted, localJarUri, onProgress ->
                        viewModel.downloadAndCreateServer(name, type, version, port, ramMb, motd, eulaAccepted, localJarUri, onProgress)
                    }
                )
            }

            is Screen.Detail -> {
                Log.d("MainActivity", "Screen.Detail: target serverId=${screen.serverId}, available servers=${servers.map { it.id }}")
                val server = servers.firstOrNull { it.id == screen.serverId }
                if (server != null) {
                    val status = serverStatuses[server.id] ?: ServerStatus.STOPPED
                    val metrics = serverMetrics[server.id]
                    val emulator = viewModel.processManager.getEmulator(server.id)
                    val trigger = refreshTriggers[server.id] ?: 0L
                    val props = serverPropertiesMap[server.id] ?: ServerProperties()
                    val backups = serverBackupsMap[server.id] ?: emptyList()
                    val plugins = serverPluginsMap[server.id] ?: emptyList()
                    val storageBytes = serverStorageMap[server.id] ?: 0L
                    val tunnelState = tunnelStates[server.id] ?: com.devwithzachary.mineserve.tunnel.TunnelState.Disconnected

                    ServerDetailScreen(
                        server = server,
                        allServers = servers,
                        status = status,
                        metrics = metrics,
                        emulator = emulator,
                        refreshTrigger = trigger,
                        properties = props,
                        backups = backups,
                        plugins = plugins,
                        storageBytes = storageBytes,
                        tunnelState = tunnelState,
                        onBack = { navigateBack() },
                        onStartServer = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                            viewModel.requestStartServer(server)
                        },
                        onStopServer = { viewModel.stopServer(server.id) },
                        onToggleTunnel = { viewModel.toggleTunnel(server) },
                        onSaveServer = { updatedServer -> viewModel.updateServer(updatedServer) },
                        onSendCommand = { cmd -> viewModel.sendCommand(server.id, cmd) },
                        onResizeTerminal = { cols, rows -> viewModel.resizeTerminal(server.id, cols, rows) },
                        onSaveProperties = { updatedProps -> viewModel.saveProperties(server.id, updatedProps) },
                        onListDirectory = { relPath -> viewModel.listDirectory(server.id, relPath) },
                        onCreateFile = { relPath, name, content -> viewModel.createFile(server.id, relPath, name, content) },
                        onCreateDirectory = { relPath, name -> viewModel.createDirectory(server.id, relPath, name) },
                        onDeleteFile = { relPath -> viewModel.deleteFile(server.id, relPath) },
                        onRenameFile = { relPath, newName -> viewModel.renameFile(server.id, relPath, newName) },
                        onDuplicateFile = { relPath -> viewModel.duplicateFile(server.id, relPath) },
                        onReadFile = { relPath -> viewModel.readFile(server.id, relPath) },
                        onWriteFile = { relPath, content -> viewModel.writeFile(server.id, relPath, content) },
                        onImportFile = { relPath, uri -> viewModel.importFile(server.id, relPath, uri) },
                        onExportFile = { relPath -> viewModel.exportFile(server.id, relPath) },
                        onUnzipFile = { relPath, destPath, deleteZip -> viewModel.unzipFile(server.id, relPath, destPath, deleteZip) },
                        onSearchFiles = { query -> viewModel.searchFiles(server.id, query) },
                        onAnalyzeCrash = { viewModel.analyzeCrash(server.id) },
                        onApplyQuickFix = { action -> viewModel.applyQuickFix(server.id, action) },
                        onCreateBackup = { onResult -> viewModel.createBackup(server.id, true, onResult) },
                        onRestoreBackup = { b, onResult -> viewModel.restoreBackup(server.id, b, onResult) },
                        onExportBackup = { b, onResult -> viewModel.exportBackup(b, onResult) },
                        onDeleteBackup = { b, onResult -> viewModel.deleteBackup(server.id, b, onResult) },
                        onGetShareIntent = { b -> viewModel.getBackupShareIntent(b) },
                        onRefreshBackups = { viewModel.loadServerDetails(server.id) },
                        onSyncBackupToCloud = { b, onResult -> viewModel.syncBackupToCloud(server.id, b, onResult) },
                        cloudAccountState = cloudState,
                        cloudBackups = cloudBackups,
                        isCloudBackupsLoading = isCloudBackupsLoading,
                        onRefreshCloudBackups = { viewModel.loadCloudBackups(server.id) },
                        onRestoreCloudBackup = { item, onResult -> viewModel.restoreCloudBackup(server.id, item, onResult) },
                        onDeleteCloudBackup = { item, onResult -> viewModel.deleteCloudBackup(server.id, item.backupId, onResult) },
                        onOpenCloudPortal = {
                            if (BuildConfig.IS_PLAY_STORE) {
                                navigateTo(Screen.Cloud)
                            } else {
                                val intent = android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse(com.devwithzachary.mineserve.cloud.MineServeCloudManager.portalBaseUrl)
                                )
                                context.startActivity(intent)
                            }
                        },
                        onRefreshCloudAccount = { viewModel.refreshCloudAccount() },
                        onTogglePlugin = { p -> viewModel.togglePlugin(server.id, p) },
                        onDeletePlugin = { p -> viewModel.deletePlugin(server.id, p) },
                        onInstallPluginOrMod = { fileName, url, isMod, onResult ->
                            viewModel.installPluginOrMod(server.id, fileName, url, isMod, onResult)
                        },
                        onImportJar = { uri, isMod, onResult ->
                            viewModel.importPluginOrMod(server.id, uri, isMod, onResult)
                        },
                        onImportModpack = { uri, onProgress, onResult ->
                            viewModel.importModpack(server, uri, onProgress, onResult)
                        },
                        isStandbyActive = viewModel.isServerInStandby(server.id),
                        onSaveAutomationConfig = { config -> viewModel.updateAutomationConfig(server.id, config) },
                        onEnterStandby = { viewModel.enterStandby(server) },
                        onExitStandby = { viewModel.exitStandby(server.id) },
                        onCheckForUpdate = { s -> viewModel.checkForServerBuildUpdate(s) },
                        onFetchVersions = { t -> viewModel.fetchAvailableVersionsForServer(t) },
                        onUpdateBuild = { createBackup, onProgress, onComplete ->
                            scope.launch {
                                val ok = viewModel.updateServerBuild(server.id, createBackup, onProgress)
                                onComplete(ok)
                            }
                        },
                        onUpgradeVersion = { newVer, createBackup, onProgress, onComplete ->
                            scope.launch {
                                val ok = viewModel.upgradeServerVersion(server.id, newVer, createBackup, onProgress)
                                onComplete(ok)
                            }
                        },
                        onGetWorldSummary = { viewModel.getWorldSummary(server.id) },
                        onImportWorld = { uri, createBackup, onProgress ->
                            viewModel.importWorld(server.id, uri, createBackup, onProgress)
                        },
                        onExportWorld = { outputStream, onProgress ->
                            viewModel.exportWorld(server.id, outputStream, onProgress)
                        },
                        onResetDimension = { dimension, createBackup ->
                            viewModel.resetDimension(server.id, dimension, createBackup)
                        },
                        onPruneChunks = { options, onProgress ->
                            viewModel.pruneChunks(server.id, options, onProgress)
                        },
                        onGetWebMapState = { viewModel.getWebMapState(server.id) },
                        onSetWebMapPort = { port -> viewModel.setWebMapPort(server.id, port) },
                        onInstallWebMapPlugin = { pluginType, onResult ->
                            viewModel.installWebMapPlugin(server.id, pluginType, onResult)
                        },
                        onUninstallWebMapPlugin = { viewModel.uninstallWebMapPlugin(server.id) },
                        onLoadPlayerLists = { viewModel.loadPlayerLists(server.id) },
                        onAddWhitelistPlayer = { name -> viewModel.addWhitelistPlayer(server.id, name) },
                        onRemoveWhitelistPlayer = { name -> viewModel.removeWhitelistPlayer(server.id, name) },
                        onAddOp = { name, level -> viewModel.addOp(server.id, name, level) },
                        onRemoveOp = { name -> viewModel.removeOp(server.id, name) },
                        onAddBannedPlayer = { name, reason -> viewModel.addBannedPlayer(server.id, name, reason) },
                        onRemoveBannedPlayer = { name -> viewModel.removeBannedPlayer(server.id, name) },
                        onAddBannedIp = { ip, reason -> viewModel.addBannedIp(server.id, ip, reason) },
                        onRemoveBannedIp = { ip -> viewModel.removeBannedIp(server.id, ip) },
                        onDeleteServer = {
                            navigateTo(Screen.Dashboard)
                            viewModel.deleteServer(server.id)
                        }
                    )
                } else {
                    LaunchedEffect(Unit) {
                        navigateTo(Screen.Dashboard)
                    }
                }
            }

            is Screen.Settings -> {
                AppSettingsScreen(
                    storageUsedMb = storageUsedMb,
                    isJavaVersionInstalled = { ver -> viewModel.javaRuntimeManager.isJavaInstalled(ver) },
                    onInstallJava = { ver -> viewModel.installJava(ver) },
                    installingJavaVer = installingJavaVersion,
                    javaInstallError = javaInstallError,
                    onReinstallRuntime = {
                        viewModel.startRootfsSetup(forceReinstall = true)
                        backStack.clear()
                        backStack.add(Screen.Splash)
                    },
                    isCheckGitHubUpdatesEnabled = isCheckGitHubUpdatesEnabled,
                    onToggleCheckGitHubUpdates = { viewModel.toggleCheckGitHubUpdates(it) },
                    isCheckingUpdate = isCheckingUpdate,
                    updateCheckStatusMessage = updateCheckStatus,
                    onCheckForUpdatesNow = { viewModel.checkForGitHubUpdates(isManual = true) },
                    onOpenGitHubReleases = {
                        if (!BuildConfig.IS_PLAY_STORE) {
                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/devwithzachary/MineServe/releases"))
                                context.startActivity(intent)
                            } catch (e: Exception) { Log.w("MainActivity", "Unable to open external URL", e) }
                        }
                    },
                    webAdminEnabled = webAdminConfig.enabled,
                    webAdminLocalUrl = webAdminState.localUrl,
                    onRemoteAdminClick = { navigateTo(Screen.RemoteAdmin) },
                    cloudState = cloudState,
                    onOpenCloudPortal = {
                        if (BuildConfig.IS_PLAY_STORE) {
                            navigateTo(Screen.Cloud)
                        } else {
                            runCatching {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse(com.devwithzachary.mineserve.cloud.MineServeCloudManager.portalBaseUrl)
                                )
                                context.startActivity(intent)
                            }
                        }
                    },
                    onRefreshCloud = { viewModel.refreshCloudAccount() },
                    onSignOutCloud = { viewModel.signOutCloudAccount() },
                    onOpenCloudPage = { navigateTo(Screen.Cloud) },
                    onOpenDiagnostics = { navigateTo(Screen.Diagnostics) },
                    isShowWhatsNewOnUpdateEnabled = isShowWhatsNewOnUpdateEnabled,
                    onToggleShowWhatsNewOnUpdate = { viewModel.toggleShowWhatsNewOnUpdate(it) },
                    onOpenWhatsNew = { navigateTo(Screen.WhatsNew) },
                    themeMode = themeMode,
                    onThemeModeChange = { viewModel.setThemeMode(it) },
                    useDynamicColor = useDynamicColor,
                    onDynamicColorChange = { viewModel.setUseDynamicColor(it) },
                    onBack = { navigateBack() },
                    onAboutClick = { navigateTo(Screen.About) },
                    onCreditsClick = { navigateTo(Screen.Credits) }
                )
            }

            is Screen.RemoteAdmin -> {
                var usersRefreshTick by remember { mutableStateOf(0) }
                val panelUsers = remember(usersRefreshTick) {
                    viewModel.webAdminManager.userRepository.listUsers()
                }
                val auditEntries = remember(usersRefreshTick) {
                    viewModel.webAdminManager.userRepository.getAuditLog(30)
                }
                RemoteAdminScreen(
                    adminState = webAdminState,
                    adminConfig = webAdminConfig,
                    onUpdateConfig = {
                        viewModel.webAdminManager.updateConfig(it)
                        usersRefreshTick++
                    },
                    onGeneratePassword = {
                        val pw = viewModel.webAdminManager.generateNewPassword()
                        usersRefreshTick++
                        pw
                    },
                    servers = servers,
                    panelUsers = panelUsers,
                    auditEntries = auditEntries,
                    onCreateUser = { u, p, r, restrict, allowed ->
                        viewModel.webAdminManager.userRepository.createUser(u, p, r, restrict, allowed).also { res ->
                            if (res.isSuccess) {
                                viewModel.webAdminManager.userRepository.recordAudit(null, "USER_CREATE", u, "Role: ${r.name} (from Android app)", "local")
                            }
                        }
                    },
                    onUpdateUser = { id, r, restrict, allowed, enabled, newPw ->
                        viewModel.webAdminManager.userRepository.updateUser(id, r, restrict, allowed, enabled, newPw).also { res ->
                            if (res.isSuccess) {
                                viewModel.webAdminManager.security.revokeUserSessions(id)
                            }
                        }
                    },
                    onDeleteUser = { id ->
                        viewModel.webAdminManager.userRepository.deleteUser(id).also { res ->
                            if (res.isSuccess) {
                                viewModel.webAdminManager.security.revokeUserSessions(id)
                            }
                        }
                    },
                    onRefreshUsers = { usersRefreshTick++ },
                    onBack = { navigateBack() }
                )
            }

            is Screen.About -> {
                AboutScreen(
                    onBack = { navigateBack() }
                )
            }

            is Screen.Credits -> {
                CreditsScreen(
                    onBack = { navigateBack() }
                )
            }

            is Screen.Cloud -> {
                MineServeCloudScreen(
                    cloudState = cloudState,
                    onBack = { navigateBack() },
                    onOpenCloudPortal = {
                        if (!BuildConfig.IS_PLAY_STORE) {
                            runCatching {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse(com.devwithzachary.mineserve.cloud.MineServeCloudManager.portalBaseUrl)
                                )
                                context.startActivity(intent)
                            }
                        }
                    },
                    onRefreshCloud = { viewModel.refreshCloudAccount() },
                    onSignOutCloud = { viewModel.signOutCloudAccount() },
                    onRequestCloudOtp = { email, onResult -> viewModel.requestCloudOtp(email, onResult) },
                    onVerifyCloudOtp = { email, code, onResult -> viewModel.verifyCloudOtp(email, code, onResult) },
                    onVerifyGooglePlayPurchase = { purchaseToken, productId, basePlanId, onResult ->
                        viewModel.verifyGooglePlayPurchase(purchaseToken, productId, basePlanId, onResult)
                    }
                )
            }

            is Screen.Diagnostics -> {
                DiagnosticsScreen(
                    onBack = { navigateBack() }
                )
            }

            is Screen.WhatsNew -> {
                LaunchedEffect(Unit) {
                    viewModel.markWhatsNewSeen()
                }
                WhatsNewScreen(
                    isShowWhatsNewOnUpdateEnabled = isShowWhatsNewOnUpdateEnabled,
                    onToggleShowWhatsNewOnUpdate = { viewModel.toggleShowWhatsNewOnUpdate(it) },
                    onDismiss = { navigateBack() }
                )
            }
        }
    }

    // GitHub Update Dialog Modal
    if (!BuildConfig.IS_PLAY_STORE) {
        availableUpdate?.let { release ->
            GitHubUpdateDialog(
                release = release,
                currentVersion = BuildConfig.VERSION_NAME,
                onDismiss = { viewModel.dismissUpdateDialog() },
                onDownload = { url ->
                    try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        context.startActivity(intent)
                    } catch (e: Exception) { Log.w("MainActivity", "Unable to open external URL", e) }
                },
                onDisableFuturePrompts = {
                    viewModel.disableGitHubUpdatePrompts()
                }
            )
        }
    }

    pendingPortConflict?.let { conflict ->
        MineServePortConflictDialog(
            serverName = conflict.serverName,
            currentPort = conflict.port,
            protocolLabel = conflict.protocolLabel,
            conflictMessage = conflict.message,
            suggestedPort = conflict.suggestedPort,
            onDismiss = { viewModel.dismissPortConflict() },
            onChangePortAndStart = { newPort -> viewModel.changePortAndStart(conflict.serverId, newPort) },
            onStartAnyway = { viewModel.forceStartFromPortConflict(conflict.serverId) }
        )
    }

    pendingContentUpload?.let { pending ->
        MineServeContentValidationDialog(
            fileName = pending.validation.fileName,
            serverLabel = pending.serverLabel,
            isError = pending.validation.hasBlockingError,
            issues = pending.validation.issues.map { "${it.title}: ${it.message}" },
            allowOverride = pending.validation.allowOverride,
            onDismiss = { viewModel.dismissPendingContentUpload() },
            onConfirmOverride = { viewModel.confirmPendingContentUpload() }
        )
    }
}
