package com.devwithzachary.mineserve.desktop

import com.devwithzachary.mineserve.auth.UserRepository
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.util.ServerModFilter
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopEngineTest {

    @Test
    fun `telemetry reads Linux memory and host info`() {
        val mem = DesktopHostTelemetry.getMemoryInfo()
        assertTrue(mem.totalMb >= 1024L)
        assertTrue(mem.maxAllocatableMb >= 1024)
        assertTrue(mem.defaultRamMb in 1024..mem.maxAllocatableMb)
        assertTrue(DesktopHostTelemetry.getHostDisplayName().isNotBlank())
    }

    @Test
    fun `server repository CRUD, properties, files, and backup retention`() = runBlocking {
        val tempRoot = Files.createTempDirectory("mineserve_linux_repo_test").toFile()
        try {
            val paths = DesktopDataPaths(tempRoot)
            val repo = DesktopServerRepository(paths)

            val created = repo.createServer(
                name = "Linux Survival",
                type = ServerType.PAPER,
                version = "26.1.2",
                port = 25565,
                ramMb = 2048,
                motd = "Hello Linux"
            )
            assertNotNull(repo.getServer(created.id))
            assertEquals(25, created.javaVersion)
            assertEquals("Hello Linux", repo.loadServerProperties(created.id).motd)

            // File operations
            assertTrue(repo.createDirectory(created.id, "", "world"))
            assertTrue(repo.createFile(created.id, "world", "level.txt", "seed=12345"))
            assertEquals("seed=12345", repo.readFile(created.id, "world/level.txt"))
            assertTrue(repo.renameFileOrDirectory(created.id, "world/level.txt", "level_renamed.txt"))
            assertEquals("seed=12345", repo.readFile(created.id, "world/level_renamed.txt"))

            // Backup retention policy (keep max 2)
            repeat(4) {
                Thread.sleep(15)
                assertTrue(repo.createBackup(created.id, worldOnly = true, retentionLimit = 2).isSuccess)
            }
            assertEquals(2, repo.listBackups(created.id).size)

            assertTrue(repo.deleteServer(created.id))
            assertEquals(0, repo.servers.value.size)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `cli parser and systemd service unit generation`() {
        val opts = parseCliArgs(arrayOf("--headless", "--verbose", "--port", "9090", "--bind", "127.0.0.1", "--data-dir", "/srv/mineserve"))
        assertTrue(opts.headless)
        assertTrue(opts.verbose)
        assertEquals(9090, opts.port)
        assertEquals("127.0.0.1", opts.bindHost)
        assertEquals(File("/srv/mineserve").path, opts.dataDir.path)

        val resetAuto = parseCliArgs(arrayOf("--reset-admin"))
        assertTrue(resetAuto.resetAdmin)
        assertEquals(null, resetAuto.resetPassword)

        val resetCustom = parseCliArgs(arrayOf("--reset-admin", "mySecret99"))
        assertTrue(resetCustom.resetAdmin)
        assertEquals("mySecret99", resetCustom.resetPassword)

        val fw = DesktopFirewallChecker.checkInboundPort(25565, isUdp = false)
        assertNotNull(fw.firewallName)

        val tempModsRoot = Files.createTempDirectory("mineserve_modfilter_test").toFile()
        try {
            val modsDir = File(tempModsRoot, "mods").apply { mkdirs() }
            File(modsDir, "ImmediatelyFast-NeoForge-1.17.1+26.3.jar").writeText("client-mod")
            File(modsDir, "[钠] sodium-neoforge-0.9.3.jar").writeText("client-mod-2")
            File(modsDir, "lithium-neoforge-0.26.3.jar").writeText("server-mod")
            val disabled = ServerModFilter.disableClientOnlyMods(tempModsRoot)
            assertEquals(2, disabled.size)
            assertTrue(File(modsDir, "ImmediatelyFast-NeoForge-1.17.1+26.3.jar.disabled").exists())
            assertTrue(File(modsDir, "[钠] sodium-neoforge-0.9.3.jar.disabled").exists())
            assertTrue(File(modsDir, "lithium-neoforge-0.26.3.jar").exists())
        } finally {
            tempModsRoot.deleteRecursively()
        }

        val unit = SystemdServiceInstaller.generateServiceUnit(
            user = "mc",
            execPath = "/usr/bin/mineserve",
            dataDir = File("/srv/mineserve"),
            port = 9090,
            bindHost = "0.0.0.0"
        )
        assertTrue(unit.contains("User=mc"))
        assertTrue(unit.contains("ExecStart=/usr/bin/mineserve --headless --bind 0.0.0.0 --port 9090 --data-dir ${File("/srv/mineserve").absolutePath}"))
    }

    @Test
    fun `linux web server serves auth, system info, and server list`() {
        val tempRoot = Files.createTempDirectory("mineserve_linux_web_test").toFile()
        val paths = DesktopDataPaths(tempRoot)
        val userRepo = UserRepository(paths.rootDir)
        userRepo.ensureDefaultOwner("admin", "secret123")
        val serverRepo = DesktopServerRepository(paths)
        val javaMgr = PortableJavaManager(paths)
        val softwareMgr = DesktopServerSoftwareManager(serverRepo, javaMgr)
        val procMgr = DesktopProcessManager(serverRepo, javaMgr)
        val cloudMgr = DesktopCloudManager(paths)
        val netMgr = DesktopNetworkManager(paths, cloudManager = cloudMgr)

        val web = DesktopWebServer(
            bindHost = "127.0.0.1",
            port = 0, // ephemeral free port
            paths = paths,
            serverRepository = serverRepo,
            processManager = procMgr,
            softwareManager = softwareMgr,
            javaManager = javaMgr,
            networkManager = netMgr,
            cloudManager = cloudMgr,
            userRepository = userRepo
        )
        try {
            assertTrue(web.start())
            val baseUrl = "http://127.0.0.1:${web.actualPort}"

            // Static index.html loads
            val indexConn = (URL("$baseUrl/").openConnection() as HttpURLConnection)
            assertEquals(200, indexConn.responseCode)
            val html = indexConn.inputStream.bufferedReader().readText()
            assertTrue(html.contains("MineServe"))

            // Unauthenticated /api/me returns 401
            val unauthConn = (URL("$baseUrl/api/me").openConnection() as HttpURLConnection)
            assertEquals(401, unauthConn.responseCode)

            // Login returns bearer token
            val loginConn = (URL("$baseUrl/api/login").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.write("""{"username":"admin","password":"secret123"}""".toByteArray())
            }
            assertEquals(200, loginConn.responseCode)
            val loginJson = JSONObject(loginConn.inputStream.bufferedReader().readText())
            val token = loginJson.getString("token")
            assertTrue(token.isNotBlank())

            // Authenticated /api/system returns Desktop Native info
            val sysConn = (URL("$baseUrl/api/system").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Authorization", "Bearer $token")
            }
            assertEquals(200, sysConn.responseCode)
            val sysJson = JSONObject(sysConn.inputStream.bufferedReader().readText())
            assertEquals(DesktopPlatform.platformKey, sysJson.getString("platform"))
            assertTrue(sysJson.getBoolean("isDesktopHost"))
            assertTrue(sysJson.getLong("deviceTotalRamMb") >= 1024L)

            // Authenticated /api/servers returns empty array
            val srvConn = (URL("$baseUrl/api/servers").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Authorization", "Bearer $token")
            }
            assertEquals(200, srvConn.responseCode)
            val arr = JSONArray(srvConn.inputStream.bufferedReader().readText())
            assertEquals(0, arr.length())
            assertFalse(web.actualPort == 0)

            // Sibling-directory traversal rejected in DesktopServerRepository
            val paperSrv = serverRepo.createServer("Survival", ServerType.PAPER, "1.21.4", 25565, 2048, "MOTD")
            val siblingDir = File(paths.serversDir, "${paperSrv.id}_evil").apply { mkdirs() }
            File(siblingDir, "secret.txt").writeText("secret")
            assertTrue(serverRepo.listDirectory(paperSrv.id, "../${paperSrv.id}_evil").isEmpty())
            assertFalse(serverRepo.writeFile("../${paperSrv.id}_evil", "pwn.txt", "bad"))

            // Binary upload cannot target `..` to overwrite panel_users.json
            val origUsersBytes = File(paths.rootDir, "panel_users.json").readBytes()
            val badUpload = (URL("$baseUrl/api/servers/../files/upload?name=panel_users.json").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                outputStream.write("""[]""".toByteArray())
            }
            assertTrue(badUpload.responseCode in listOf(400, 404))
            assertEquals(String(origUsersBytes), File(paths.rootDir, "panel_users.json").readText())

            // GET /delete is rejected with 405 and unknown action returns 404
            val getDelConn = (URL("$baseUrl/api/servers/${paperSrv.id}/delete").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Authorization", "Bearer $token")
            }
            assertEquals(405, getDelConn.responseCode)
            assertNotNull(serverRepo.getServer(paperSrv.id))

            val unknownConn = (URL("$baseUrl/api/servers/${paperSrv.id}/does_not_exist").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Authorization", "Bearer $token")
            }
            assertEquals(404, unknownConn.responseCode)

            // Scheduled task toggle & delete operate cleanly without duplicating tasks
            val addTaskConn = (URL("$baseUrl/api/servers/${paperSrv.id}/automation/tasks/add").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json")
                outputStream.write("""{"name":"Nightly","taskType":"RESTART","frequency":"INTERVAL","intervalMinutes":60}""".toByteArray())
            }
            assertEquals(200, addTaskConn.responseCode)
            val addedTask = serverRepo.getServer(paperSrv.id)!!.automationConfig.scheduledTasks.single()
            assertTrue(addedTask.enabled)

            val toggleConn = (URL("$baseUrl/api/servers/${paperSrv.id}/automation/tasks/toggle").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json")
                outputStream.write("""{"taskId":"${addedTask.id}"}""".toByteArray())
            }
            assertEquals(200, toggleConn.responseCode)
            val afterToggle = serverRepo.getServer(paperSrv.id)!!.automationConfig.scheduledTasks
            assertEquals(1, afterToggle.size)
            assertFalse(afterToggle.single().enabled)

            val delTaskConn = (URL("$baseUrl/api/servers/${paperSrv.id}/automation/tasks/delete").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json")
                outputStream.write("""{"taskId":"${addedTask.id}"}""".toByteArray())
            }
            assertEquals(200, delTaskConn.responseCode)
            assertEquals(0, serverRepo.getServer(paperSrv.id)!!.automationConfig.scheduledTasks.size)

            // Players endpoint reads whitelist.json & ops.json from disk
            val srvDir = serverRepo.getServerDirectory(paperSrv.id)
            File(srvDir, "whitelist.json").writeText("""[{"uuid":"00000000-0000-0000-0000-000000000001","name":"Steve"}]""")
            File(srvDir, "ops.json").writeText("""[{"uuid":"00000000-0000-0000-0000-000000000001","name":"Steve","level":4}]""")
            val playersConn = (URL("$baseUrl/api/servers/${paperSrv.id}/players").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Authorization", "Bearer $token")
            }
            assertEquals(200, playersConn.responseCode)
            val playersJson = JSONObject(playersConn.inputStream.bufferedReader().readText())
            assertEquals("Steve", playersJson.getJSONArray("whitelist").getJSONObject(0).getString("name"))
            assertEquals(4, playersJson.getJSONArray("ops").getJSONObject(0).getInt("level"))

            // Velocity proxy config persists routes, writes velocity.toml, and binds backend loopback
            val proxySrv = serverRepo.createServer("LobbyProxy", ServerType.VELOCITY, "3.4.0", 25577, 1024, "Proxy")
            val proxySaveConn = (URL("$baseUrl/api/servers/${proxySrv.id}/proxy").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json")
                outputStream.write("""{"onlineMode":true,"linkedServerIds":["${paperSrv.id}"],"bindBackendsLoopback":true}""".toByteArray())
            }
            assertEquals(200, proxySaveConn.responseCode)
            val proxyDir = serverRepo.getServerDirectory(proxySrv.id)
            val velocityToml = File(proxyDir, "velocity.toml").readText()
            assertTrue(velocityToml.contains("""127.0.0.1:${paperSrv.port}"""))
            assertTrue(File(proxyDir, "forwarding.secret").exists())
            val backendProps = serverRepo.loadServerProperties(paperSrv.id)
            assertEquals("127.0.0.1", backendProps.serverIp)
            assertFalse(backendProps.onlineMode)
        } finally {
            web.stop()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `DesktopDataPaths updateDirectories persists custom paths and resets cleanly`() {
        val tempRoot = Files.createTempDirectory("mineserve-paths-test").toFile()
        try {
            val customServers = File(tempRoot, "custom-servers")
            val customRuntimes = File(tempRoot, "custom-runtimes")
            val regularFile = File(tempRoot, "not-a-dir").apply { writeText("x") }

            val paths = DesktopDataPaths(tempRoot)
            assertTrue(paths.updateDirectories("relative/path", null).isFailure)
            assertTrue(paths.updateDirectories(regularFile.absolutePath, null).isFailure)

            val updated = paths.updateDirectories(customServers.absolutePath, customRuntimes.absolutePath)
            assertTrue(updated.isSuccess)
            assertEquals(customServers.absolutePath, paths.serversDir.absolutePath)
            assertEquals(customRuntimes.absolutePath, paths.runtimesDir.absolutePath)

            // Reload from desktop_config.json
            val reloaded = DesktopDataPaths(tempRoot)
            assertEquals(customServers.absolutePath, reloaded.serversDir.absolutePath)
            assertEquals(customRuntimes.absolutePath, reloaded.runtimesDir.absolutePath)

            // Blank resets to defaults
            val reset = reloaded.updateDirectories("", "")
            assertTrue(reset.isSuccess)
            assertEquals(reloaded.defaultServersDir.absolutePath, reloaded.serversDir.absolutePath)
            assertEquals(reloaded.defaultRuntimesDir.absolutePath, reloaded.runtimesDir.absolutePath)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `AuditLogCsvExporter escapes cells and formats ISO timestamps`() {
        val entries = listOf(
            com.devwithzachary.mineserve.auth.AuditLogEntry(
                id = "audit-1",
                timestamp = 0L,
                username = "alex_mod",
                role = "MODERATOR",
                action = "CONSOLE_CMD",
                target = "srv-1",
                details = "say \"hello\", world",
                clientIp = "127.0.0.1"
            )
        )
        val csv = com.devwithzachary.mineserve.auth.AuditLogCsvExporter.toCsv(entries).trim().lines()
        assertEquals(2, csv.size)
        assertEquals("Timestamp,Username,Role,Action,Target,Details,IP", csv[0])
        assertEquals(
            """"1970-01-01T00:00:00.000Z","alex_mod","MODERATOR","CONSOLE_CMD","srv-1","say ""hello"", world","127.0.0.1"""",
            csv[1]
        )
    }

    @Test
    fun `DesktopPlatform detects OS names and default data paths across Linux, macOS, and Windows`() {
        assertEquals(DesktopOs.LINUX, DesktopPlatform.detectOsFromName("Linux"))
        assertEquals(DesktopOs.MACOS, DesktopPlatform.detectOsFromName("Mac OS X"))
        assertEquals(DesktopOs.MACOS, DesktopPlatform.detectOsFromName("Darwin"))
        assertEquals(DesktopOs.WINDOWS, DesktopPlatform.detectOsFromName("Windows 11"))

        assertEquals(
            File("/home/zach/.local/share/mineserve").path,
            DesktopDataPaths.defaultDataDirFor(DesktopOs.LINUX, "/home/zach", emptyMap()).path
        )
        assertEquals(
            File("/custom/xdg/mineserve").path,
            DesktopDataPaths.defaultDataDirFor(DesktopOs.LINUX, "/home/zach", mapOf("XDG_DATA_HOME" to "/custom/xdg")).path
        )
        assertEquals(
            File("/Users/zach/Library/Application Support/MineServe").path,
            DesktopDataPaths.defaultDataDirFor(DesktopOs.MACOS, "/Users/zach", emptyMap()).path
        )
        assertEquals(
            File("C:/Users/zach/AppData/Roaming/MineServe").path,
            DesktopDataPaths.defaultDataDirFor(DesktopOs.WINDOWS, "C:/Users/zach", emptyMap()).path
        )
        assertEquals(
            File("D:/RoamingAppData/MineServe").path,
            DesktopDataPaths.defaultDataDirFor(DesktopOs.WINDOWS, "C:/Users/zach", mapOf("APPDATA" to "D:/RoamingAppData")).path
        )
        assertEquals(
            File("C:/Users/zach/AppData/Local/MineServe").path,
            DesktopDataPaths.legacyWindowsDataDirFor("C:/Users/zach", emptyMap()).path
        )
        assertEquals(
            File("D:/LocalAppData/MineServe").path,
            DesktopDataPaths.legacyWindowsDataDirFor("C:/Users/zach", mapOf("LOCALAPPDATA" to "D:/LocalAppData")).path
        )
    }

    @Test
    fun `PortableJavaManager builds Adoptium URLs including macOS arm64 Java 8 Rosetta fallback`() {
        assertEquals(
            "https://api.adoptium.net/v3/binary/latest/21/ga/linux/x64/jre/hotspot/normal/eclipse",
            PortableJavaManager.adoptiumDownloadUrl(21, DesktopOs.LINUX, "x64")
        )
        assertEquals(
            "https://api.adoptium.net/v3/binary/latest/21/ga/mac/aarch64/jre/hotspot/normal/eclipse",
            PortableJavaManager.adoptiumDownloadUrl(21, DesktopOs.MACOS, "aarch64")
        )
        assertEquals(
            "https://api.adoptium.net/v3/binary/latest/8/ga/mac/x64/jre/hotspot/normal/eclipse",
            PortableJavaManager.adoptiumDownloadUrl(8, DesktopOs.MACOS, "aarch64")
        )
        assertEquals(
            "https://api.adoptium.net/v3/binary/latest/21/ga/windows/x64/jre/hotspot/normal/eclipse",
            PortableJavaManager.adoptiumDownloadUrl(21, DesktopOs.WINDOWS, "x64")
        )
    }

    @Test
    fun `SystemdServiceInstaller generates launchd plist, Windows startup script, and host telemetry runs safely`() {
        val plist = SystemdServiceInstaller.generateLaunchdPlist(
            execPath = "/Applications/MineServe.app/Contents/MacOS/MineServe",
            dataDir = File("/Users/zach/Library/Application Support/MineServe"),
            port = 8080,
            bindHost = "0.0.0.0"
        )
        assertTrue(plist.contains("<string>com.devwithzachary.mineserve</string>"))
        assertTrue(plist.contains("<string>--headless</string>"))

        val bat = SystemdServiceInstaller.generateWindowsStartupScript(
            execPath = "C:\\Program Files\\MineServe\\MineServe.exe",
            dataDir = File("C:/Users/zach/AppData/Roaming/MineServe"),
            port = 8080,
            bindHost = "0.0.0.0"
        )
        assertTrue(bat.contains("--headless --bind 0.0.0.0 --port 8080"))

        val selfPid = ProcessHandle.current().pid()
        assertTrue(DesktopHostTelemetry.getProcessCpuPercent(selfPid) >= 0f)
        assertTrue(DesktopHostTelemetry.getProcessRssMb(selfPid) >= 0L)
    }

    @Test
    fun `CronExpression, DiscordWebhookClient, StandbyPingManager, and DesktopSchedulerManager execute due tasks`() = runBlocking {
        // CronExpression
        val cron = com.devwithzachary.mineserve.engine.CronExpression.parse("*/15 * * * *")
        assertNotNull(cron)
        val nextCron = cron!!.next(1_700_000_000_000L)
        assertTrue(nextCron > 1_700_000_000_000L)

        // DiscordWebhookClient
        assertTrue(com.devwithzachary.mineserve.net.discord.DiscordWebhookClient.isValidWebhookUrl("https://discord.com/api/webhooks/123456/abcdef"))
        assertFalse(com.devwithzachary.mineserve.net.discord.DiscordWebhookClient.isValidWebhookUrl("https://example.com/hook"))
        val embed = com.devwithzachary.mineserve.net.discord.DiscordWebhookClient.buildEmbedPayload(
            title = "Server Online",
            description = "Test",
            color = 0x10B981,
            serverName = "Survival"
        )
        assertTrue(embed.contains("Server Online"))

        // DesktopSchedulerManager evaluateTasksOnce runs a due WORLD_BACKUP task
        val tempRoot = Files.createTempDirectory("mineserve_sched_test").toFile()
        try {
            val paths = DesktopDataPaths(tempRoot)
            val repo = DesktopServerRepository(paths)
            val javaMgr = PortableJavaManager(paths)
            val procMgr = DesktopProcessManager(repo, javaMgr)
            val scheduler = DesktopSchedulerManager(repo, procMgr)

            val created = repo.createServer("SchedTest", ServerType.PAPER, "1.21.4", 25565, 2048, "MOTD")
            repo.createDirectory(created.id, "", "world")
            repo.createFile(created.id, "world", "level.dat", "data")

            val now = 1_700_000_000_000L
            val dueTask = com.devwithzachary.mineserve.model.ScheduledTask(
                serverId = created.id,
                name = "Auto World Backup",
                enabled = true,
                taskType = com.devwithzachary.mineserve.model.ScheduledTaskType.WORLD_BACKUP,
                frequency = com.devwithzachary.mineserve.model.ScheduleFrequency.INTERVAL,
                intervalMinutes = 30,
                nextRunTimestamp = now - 1000L
            )
            val updatedAuto = created.automationConfig.copy(scheduledTasks = listOf(dueTask))
            repo.updateServer(created.copy(automationConfig = updatedAuto))

            scheduler.evaluateTasksOnce(now)
            val after = repo.getServer(created.id)!!
            val ranTask = after.automationConfig.scheduledTasks.single()
            assertEquals(now, ranTask.lastRunTimestamp)
            assertEquals(now + 30 * 60_000L, ranTask.nextRunTimestamp)
            assertEquals(1, repo.listBackups(created.id).size)

            // StandbyPingManager lifecycle on an ephemeral free port
            val freePort = java.net.ServerSocket(0).use { it.localPort }
            val standbySrv = after.copy(port = freePort)
            com.devwithzachary.mineserve.engine.StandbyPingManager.instance.startStandby(standbySrv) {}
            assertTrue(com.devwithzachary.mineserve.engine.StandbyPingManager.instance.isStandbyActive(standbySrv.id))
            com.devwithzachary.mineserve.engine.StandbyPingManager.instance.stopStandby(standbySrv.id)
            assertFalse(com.devwithzachary.mineserve.engine.StandbyPingManager.instance.isStandbyActive(standbySrv.id))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `CrashLogAnalyzer, WorldPregenManager, and DesktopProxyConfigWriter work across desktop`() {
        // CrashLogAnalyzer
        val javaReport = com.devwithzachary.mineserve.engine.CrashLogAnalyzer.parseLogContent(
            "java.lang.UnsupportedClassVersionError: net/minecraft/server/Main has been compiled by a more recent version of the Java Runtime (class file version 65.0), this version of the Java Runtime only recognizes class file versions up to 61.0"
        )
        assertNotNull(javaReport)
        assertEquals(com.devwithzachary.mineserve.model.CrashIssueType.INCOMPATIBLE_JAVA_VERSION, javaReport!!.issueType)

        val eulaReport = com.devwithzachary.mineserve.engine.CrashLogAnalyzer.parseLogContent("You need to agree to the EULA in order to run the server.")
        assertNotNull(eulaReport)
        assertEquals(com.devwithzachary.mineserve.model.CrashIssueType.EULA_NOT_ACCEPTED, eulaReport!!.issueType)

        // WorldPregenManager
        val tempRoot = Files.createTempDirectory("mineserve_desktop_test").toFile()
        try {
            val paths = DesktopDataPaths(tempRoot)
            val repo = DesktopServerRepository(paths)
            val proxy = repo.createServer("VelocityProxy", ServerType.VELOCITY, "3.4.0", 25577, 1024, "Proxy")
            val lobby = repo.createServer("Lobby", ServerType.PAPER, "1.21.4", 25566, 2048, "Lobby")

            val lobbyDir = repo.getServerDirectory(lobby.id)
            val pluginsDir = File(lobbyDir, "plugins").apply { mkdirs() }
            File(pluginsDir, "Chunky-1.4.0.jar").writeText("stub")
            assertTrue(com.devwithzachary.mineserve.engine.WorldPregenManager.hasChunkyInstalled(lobbyDir))

            val cmds = mutableListOf<String>()
            com.devwithzachary.mineserve.engine.WorldPregenManager.startPregen(
                serverId = lobby.id,
                serverDir = lobbyDir,
                dimension = com.devwithzachary.mineserve.model.DimensionType.OVERWORLD,
                centerX = 0,
                centerZ = 0,
                radiusBlocks = 500
            ) { cmds.add(it) }
            assertTrue(com.devwithzachary.mineserve.engine.WorldPregenManager.getState(lobby.id).isRunning)
            assertTrue(cmds.any { it == "chunky start" })
            com.devwithzachary.mineserve.engine.WorldPregenManager.stopPregen(lobby.id) { cmds.add(it) }
            assertFalse(com.devwithzachary.mineserve.engine.WorldPregenManager.getState(lobby.id).isRunning)

            // DesktopProxyConfigWriter
            val cfg = com.devwithzachary.mineserve.model.ProxyServerConfig(
                onlineMode = true,
                routes = listOf(com.devwithzachary.mineserve.model.ProxyRoute("lobby", lobby.id, "127.0.0.1", lobby.port))
            )
            DesktopProxyConfigWriter.saveAndApplyProxyConfig(proxy, cfg, repo)
            val proxyDir = repo.getServerDirectory(proxy.id)
            assertTrue(File(proxyDir, "velocity.toml").exists())
            assertTrue(File(proxyDir, "forwarding.secret").exists())
            val lobbyProps = repo.loadServerProperties(lobby.id)
            assertEquals("127.0.0.1", lobbyProps.serverIp)
            assertFalse(lobbyProps.onlineMode)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `DesktopDataPaths migrates legacy Windows user data without touching jpackage installer files`() {
        val tempRoot = Files.createTempDirectory("mineserve-win-migrate-test").toFile()
        try {
            val legacyDir = File(tempRoot, "LocalAppData/MineServe").apply { mkdirs() }
            val targetDir = File(tempRoot, "Roaming/MineServe")
            val externalRuntimesDir = File(tempRoot, "CustomRuntimes").apply { mkdirs() }

            // Simulate jpackage installation files that must stay in the install folder
            File(legacyDir, "MineServe.exe").writeText("exe-binary")
            File(legacyDir, ".jpackage.xml").writeText("<jpackage-state/>")
            File(legacyDir, "app").apply { mkdirs() }.let { File(it, "mineserve.jar").writeText("jar") }
            File(legacyDir, "runtime/bin").apply { mkdirs() }.let { File(it, "java.exe").writeText("java") }

            // Simulate user data created by an older Windows build
            File(legacyDir, "servers.json").writeText("""[{"id":"srv1","name":"SMP"}]""")
            File(legacyDir, "desktop_ui.json").writeText("""{"darkTheme":true}""")
            File(legacyDir, "panel_users.json").writeText("""[{"username":"admin"}]""")
            File(legacyDir, "cloud_account.json").writeText("""{"email":"a@b.com"}""")
            File(legacyDir, "playit.toml").writeText("secret = \"abc\"")
            File(legacyDir, "desktop_config.json").writeText(
                org.json.JSONObject()
                    .put("serversDir", File(legacyDir, "servers").absolutePath)
                    .put("runtimesDir", externalRuntimesDir.absolutePath)
                    .toString(2)
            )
            File(legacyDir, "servers/srv1/world").apply { mkdirs() }.let {
                File(it, "level.dat").writeText("world-data")
            }
            File(legacyDir, "runtimes/java/21/bin").apply { mkdirs() }.let {
                File(it, "java.exe").writeText("jdk21")
            }

            assertTrue(DesktopDataPaths.migrateLegacyWindowsDataIfNeeded(legacyDir, targetDir))

            // User data moved to targetDir
            assertTrue(File(targetDir, "servers.json").isFile)
            assertTrue(File(targetDir, "desktop_ui.json").isFile)
            assertTrue(File(targetDir, "panel_users.json").isFile)
            assertTrue(File(targetDir, "cloud_account.json").isFile)
            assertTrue(File(targetDir, "playit.toml").isFile)
            assertEquals("world-data", File(targetDir, "servers/srv1/world/level.dat").readText())
            assertEquals("jdk21", File(targetDir, "runtimes/java/21/bin/java.exe").readText())

            // jpackage installer files remain untouched in legacyDir and were not copied
            assertTrue(File(legacyDir, "MineServe.exe").isFile)
            assertTrue(File(legacyDir, ".jpackage.xml").isFile)
            assertTrue(File(legacyDir, "app/mineserve.jar").isFile)
            assertTrue(File(legacyDir, "runtime/bin/java.exe").isFile)
            assertFalse(File(targetDir, "MineServe.exe").exists())
            assertFalse(File(targetDir, "app").exists())
            assertFalse(File(targetDir, "runtime").exists())

            // Legacy serversDir override inside install folder is cleared, external runtimesDir is kept
            val migratedCfg = org.json.JSONObject(File(targetDir, "desktop_config.json").readText())
            assertFalse(migratedCfg.has("serversDir"))
            assertEquals(externalRuntimesDir.absolutePath, migratedCfg.getString("runtimesDir"))

            // Idempotent on second call
            File(targetDir, "servers.json").writeText("""[{"id":"srv1","name":"UpdatedSMP"}]""")
            assertFalse(DesktopDataPaths.migrateLegacyWindowsDataIfNeeded(legacyDir, targetDir))
            assertTrue(File(targetDir, "servers.json").readText().contains("UpdatedSMP"))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `DesktopServerRepository backs up servers json and recovers from missing or corrupt index`() {
        val tempRoot = Files.createTempDirectory("mineserve-repo-recover-test").toFile()
        try {
            val paths = DesktopDataPaths(tempRoot)
            val repo = DesktopServerRepository(paths)
            val created = repo.createServer(
                name = "Survival",
                type = com.devwithzachary.mineserve.model.ServerType.PAPER,
                version = "1.21.4",
                port = 25565,
                ramMb = 2048,
                motd = "Hello"
            )
            assertTrue(paths.serversJson.isFile)
            assertTrue(File(repo.getServerDirectory(created.id), "server_config.json").isFile)

            // Recover when servers.json is deleted
            assertTrue(paths.serversJson.delete())
            val recoveredMissing = DesktopServerRepository(paths)
            assertEquals(1, recoveredMissing.servers.value.size)
            assertEquals(created.id, recoveredMissing.servers.value.first().id)
            assertTrue(paths.serversJson.isFile)

            // Recover when servers.json is corrupted
            paths.serversJson.writeText("{not-valid-json")
            val recoveredCorrupt = DesktopServerRepository(paths)
            assertEquals(1, recoveredCorrupt.servers.value.size)
            assertEquals("Survival", recoveredCorrupt.servers.value.first().name)
            val corruptBackups = tempRoot.listFiles { _, name -> name.startsWith("servers.json.corrupt.") }
            assertNotNull(corruptBackups)
            assertTrue(corruptBackups!!.isNotEmpty())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `headless CLI flags, resolution matrix, persistence, and cross-platform service helpers work`() {
        val headlessOnly = parseCliArgs(arrayOf("--headless"))
        assertTrue(headlessOnly.headless)
        assertFalse(headlessOnly.forceGui)

        val guiOnly = parseCliArgs(arrayOf("--gui"))
        assertFalse(guiOnly.headless)
        assertTrue(guiOnly.forceGui)

        val guiOverridesHeadless = parseCliArgs(arrayOf("--headless", "--gui"))
        assertFalse(guiOverridesHeadless.headless)
        assertTrue(guiOverridesHeadless.forceGui)

        val headlessOverridesGui = parseCliArgs(arrayOf("--gui", "--headless"))
        assertTrue(headlessOverridesGui.headless)
        assertFalse(headlessOverridesGui.forceGui)

        assertTrue(resolveHeadlessMode(headlessOnly, persistedHeadless = false, environmentHeadless = false))
        assertFalse(resolveHeadlessMode(guiOnly, persistedHeadless = true, environmentHeadless = false))
        assertTrue(resolveHeadlessMode(CliOptions(), persistedHeadless = true, environmentHeadless = false))
        assertFalse(resolveHeadlessMode(CliOptions(), persistedHeadless = false, environmentHeadless = false))
        assertTrue(resolveHeadlessMode(guiOnly, persistedHeadless = false, environmentHeadless = true))

        val tempRoot = Files.createTempDirectory("mineserve-headless-prefs-test").toFile()
        try {
            val paths = DesktopDataPaths(tempRoot)
            assertFalse(DesktopDiagnosticsManager.isHeadlessModeEnabled(paths))
            DesktopDiagnosticsManager.setHeadlessModeEnabled(paths, true)
            assertTrue(DesktopDiagnosticsManager.isHeadlessModeEnabled(paths))
            DesktopDiagnosticsManager.setHeadlessModeEnabled(paths, false)
            assertFalse(DesktopDiagnosticsManager.isHeadlessModeEnabled(paths))
        } finally {
            tempRoot.deleteRecursively()
        }

        val sampleDir = File("/srv/mineserve")
        assertTrue(SystemdServiceInstaller.cliCommandForOs(DesktopOs.LINUX, sampleDir, 8080, "0.0.0.0").contains("mineserve --headless"))
        assertTrue(SystemdServiceInstaller.cliCommandForOs(DesktopOs.MACOS, sampleDir, 8080, "0.0.0.0").contains("MineServe.app/Contents/MacOS/MineServe --headless"))
        assertTrue(SystemdServiceInstaller.cliCommandForOs(DesktopOs.WINDOWS, sampleDir, 8080, "0.0.0.0").contains("MineServe.exe\" --headless"))

        assertEquals("mineserve --gui", SystemdServiceInstaller.guiCommandForOs(DesktopOs.LINUX))
        assertTrue(SystemdServiceInstaller.guiCommandForOs(DesktopOs.MACOS).endsWith("--gui"))
        assertTrue(SystemdServiceInstaller.guiCommandForOs(DesktopOs.WINDOWS).endsWith("--gui"))

        assertTrue(SystemdServiceInstaller.serviceInstallHintForOs(DesktopOs.LINUX).contains("systemctl"))
        assertTrue(SystemdServiceInstaller.serviceInstallHintForOs(DesktopOs.MACOS).contains("launchctl"))
        assertTrue(SystemdServiceInstaller.serviceInstallHintForOs(DesktopOs.WINDOWS).contains("Task Scheduler"))
    }

    @Test
    fun `web server host headless endpoint persists preference and triggers live switch`() {
        val tempRoot = Files.createTempDirectory("mineserve-headless-web-test").toFile()
        val paths = DesktopDataPaths(tempRoot)
        val userRepo = UserRepository(paths.rootDir)
        userRepo.ensureDefaultOwner("admin", "secret123")
        val serverRepo = DesktopServerRepository(paths)
        val javaMgr = PortableJavaManager(paths)
        val softwareMgr = DesktopServerSoftwareManager(serverRepo, javaMgr)
        val procMgr = DesktopProcessManager(serverRepo, javaMgr)
        val cloudMgr = DesktopCloudManager(paths)
        val netMgr = DesktopNetworkManager(paths, cloudManager = cloudMgr)

        val changedValues = mutableListOf<Boolean>()
        val switchLatch = java.util.concurrent.CountDownLatch(1)

        val web = DesktopWebServer(
            bindHost = "127.0.0.1",
            port = 0,
            paths = paths,
            serverRepository = serverRepo,
            processManager = procMgr,
            softwareManager = softwareMgr,
            javaManager = javaMgr,
            networkManager = netMgr,
            cloudManager = cloudMgr,
            userRepository = userRepo,
            initialRunningHeadless = false,
            onHeadlessModeChanged = { changedValues.add(it) },
            onSwitchToHeadlessNow = { switchLatch.countDown() }
        )

        try {
            assertTrue(web.start())
            val baseUrl = "http://127.0.0.1:${web.actualPort}"

            val loginConn = (URL("$baseUrl/api/login").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.write("""{"username":"admin","password":"secret123"}""".toByteArray())
            }
            assertEquals(200, loginConn.responseCode)
            val token = JSONObject(loginConn.inputStream.bufferedReader().readText()).getString("token")

            val getConn = (URL("$baseUrl/api/host/headless").openConnection() as HttpURLConnection).apply {
                setRequestProperty("Authorization", "Bearer $token")
            }
            assertEquals(200, getConn.responseCode)
            val getJson = JSONObject(getConn.inputStream.bufferedReader().readText())
            assertFalse(getJson.getBoolean("runningHeadless"))
            assertFalse(getJson.getBoolean("headlessModeEnabled"))
            assertTrue(getJson.getBoolean("canSwitchNow"))
            assertTrue(getJson.getString("cliHeadlessCommand").contains("--headless"))
            assertTrue(getJson.getString("cliGuiCommand").contains("--gui"))

            val postToggleConn = (URL("$baseUrl/api/host/headless").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/json")
                outputStream.write("""{"headlessModeEnabled":true,"switchNow":true}""".toByteArray())
            }
            assertEquals(200, postToggleConn.responseCode)
            val postJson = JSONObject(postToggleConn.inputStream.bufferedReader().readText())
            assertTrue(postJson.getBoolean("success"))
            assertTrue(postJson.getBoolean("headlessModeEnabled"))
            assertTrue(postJson.getBoolean("switchingNow"))
            assertTrue(DesktopDiagnosticsManager.isHeadlessModeEnabled(paths))
            assertEquals(listOf(true), changedValues)
            assertTrue(switchLatch.await(3, java.util.concurrent.TimeUnit.SECONDS))
        } finally {
            web.stop()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `web server start endpoint returns 409 on port conflict and updates port when newPort is supplied`() {
        val tempRoot = Files.createTempDirectory("mineserve-port-conflict-web-test").toFile()
        val paths = DesktopDataPaths(tempRoot)
        val userRepo = UserRepository(paths.rootDir)
        userRepo.ensureDefaultOwner("admin", "secret123")
        val serverRepo = DesktopServerRepository(paths)
        val javaMgr = PortableJavaManager(paths)
        val softwareMgr = DesktopServerSoftwareManager(serverRepo, javaMgr)
        val procMgr = DesktopProcessManager(serverRepo, javaMgr)
        val cloudMgr = DesktopCloudManager(paths)
        val netMgr = DesktopNetworkManager(paths, cloudManager = cloudMgr)

        val web = DesktopWebServer(
            bindHost = "127.0.0.1",
            port = 0,
            paths = paths,
            serverRepository = serverRepo,
            processManager = procMgr,
            softwareManager = softwareMgr,
            javaManager = javaMgr,
            networkManager = netMgr,
            cloudManager = cloudMgr,
            userRepository = userRepo
        )

        val nonEphemeralBusySocket = (26000..31999).firstNotNullOfOrNull { candidate ->
            try {
                java.net.ServerSocket(candidate)
            } catch (_: java.io.IOException) {
                // Port already in use on host; continue scanning for a free test port.
                null
            }
        } ?: java.net.ServerSocket(0)
        nonEphemeralBusySocket.use { busySocket ->
            val occupiedPort = busySocket.localPort
            val srv = serverRepo.createServer("PortTest", ServerType.PAPER, "1.21.4", occupiedPort, 2048, "MOTD")
            try {
                assertTrue(web.start())
                val baseUrl = "http://127.0.0.1:${web.actualPort}"

                val loginConn = (URL("$baseUrl/api/login").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                    outputStream.write("""{"username":"admin","password":"secret123"}""".toByteArray())
                }
                assertEquals(200, loginConn.responseCode)
                val token = JSONObject(loginConn.inputStream.bufferedReader().readText()).getString("token")

                val conflictConn = (URL("$baseUrl/api/servers/${srv.id}/start").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Content-Type", "application/json")
                    outputStream.write("{}".toByteArray())
                }
                assertEquals(409, conflictConn.responseCode)
                val conflictJson = JSONObject(conflictConn.errorStream.bufferedReader().readText())
                assertTrue(conflictJson.getBoolean("portConflict"))
                assertEquals(occupiedPort, conflictJson.getInt("port"))
                val suggestedPort = conflictJson.getInt("suggestedPort")
                assertTrue(suggestedPort in 1..65535 && suggestedPort != occupiedPort)

                val changeConn = (URL("$baseUrl/api/servers/${srv.id}/start").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Content-Type", "application/json")
                    outputStream.write("""{"newPort":$suggestedPort}""".toByteArray())
                }
                assertEquals(200, changeConn.responseCode)
                val changeJson = JSONObject(changeConn.inputStream.bufferedReader().readText())
                assertTrue(changeJson.getBoolean("success"))
                assertEquals(suggestedPort, changeJson.getInt("port"))
                assertEquals(suggestedPort, serverRepo.getServer(srv.id)!!.port)
                assertEquals(suggestedPort, serverRepo.loadServerProperties(srv.id).serverPort)
            } finally {
                procMgr.stopAllServersBlocking()
                web.stop()
                tempRoot.deleteRecursively()
            }
        }
    }

    @Test
    fun `web server plugin upload returns 409 on loader mismatch and allows override with force=true`() {
        val tempRoot = Files.createTempDirectory("mineserve-plugin-validate-web-test").toFile()
        val paths = DesktopDataPaths(tempRoot)
        val userRepo = UserRepository(paths.rootDir)
        userRepo.ensureDefaultOwner("admin", "secret123")
        val serverRepo = DesktopServerRepository(paths)
        val javaMgr = PortableJavaManager(paths)
        val softwareMgr = DesktopServerSoftwareManager(serverRepo, javaMgr)
        val procMgr = DesktopProcessManager(serverRepo, javaMgr)
        val cloudMgr = DesktopCloudManager(paths)
        val netMgr = DesktopNetworkManager(paths, cloudManager = cloudMgr)

        val web = DesktopWebServer(
            bindHost = "127.0.0.1",
            port = 0,
            paths = paths,
            serverRepository = serverRepo,
            processManager = procMgr,
            softwareManager = softwareMgr,
            javaManager = javaMgr,
            networkManager = netMgr,
            cloudManager = cloudMgr,
            userRepository = userRepo
        )

        val paperSrv = serverRepo.createServer("PaperTest", ServerType.PAPER, "1.21.4", 25565, 2048, "MOTD")
        val fabricJarBytes = java.io.ByteArrayOutputStream().also { baos ->
            java.util.zip.ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(java.util.zip.ZipEntry("fabric.mod.json"))
                zos.write("""{"schemaVersion":1,"id":"wrong_loader"}""".toByteArray())
                zos.closeEntry()
            }
        }.toByteArray()

        try {
            assertTrue(web.start())
            val baseUrl = "http://127.0.0.1:${web.actualPort}"

            val loginConn = (URL("$baseUrl/api/login").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.write("""{"username":"admin","password":"secret123"}""".toByteArray())
            }
            assertEquals(200, loginConn.responseCode)
            val token = JSONObject(loginConn.inputStream.bufferedReader().readText()).getString("token")

            val mismatchConn = (URL("$baseUrl/api/servers/${paperSrv.id}/plugins/upload?name=fabric-mod.jar").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/octet-stream")
                outputStream.write(fabricJarBytes)
            }
            assertEquals(409, mismatchConn.responseCode)
            val mismatchJson = JSONObject(mismatchConn.errorStream.bufferedReader().readText())
            assertTrue(mismatchJson.getBoolean("validationWarning"))
            assertTrue(mismatchJson.getBoolean("hasBlockingError"))
            assertTrue(mismatchJson.getBoolean("allowOverride"))

            val forceConn = (URL("$baseUrl/api/servers/${paperSrv.id}/plugins/upload?name=fabric-mod.jar&force=true").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("Content-Type", "application/octet-stream")
                outputStream.write(fabricJarBytes)
            }
            assertEquals(200, forceConn.responseCode)
            assertTrue(File(serverRepo.getServerDirectory(paperSrv.id), "plugins/fabric-mod.jar").isFile)
        } finally {
            web.stop()
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `console sanitization drops JLine prompts and Java command disables JLine`() {
        assertEquals(null, DesktopProcessManager.sanitizeConsoleOutputLine("> "))
        assertEquals(null, DesktopProcessManager.sanitizeConsoleOutputLine(">"))
        assertEquals(null, DesktopProcessManager.sanitizeConsoleOutputLine("\u001B[K"))
        assertEquals(null, DesktopProcessManager.sanitizeConsoleOutputLine("\u001B[2K\u001B[?2004l"))
        assertEquals(null, DesktopProcessManager.sanitizeConsoleOutputLine("\u001B[0m> "))

        val colored = "\u001B[32m[09:39:33 INFO]: Done!\u001B[0m"
        assertEquals(colored, DesktopProcessManager.sanitizeConsoleOutputLine(colored))
        assertEquals("", DesktopProcessManager.sanitizeConsoleOutputLine(""))

        val tempRoot = Files.createTempDirectory("mineserve-jline-cmd-test").toFile()
        try {
            val paths = DesktopDataPaths(tempRoot)
            val repo = DesktopServerRepository(paths)
            val javaMgr = PortableJavaManager(paths)
            val procMgr = DesktopProcessManager(repo, javaMgr)
            val paperSrv = repo.createServer("PaperCmdTest", ServerType.PAPER, "1.21.4", 25565, 2048, "MOTD")
            val serverDir = repo.getServerDirectory(paperSrv.id)
            val cmd = procMgr.buildJavaCommand(File("/usr/bin/java"), paperSrv, serverDir)

            assertTrue(cmd.contains("-Dfile.encoding=UTF-8"))
            assertTrue(cmd.contains("-Dterminal.jline=false"))
            assertTrue(cmd.contains("-Dterminal.ansi=true"))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `player avatar URL helpers encode identifiers and provide fallback`() {
        assertEquals(
            "https://minotar.net/helm/Notch/100.png",
            com.devwithzachary.mineserve.model.getPlayerAvatarUrl("Notch")
        )
        assertEquals(
            "https://mc-heads.net/avatar/Notch/64",
            com.devwithzachary.mineserve.model.getPlayerAvatarFallbackUrl("Notch")
        )
        assertEquals(
            "https://minotar.net/helm/Player%20One/100.png",
            com.devwithzachary.mineserve.model.getPlayerAvatarUrl("Player One")
        )
        assertEquals("", com.devwithzachary.mineserve.model.getPlayerAvatarUrl("   ", null))
        assertEquals("", com.devwithzachary.mineserve.model.getPlayerAvatarFallbackUrl("   ", ""))
    }

    @Test
    fun `desktop file picker prefers kdialog on KDE and builds valid open and save commands`() {
        assertEquals(
            listOf(
                com.devwithzachary.mineserve.desktop.ui.tabs.LinuxNativePickerKind.KDIALOG,
                com.devwithzachary.mineserve.desktop.ui.tabs.LinuxNativePickerKind.ZENITY
            ),
            com.devwithzachary.mineserve.desktop.ui.tabs.preferredLinuxPickers("KDE")
        )
        assertEquals(
            listOf(
                com.devwithzachary.mineserve.desktop.ui.tabs.LinuxNativePickerKind.ZENITY,
                com.devwithzachary.mineserve.desktop.ui.tabs.LinuxNativePickerKind.KDIALOG
            ),
            com.devwithzachary.mineserve.desktop.ui.tabs.preferredLinuxPickers("GNOME")
        )

        val kdOpen = com.devwithzachary.mineserve.desktop.ui.tabs.buildKdialogCommand(
            executable = "/usr/bin/kdialog",
            title = "Select Plugins .jar",
            isSave = false,
            startDir = "/home/test",
            defaultFileName = "",
            extensions = listOf("jar", ".zip")
        )
        assertEquals(
            listOf("/usr/bin/kdialog", "--title", "Select Plugins .jar", "--getopenfilename", "/home/test", "*.jar *.zip"),
            kdOpen
        )

        val kdSave = com.devwithzachary.mineserve.desktop.ui.tabs.buildKdialogCommand(
            executable = "/usr/bin/kdialog",
            title = "Export Backup .zip",
            isSave = true,
            startDir = "/home/test",
            defaultFileName = "backup.zip",
            extensions = listOf(".zip")
        )
        assertEquals(
            listOf("/usr/bin/kdialog", "--title", "Export Backup .zip", "--getsavefilename", "/home/test/backup.zip", "*.zip"),
            kdSave
        )

        val zenSave = com.devwithzachary.mineserve.desktop.ui.tabs.buildZenityCommand(
            executable = "/usr/bin/zenity",
            title = "Export Backup .zip",
            isSave = true,
            startDir = "/home/test",
            defaultFileName = "backup.zip",
            extensions = listOf(".zip")
        )
        assertTrue(zenSave.contains("--save"))
        assertTrue(zenSave.contains("--filename=/home/test/backup.zip"))
        assertTrue(zenSave.contains("--file-filter=Supported files | *.zip"))
    }

    @Test
    fun `cloud manager increments statusVersion when account state changes`() {
        val tempRoot = Files.createTempDirectory("mineserve-cloud-obs-test").toFile()
        try {
            val paths = DesktopDataPaths(tempRoot)
            val cloud = DesktopCloudManager(paths)
            val before = cloud.statusVersion.value
            cloud.signOut()
            assertTrue(cloud.statusVersion.value > before)
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `bore connection error formatter produces clear user messages`() {
        val dns = DesktopNetworkManager.formatBoreConnectionError(
            "bore.pub",
            7835,
            java.net.UnknownHostException("bore.pub")
        )
        assertTrue(dns.contains("Could not resolve bore.pub"))

        val timeout = DesktopNetworkManager.formatBoreConnectionError(
            "bore.pub",
            7835,
            java.net.SocketTimeoutException("connect timed out")
        )
        assertTrue(timeout.contains("Timed out connecting to bore.pub:7835"))

        val refused = DesktopNetworkManager.formatBoreConnectionError(
            "127.0.0.1",
            7835,
            java.net.ConnectException("Connection refused")
        )
        assertTrue(refused.contains("Connection refused by 127.0.0.1:7835"))
    }

    @Test
    fun `cloud manager parses and exposes claimed subdomain details`() {
        val tempRoot = Files.createTempDirectory("mineserve-cloud-subs-test").toFile()
        try {
            val profileJson = org.json.JSONObject()
                .put("email", "host@mineserve.app")
                .put("tier", "PRO")
                .put("activeSubdomains", org.json.JSONArray().put("Alpha").put("beta-smp"))
                .put(
                    "activeSubdomainDetails",
                    org.json.JSONArray().put(
                        org.json.JSONObject()
                            .put("subdomain", "alpha")
                            .put("region", "eu-west")
                            .put("domain", "playms.uk")
                    )
                )

            val parsed = DesktopCloudManager.parseClaimedSubdomains(profileJson)
            assertEquals(2, parsed.size)
            assertEquals("alpha", parsed[0].subdomain)
            assertEquals("eu-west", parsed[0].region)
            assertEquals("playms.uk", parsed[0].domain)
            assertEquals("alpha.playms.uk", parsed[0].hostname)
            assertEquals("beta-smp", parsed[1].subdomain)
            assertEquals("play.mineserve.app", parsed[1].domain)

            File(tempRoot, "cloud_account.json").writeText(
                org.json.JSONObject()
                    .put("token", "test-jwt")
                    .put("profile", profileJson)
                    .toString()
            )
            val cloud = DesktopCloudManager(DesktopDataPaths(tempRoot))
            assertEquals(2, cloud.getClaimedSubdomains().size)
            val statusDetails = cloud.toStatusJson().getJSONArray("subdomainDetails")
            assertEquals(2, statusDetails.length())
            assertEquals("alpha.playms.uk", statusDetails.getJSONObject(0).getString("hostname"))
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
