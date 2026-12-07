package com.devwithzachary.mineserve.desktop

import com.devwithzachary.mineserve.auth.UserRepository
import com.devwithzachary.mineserve.auth.UserRole
import com.devwithzachary.mineserve.model.ServerType
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopWebServerIntegrationTest {

    private data class HttpResponse(val code: Int, val body: String, val bytes: ByteArray)

    private fun request(
        baseUrl: String,
        method: String,
        path: String,
        token: String? = null,
        jsonBody: String? = null
    ): HttpResponse {
        val conn = (URL("$baseUrl$path").openConnection() as HttpURLConnection).apply {
            requestMethod = method
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
            if (jsonBody != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                outputStream.write(jsonBody.toByteArray(Charsets.UTF_8))
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..399) conn.inputStream else (conn.errorStream ?: conn.inputStream)
        val bytes = stream?.readBytes() ?: ByteArray(0)
        return HttpResponse(code, bytes.toString(Charsets.UTF_8), bytes)
    }

    private fun login(baseUrl: String, username: String, password: String): String {
        val res = request(baseUrl, "POST", "/api/login", jsonBody = """{"username":"$username","password":"$password"}""")
        assertEquals("Login failed for $username: ${res.body}", 200, res.code)
        return JSONObject(res.body).getString("token")
    }

    @Test
    fun `end-to-end webadmin routes, rbac, files, players, backups, share, crash, macros, and updates`() {
        val tempRoot = Files.createTempDirectory("mineserve_web_e2e_").toFile()
        val paths = DesktopDataPaths(tempRoot)
        val userRepo = UserRepository(paths.rootDir)
        userRepo.ensureDefaultOwner("admin", "OwnerPass123!")
        assertTrue(userRepo.createUser("operator", "OpPass123!", UserRole.MODERATOR).isSuccess)
        assertTrue(userRepo.createUser("viewer", "ViewPass123!", UserRole.VIEWER).isSuccess)

        val serverRepo = DesktopServerRepository(paths)
        val server = serverRepo.createServer(
            name = "Integration SMP",
            type = ServerType.PAPER,
            version = "1.21.4",
            port = 25575,
            ramMb = 2048,
            motd = "Integration Test"
        )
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

        try {
            assertTrue(web.start())
            val baseUrl = "http://127.0.0.1:${web.actualPort}"

            val ownerToken = login(baseUrl, "admin", "OwnerPass123!")
            val opToken = login(baseUrl, "operator", "OpPass123!")
            val viewerToken = login(baseUrl, "viewer", "ViewPass123!")

            // 1. RBAC Matrix
            assertEquals(401, request(baseUrl, "GET", "/api/servers").code)
            assertEquals(200, request(baseUrl, "GET", "/api/servers", viewerToken).code)
            assertEquals(200, request(baseUrl, "GET", "/api/servers/${server.id}/players", viewerToken).code)
            assertEquals(200, request(baseUrl, "GET", "/api/servers/${server.id}/share", viewerToken).code)
            assertEquals(200, request(baseUrl, "GET", "/api/servers/${server.id}/crash", viewerToken).code)
            assertEquals(200, request(baseUrl, "GET", "/api/macros", viewerToken).code)
            assertEquals(200, request(baseUrl, "GET", "/api/updates/prefs", viewerToken).code)

            assertEquals(403, request(baseUrl, "POST", "/api/servers/${server.id}/console/clear", viewerToken).code)
            assertEquals(403, request(baseUrl, "POST", "/api/servers/${server.id}/players/ops", viewerToken, """{"name":"Steve"}""").code)
            assertEquals(403, request(baseUrl, "POST", "/api/servers/${server.id}/files/create", viewerToken, """{"path":"","name":"x.txt"}""").code)
            assertEquals(403, request(baseUrl, "POST", "/api/macros", viewerToken, """{"macros":[]}""").code)
            assertEquals(403, request(baseUrl, "POST", "/api/updates/prefs", viewerToken, """{"autoCheckEnabled":true}""").code)

            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/console/clear", opToken).code)
            assertEquals(403, request(baseUrl, "POST", "/api/servers/${server.id}/files/create", opToken, """{"path":"","name":"x.txt"}""").code)
            assertEquals(403, request(baseUrl, "POST", "/api/updates/prefs", opToken, """{"autoCheckEnabled":true}""").code)

            // 2. Console Read & Clear
            procMgr.appendSystemMessage(server.id, "[Server] Hello integration")
            val conBefore = JSONObject(request(baseUrl, "GET", "/api/servers/${server.id}/console", ownerToken).body)
            assertEquals(1, conBefore.getJSONArray("lines").length())
            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/console/clear", ownerToken).code)
            val conAfter = JSONObject(request(baseUrl, "GET", "/api/servers/${server.id}/console", ownerToken).body)
            assertEquals(0, conAfter.getJSONArray("lines").length())

            // 3. Offline Player Lists & Action Validation
            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/players/whitelist", opToken, """{"action":"add","name":"Alex"}""").code)
            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/players/ops", ownerToken, """{"action":"add","name":"Alex","level":4}""").code)
            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/players/ban", ownerToken, """{"action":"add","name":"Griefer","reason":"Test"}""").code)
            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/players/ban-ip", ownerToken, """{"action":"add","ip":"10.0.0.99","reason":"Test"}""").code)

            val playersJson = JSONObject(request(baseUrl, "GET", "/api/servers/${server.id}/players", viewerToken).body)
            assertEquals(1, playersJson.getJSONArray("whitelist").length())
            assertEquals(1, playersJson.getJSONArray("ops").length())
            assertEquals(1, playersJson.getJSONArray("bannedPlayers").length())
            assertEquals(1, playersJson.getJSONArray("bannedIps").length())

            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/players/ban-ip", ownerToken, """{"action":"remove","ip":"10.0.0.99"}""").code)
            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/players/ban", ownerToken, """{"action":"remove","name":"Griefer"}""").code)
            assertEquals(400, request(baseUrl, "POST", "/api/servers/${server.id}/players/gamemode", ownerToken, """{"name":"Alex","mode":"creative"}""").code)

            // 4. File Manager Lifecycle & Path Traversal Security
            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/files/mkdir", ownerToken, """{"path":"","name":"configs"}""").code)
            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/files/create", ownerToken, """{"path":"configs","name":"config.yml","content":"port: 25575\n"}""").code)
            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/files/write", ownerToken, """{"path":"configs/config.yml","content":"port: 25580\n"}""").code)

            val readFile = JSONObject(request(baseUrl, "GET", "/api/servers/${server.id}/files/read?path=configs/config.yml", ownerToken).body)
            assertEquals("port: 25580\n", readFile.getString("content"))

            val dupRes = request(baseUrl, "POST", "/api/servers/${server.id}/files/duplicate", ownerToken, """{"path":"configs/config.yml"}""")
            assertEquals(200, dupRes.code)
            assertEquals("config_copy.yml", JSONObject(dupRes.body).getString("fileName"))

            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/files/rename", ownerToken, """{"path":"configs/config_copy.yml","newName":"config_bak.yml"}""").code)
            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/files/delete", ownerToken, """{"path":"configs/config_bak.yml"}""").code)
            assertEquals(400, request(baseUrl, "POST", "/api/servers/${server.id}/files/write", ownerToken, """{"path":"../escape.txt","content":"bad"}""").code)

            // 5. Backups Lifecycle
            val createBackup = request(baseUrl, "POST", "/api/servers/${server.id}/backups/create", ownerToken, """{"isWorldOnly":true}""")
            assertEquals(200, createBackup.code)
            val backupsList = JSONObject(request(baseUrl, "GET", "/api/servers/${server.id}/backups", ownerToken).body).getJSONArray("backups")
            assertEquals(1, backupsList.length())
            val backupName = backupsList.getJSONObject(0).getString("fileName")
            val dlBackup = request(baseUrl, "GET", "/api/servers/${server.id}/backups/download?file=$backupName", ownerToken)
            assertEquals(200, dlBackup.code)
            assertTrue(dlBackup.bytes.size >= 2 && dlBackup.bytes[0] == 'P'.code.toByte() && dlBackup.bytes[1] == 'K'.code.toByte())
            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/backups/delete", ownerToken, """{"fileName":"$backupName"}""").code)

            // 6. Share Endpoint
            val shareJson = JSONObject(request(baseUrl, "GET", "/api/servers/${server.id}/share", viewerToken).body)
            assertEquals("Integration SMP", shareJson.getString("serverName"))
            assertFalse(shareJson.getBoolean("supportsBedrock"))
            val lan = shareJson.getJSONObject("lan")
            assertTrue(lan.getBoolean("available"))
            assertFalse(lan.getBoolean("bedrockAvailable"))
            assertEquals("", lan.getString("bedrockLink"))
            assertEquals("", lan.getString("qrSvg"))

            val crossPlay = serverRepo.createServer("CrossPlay SMP", ServerType.BEDROCK_GEYSER, "1.21.4", 25566, 2048, "MOTD")
            val crossShareJson = JSONObject(request(baseUrl, "GET", "/api/servers/${crossPlay.id}/share", viewerToken).body)
            assertTrue(crossShareJson.getBoolean("supportsBedrock"))
            val crossLan = crossShareJson.getJSONObject("lan")
            assertTrue(crossLan.getBoolean("bedrockAvailable"))
            assertTrue(crossLan.getString("bedrockLink").startsWith("minecraft://?addExternalServer=CrossPlay%20SMP|"))
            assertTrue(crossLan.getString("qrSvg").startsWith("<svg "))
            assertTrue(crossLan.getString("qrSvg").contains("fill=\"currentColor\""))

            // 7. Crash Analyzer & 1-Click Fix
            val serverDir = serverRepo.getServerDirectory(server.id)
            File(serverDir, "logs").apply { mkdirs() }.let { logs ->
                File(logs, "latest.log").writeText("[12:00:00 ERROR]: You need to agree to the EULA in order to run the server.")
            }
            val crashJson = JSONObject(request(baseUrl, "GET", "/api/servers/${server.id}/crash", viewerToken).body)
            assertTrue(crashJson.getBoolean("hasCrash"))
            assertEquals("EULA_NOT_ACCEPTED", crashJson.getJSONObject("report").getString("issueType"))
            assertEquals(200, request(baseUrl, "POST", "/api/servers/${server.id}/crash/fix", ownerToken, """{"actionType":"ACCEPT_EULA","payload":"eula.txt"}""").code)
            assertTrue(File(serverDir, "eula.txt").readText().contains("eula=true"))

            // 8. Live Map Render Guard
            assertEquals(400, request(baseUrl, "POST", "/api/servers/${server.id}/livemap/render", ownerToken, """{"action":"invalid"}""").code)
            assertEquals(400, request(baseUrl, "POST", "/api/servers/${server.id}/livemap/render", ownerToken, """{"action":"start","dimension":"OVERWORLD"}""").code)

            // 9. Console Macros CRUD & Reset
            val defaultMacros = JSONObject(request(baseUrl, "GET", "/api/macros", viewerToken).body).getJSONArray("macros")
            assertEquals(10, defaultMacros.length())
            val customPayload = JSONObject().put(
                "macros",
                JSONArray().put(JSONObject().put("id", "m1").put("label", "Ping").put("command", "/list").put("autoExecute", true))
            ).toString()
            val savedMacros = JSONObject(request(baseUrl, "POST", "/api/macros", opToken, customPayload).body).getJSONArray("macros")
            assertEquals(1, savedMacros.length())
            assertEquals("Ping", savedMacros.getJSONObject(0).getString("label"))
            val resetMacros = JSONObject(request(baseUrl, "POST", "/api/macros/reset", opToken).body).getJSONArray("macros")
            assertEquals(10, resetMacros.length())

            // 10. Update Preferences CRUD
            val initialPrefs = JSONObject(request(baseUrl, "GET", "/api/updates/prefs", viewerToken).body)
            assertFalse(initialPrefs.getBoolean("autoCheckEnabled"))
            val updatedPrefs = JSONObject(
                request(baseUrl, "POST", "/api/updates/prefs", ownerToken, """{"autoCheckEnabled":true,"ignoredVersion":"v9.9.9"}""").body
            )
            assertTrue(updatedPrefs.getBoolean("autoCheckEnabled"))
            assertEquals("v9.9.9", updatedPrefs.getString("ignoredVersion"))

            // 11. Static WebUI Assets
            listOf(
                "/",
                "/mineserve-m3-tokens.css",
                "/css/base.css",
                "/css/views.css",
                "/js/core.js",
                "/js/code-editor.js",
                "/js/files-backups.js",
                "/js/events-core.js",
                "/logo.png"
            ).forEach { assetPath ->
                assertEquals("Expected 200 for $assetPath", 200, request(baseUrl, "GET", assetPath).code)
            }
            assertEquals(404, request(baseUrl, "GET", "/../secret").code)
        } finally {
            web.stop()
            tempRoot.deleteRecursively()
        }
    }
}
