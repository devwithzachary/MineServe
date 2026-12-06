package com.devwithzachary.mineserve.desktop

import com.devwithzachary.mineserve.auth.PanelUser
import com.devwithzachary.mineserve.auth.Permission
import com.devwithzachary.mineserve.auth.UserRepository
import com.devwithzachary.mineserve.model.MineServeAboutData
import com.devwithzachary.mineserve.model.MinecraftServer
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject


internal class DesktopWebCoreHandlers(
    private val paths: DesktopDataPaths,
    private val serverRepository: DesktopServerRepository,
    private val processManager: DesktopProcessManager,
    private val softwareManager: DesktopServerSoftwareManager,
    private val javaManager: PortableJavaManager,
    private val cloudManager: DesktopCloudManager,
    private val userRepository: UserRepository,
    private val scopeProvider: () -> CoroutineScope?,
    private val runningHeadlessProvider: () -> Boolean = { false }
) {
    companion object {
        private const val TAG = "DesktopWebCoreHandlers"
    }

    @Volatile private var installingJavaVersion: Int? = null
    @Volatile private var javaInstallStatus: String = ""
    @Volatile private var javaInstallError: String? = null

    private val provisioning = DesktopWebProvisioningHandlers(paths, serverRepository, processManager, softwareManager, userRepository, scopeProvider)
    private val filesAndBackups = DesktopWebFilesAndBackupHandlers(paths, serverRepository, processManager, cloudManager, userRepository, scopeProvider)

    fun handleGetSystem(out: OutputStream) {
        val mem = DesktopHostTelemetry.getMemoryInfo()
        val rt = Runtime.getRuntime()
        val resp = JSONObject()
            .put("device", DesktopHostTelemetry.getHostDisplayName())
            .put("android", "${DesktopPlatform.shortName} Native")
            .put("platform", DesktopPlatform.platformKey)
            .put("isDesktopHost", true)
            .put("runningHeadless", runningHeadlessProvider())
            .put("headlessModeEnabled", DesktopDiagnosticsManager.isHeadlessModeEnabled(paths))
            .put("totalRamMb", rt.totalMemory() / (1024 * 1024))
            .put("freeRamMb", rt.freeMemory() / (1024 * 1024))
            .put("deviceTotalRamMb", mem.totalMb)
            .put("maxAllocatableRamMb", mem.maxAllocatableMb)
            .put("defaultRamMb", mem.defaultRamMb)
            .put("minRamMb", 512)
            .put("ramStepMb", 256)
            .put("version", MineServeAboutData.APP_VERSION)
            .put("isPlayStore", false)
            .put("serversDir", paths.serversDir.absolutePath)
            .put("runtimesDir", paths.runtimesDir.absolutePath)
            .put("defaultServersDir", paths.defaultServersDir.absolutePath)
            .put("defaultRuntimesDir", paths.defaultRuntimesDir.absolutePath)
        DesktopWebJsonUtils.sendJson(out, 200, "OK", resp)
    }

    fun handleGetHostDirectories(out: OutputStream) {
        DesktopWebJsonUtils.sendJson(
            out,
            200,
            "OK",
            JSONObject()
                .put("serversDir", paths.serversDir.absolutePath)
                .put("runtimesDir", paths.runtimesDir.absolutePath)
                .put("defaultServersDir", paths.defaultServersDir.absolutePath)
                .put("defaultRuntimesDir", paths.defaultRuntimesDir.absolutePath)
        )
    }

    fun handleUpdateHostDirectories(out: OutputStream, body: String, currentUser: PanelUser, effectiveIp: String) {
        val anyActive = processManager.serverStatuses.value.values.any {
            it == com.devwithzachary.mineserve.model.ServerStatus.RUNNING ||
                it == com.devwithzachary.mineserve.model.ServerStatus.STARTING
        }
        if (anyActive) {
            DesktopWebJsonUtils.sendJson(out, 409, "Conflict", JSONObject().put("error", "Stop all running servers before changing host directories."))
            return
        }
        val j = DesktopWebJsonUtils.parseJson(body)
        val serversDirPath = if (j.has("serversDir")) j.optString("serversDir", "") else null
        val runtimesDirPath = if (j.has("runtimesDir")) j.optString("runtimesDir", "") else null
        paths.updateDirectories(serversDirPath, runtimesDirPath).fold(
            onSuccess = { (srvDir, rtDir) ->
                userRepository.recordAudit(
                    currentUser,
                    "HOST_DIRECTORIES_UPDATE",
                    "host",
                    "servers=${srvDir.absolutePath}, runtimes=${rtDir.absolutePath}",
                    effectiveIp
                )
                DesktopWebJsonUtils.sendJson(
                    out,
                    200,
                    "OK",
                    JSONObject()
                        .put("success", true)
                        .put("serversDir", srvDir.absolutePath)
                        .put("runtimesDir", rtDir.absolutePath)
                        .put("defaultServersDir", paths.defaultServersDir.absolutePath)
                        .put("defaultRuntimesDir", paths.defaultRuntimesDir.absolutePath)
                )
            },
            onFailure = { err ->
                DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", err.message ?: "Invalid directory path"))
            }
        )
    }

    fun handleGetHostHeadless(
        out: OutputStream,
        runningHeadless: Boolean,
        bindHost: String,
        webPort: Int,
        canSwitch: Boolean
    ) {
        DesktopWebJsonUtils.sendJson(
            out,
            200,
            "OK",
            buildHeadlessStatusJson(runningHeadless, bindHost, webPort, canSwitch)
        )
    }

    fun handleUpdateHostHeadless(
        out: OutputStream,
        body: String,
        runningHeadless: Boolean,
        bindHost: String,
        webPort: Int,
        currentUser: PanelUser,
        effectiveIp: String,
        onHeadlessModeChanged: ((Boolean) -> Unit)?,
        onSwitchToHeadlessNow: (() -> Unit)?
    ) {
        val j = DesktopWebJsonUtils.parseJson(body)
        if (j.has("headlessModeEnabled")) {
            val enabled = j.optBoolean("headlessModeEnabled", false)
            DesktopDiagnosticsManager.setHeadlessModeEnabled(paths, enabled)
            onHeadlessModeChanged?.invoke(enabled)
            userRepository.recordAudit(
                currentUser,
                "HOST_HEADLESS_UPDATE",
                "host",
                "headlessMode=$enabled",
                effectiveIp
            )
        }

        val switchNow = j.optBoolean("switchNow", false) && !runningHeadless && onSwitchToHeadlessNow != null
        val resp = buildHeadlessStatusJson(runningHeadless, bindHost, webPort, onSwitchToHeadlessNow != null)
            .put("success", true)
            .put("switchingNow", switchNow)
        DesktopWebJsonUtils.sendJson(out, 200, "OK", resp)

        if (switchNow) {
            userRepository.recordAudit(
                currentUser,
                "HOST_HEADLESS_SWITCH",
                "host",
                "Switched desktop session to headless mode",
                effectiveIp
            )
            Thread({
                try {
                    Thread.sleep(120)
                } catch (_: InterruptedException) { /* Proceed with GUI detach */ }
                onSwitchToHeadlessNow?.invoke()
            }, "mineserve-switch-headless").start()
        }
    }

    private fun buildHeadlessStatusJson(
        runningHeadless: Boolean,
        bindHost: String,
        webPort: Int,
        canSwitch: Boolean
    ): JSONObject {
        val headlessEnabled = DesktopDiagnosticsManager.isHeadlessModeEnabled(paths)
        return JSONObject()
            .put("isDesktopHost", true)
            .put("platform", DesktopPlatform.platformKey)
            .put("platformName", DesktopPlatform.shortName)
            .put("runningHeadless", runningHeadless)
            .put("headlessModeEnabled", headlessEnabled)
            .put("canSwitchNow", !runningHeadless && canSwitch)
            .put("webPort", webPort)
            .put("bindHost", bindHost)
            .put("cliHeadlessCommand", SystemdServiceInstaller.cliCommandForCurrentOs(paths.rootDir, webPort, bindHost))
            .put("cliGuiCommand", SystemdServiceInstaller.guiCommandForCurrentOs())
            .put("serviceConfig", SystemdServiceInstaller.generateForCurrentOs(paths.rootDir, webPort, bindHost))
            .put("serviceInstallHint", SystemdServiceInstaller.serviceInstallHintForCurrentOs())
    }

    fun handleGetJavaStatus(out: OutputStream) {
        val arr = JSONArray()
        PortableJavaManager.SUPPORTED_VERSIONS.forEach { v ->
            arr.put(JSONObject().put("version", v).put("installed", javaManager.isJavaInstalled(v)))
        }
        DesktopWebJsonUtils.sendJson(
            out, 200, "OK",
            JSONObject()
                .put("runtimes", arr)
                .put("installingVersion", installingJavaVersion ?: JSONObject.NULL)
                .put("statusMessage", javaInstallStatus)
                .put("error", javaInstallError ?: "")
        )
    }

    fun handleInstallJava(out: OutputStream, body: String, currentUser: PanelUser, effectiveIp: String) {
        val version = DesktopWebJsonUtils.parseJson(body).optInt("version", 21)
        if (version !in PortableJavaManager.SUPPORTED_VERSIONS) {
            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Unsupported Java version: $version"))
            return
        }
        if (installingJavaVersion != null) {
            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Java $installingJavaVersion is already installing."))
            return
        }
        if (javaManager.isJavaInstalled(version)) {
            DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true).put("message", "Java $version is already installed."))
            return
        }
        installingJavaVersion = version
        javaInstallStatus = "Downloading Adoptium Temurin OpenJDK $version..."
        javaInstallError = null
        userRepository.recordAudit(currentUser, "JAVA_INSTALL", "host", "OpenJDK $version", effectiveIp)
        scopeProvider()?.launch {
            try {
                val res = javaManager.installJava(version) { msg -> javaInstallStatus = msg.take(120) }
                if (res.isSuccess) {
                    javaInstallStatus = "OpenJDK $version installed successfully."
                    javaInstallError = null
                } else {
                    javaInstallError = res.exceptionOrNull()?.message ?: "Java installation failed"
                    javaInstallStatus = ""
                }
            } finally {
                installingJavaVersion = null
            }
        }
        DesktopWebJsonUtils.sendJson(out, 202, "Accepted", JSONObject().put("success", true).put("installingVersion", version))
    }


    fun handleSettings(out: OutputStream, method: String, server: MinecraftServer, body: String, currentUser: PanelUser, effectiveIp: String) {
        if (method == "GET") {
            val props = serverRepository.loadServerProperties(server.id)
            val srvObj = JSONObject()
                .put("id", server.id).put("name", server.name).put("type", server.type.name)
                .put("version", server.version).put("port", server.port)
                .put("allocatedRamMb", server.allocatedRamMb).put("javaVersion", server.javaVersion)
                .put("jvmArgs", server.jvmArgs).put("autoStart", server.autoStart)
                .put("eulaAccepted", server.eulaAccepted).put("serverBuild", server.serverBuild ?: "")
            val propsObj = JSONObject()
                .put("motd", props.motd).put("serverPort", props.serverPort).put("maxPlayers", props.maxPlayers)
                .put("gamemode", props.gamemode).put("difficulty", props.difficulty).put("pvp", props.pvp)
                .put("hardcore", props.hardcore).put("onlineMode", props.onlineMode).put("whiteList", props.whiteList)
                .put("enforceWhitelist", props.enforceWhitelist).put("enableCommandBlock", props.enableCommandBlock)
                .put("spawnMonsters", props.spawnMonsters).put("spawnAnimals", props.spawnAnimals)
                .put("spawnNpcs", props.spawnNpcs).put("allowFlight", props.allowFlight)
                .put("allowNether", props.allowNether).put("viewDistance", props.viewDistance)
                .put("simulationDistance", props.simulationDistance).put("levelName", props.levelName)
                .put("levelSeed", props.levelSeed).put("forceGamemode", props.forceGamemode)
            DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("server", srvObj).put("properties", propsObj))
        } else if (method == "POST") {
            val j = DesktopWebJsonUtils.parseJson(body)
            val sObj = j.optJSONObject("server") ?: JSONObject()
            val pObj = j.optJSONObject("properties") ?: JSONObject()
            val existingProps = serverRepository.loadServerProperties(server.id)
            val newPort = pObj.optInt("serverPort", sObj.optInt("port", existingProps.serverPort)).coerceIn(1, 65535)
            val newMotd = pObj.optString("motd", existingProps.motd)
            val eula = sObj.optBoolean("eulaAccepted", server.eulaAccepted)
            serverRepository.updateServer(
                server.copy(
                    name = sObj.optString("name", server.name).trim().ifBlank { server.name },
                    allocatedRamMb = sObj.optInt("allocatedRamMb", server.allocatedRamMb).coerceAtLeast(256),
                    javaVersion = sObj.optInt("javaVersion", server.javaVersion),
                    port = newPort,
                    motd = newMotd,
                    jvmArgs = sObj.optString("jvmArgs", server.jvmArgs),
                    autoStart = sObj.optBoolean("autoStart", server.autoStart),
                    eulaAccepted = eula
                )
            )
            File(serverRepository.getServerDirectory(server.id), "eula.txt").writeText("eula=$eula\n")
            serverRepository.saveServerProperties(
                server.id,
                existingProps.copy(
                    motd = newMotd,
                    serverPort = newPort,
                    maxPlayers = pObj.optInt("maxPlayers", existingProps.maxPlayers).coerceIn(1, 1000),
                    gamemode = pObj.optString("gamemode", existingProps.gamemode),
                    difficulty = pObj.optString("difficulty", existingProps.difficulty),
                    pvp = pObj.optBoolean("pvp", existingProps.pvp),
                    hardcore = pObj.optBoolean("hardcore", existingProps.hardcore),
                    onlineMode = pObj.optBoolean("onlineMode", existingProps.onlineMode),
                    whiteList = pObj.optBoolean("whiteList", existingProps.whiteList),
                    enforceWhitelist = pObj.optBoolean("enforceWhitelist", existingProps.enforceWhitelist),
                    enableCommandBlock = pObj.optBoolean("enableCommandBlock", existingProps.enableCommandBlock),
                    spawnMonsters = pObj.optBoolean("spawnMonsters", existingProps.spawnMonsters),
                    spawnAnimals = pObj.optBoolean("spawnAnimals", existingProps.spawnAnimals),
                    spawnNpcs = pObj.optBoolean("spawnNpcs", existingProps.spawnNpcs),
                    allowFlight = pObj.optBoolean("allowFlight", existingProps.allowFlight),
                    allowNether = pObj.optBoolean("allowNether", existingProps.allowNether),
                    viewDistance = pObj.optInt("viewDistance", existingProps.viewDistance).coerceIn(2, 32),
                    simulationDistance = pObj.optInt("simulationDistance", existingProps.simulationDistance).coerceIn(2, 32),
                    levelName = pObj.optString("levelName", existingProps.levelName).trim().ifBlank { existingProps.levelName },
                    levelSeed = pObj.optString("levelSeed", existingProps.levelSeed),
                    forceGamemode = pObj.optBoolean("forceGamemode", existingProps.forceGamemode)
                )
            )
            userRepository.recordAudit(currentUser, "SETTINGS_SAVE", server.name, "Updated server settings", effectiveIp)
            DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true))
        } else {
            DesktopWebJsonUtils.sendJson(out, 405, "Method Not Allowed", JSONObject().put("error", "Method not allowed"))
        }
    }


    fun handleSoftwareTypes(out: OutputStream) = provisioning.handleSoftwareTypes(out)
    suspend fun handleSoftwareVersions(out: OutputStream, typeParam: String?) = provisioning.handleSoftwareVersions(out, typeParam)
    fun handleCreateServer(out: OutputStream, body: String, currentUser: PanelUser, effectiveIp: String) =
        provisioning.handleCreateServer(out, body, currentUser, effectiveIp)
    fun handleGetJob(out: OutputStream, jobId: String) = provisioning.handleGetJob(out, jobId)
    suspend fun handleBuildStatus(out: OutputStream, server: MinecraftServer) = provisioning.handleBuildStatus(out, server)
    fun handleUpgradeServer(out: OutputStream, server: MinecraftServer, body: String, currentUser: PanelUser, effectiveIp: String) =
        provisioning.handleUpgradeServer(out, server, body, currentUser, effectiveIp)
    fun handleImportServerZip(out: OutputStream, queryParams: Map<String, String>, zipFile: File, user: PanelUser, effectiveIp: String) =
        provisioning.handleImportServerZip(out, queryParams, zipFile, user, effectiveIp)
    fun handleStartModpackImport(out: OutputStream, serverId: String, queryParams: Map<String, String>, mrpackFile: File, user: PanelUser, effectiveIp: String): Boolean =
        provisioning.handleStartModpackImport(out, serverId, queryParams, mrpackFile, user, effectiveIp)
    fun handleGetModpackJob(out: OutputStream, serverId: String, jobId: String) =
        provisioning.handleGetModpackJob(out, serverId, jobId)

    fun handlePlayers(out: OutputStream, method: String, server: MinecraftServer, sub: String?, body: String, currentUser: PanelUser, effectiveIp: String) =
        filesAndBackups.handlePlayers(out, method, server, sub, body, currentUser, effectiveIp)
    fun handleFilesRoutes(out: OutputStream, method: String, server: MinecraftServer, fileAction: String?, queryParams: Map<String, String>, body: String, currentUser: PanelUser, effectiveIp: String) =
        filesAndBackups.handleFilesRoutes(out, method, server, fileAction, queryParams, body, currentUser, effectiveIp)
    fun handleFileUpload(out: OutputStream, serverId: String, queryParams: Map<String, String>, tmpFile: File, user: PanelUser, effectiveIp: String) =
        filesAndBackups.handleFileUpload(out, serverId, queryParams, tmpFile, user, effectiveIp)
    suspend fun handleBackupsRoutes(out: OutputStream, method: String, server: MinecraftServer, sub: String?, subAction: String?, queryParams: Map<String, String>, body: String, currentUser: PanelUser, effectiveIp: String, requirePerm: (Permission) -> Boolean) =
        filesAndBackups.handleBackupsRoutes(out, method, server, sub, subAction, queryParams, body, currentUser, effectiveIp, requirePerm)
}
