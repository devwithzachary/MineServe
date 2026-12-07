package com.devwithzachary.mineserve

import com.devwithzachary.mineserve.api.GitHubRelease
import com.devwithzachary.mineserve.api.UpdateCheckResult
import com.devwithzachary.mineserve.model.ChangelogPlatform
import com.devwithzachary.mineserve.model.ConsoleMacro
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.net.http.WebAdminPayloadBuilders
import com.devwithzachary.mineserve.net.http.WebSharePublicInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebAdminPayloadBuildersTest {

    @Test
    fun `buildAboutJson strips external donation and release links on Play Store`() {
        val fossObj = Json.parseToJsonElement(
            WebAdminPayloadBuilders.buildAboutJson(
                platform = ChangelogPlatform.ANDROID,
                versionName = "2.0.0",
                versionCode = 20,
                isPlayStore = false
            )
        ).jsonObject

        assertFalse(fossObj["isPlayStore"]!!.jsonPrimitive.boolean)
        assertTrue(fossObj["links"]!!.jsonObject.containsKey("patreon"))
        assertTrue(fossObj["links"]!!.jsonObject.containsKey("buyMeACoffee"))
        assertTrue(fossObj["links"]!!.jsonObject.containsKey("githubReleases"))
        assertTrue(fossObj["supporters"]!!.jsonArray.isNotEmpty())

        val playObj = Json.parseToJsonElement(
            WebAdminPayloadBuilders.buildAboutJson(
                platform = ChangelogPlatform.ANDROID,
                versionName = "2.0.0",
                versionCode = 20,
                isPlayStore = true
            )
        ).jsonObject

        assertTrue(playObj["isPlayStore"]!!.jsonPrimitive.boolean)
        assertFalse(playObj["links"]!!.jsonObject.containsKey("patreon"))
        assertFalse(playObj["links"]!!.jsonObject.containsKey("buyMeACoffee"))
        assertFalse(playObj["links"]!!.jsonObject.containsKey("githubReleases"))
        assertTrue(playObj["supporters"]!!.jsonArray.isEmpty())
    }

    @Test
    fun `buildWhatsNewJson serializes features and flags`() {
        val obj = Json.parseToJsonElement(
            WebAdminPayloadBuilders.buildWhatsNewJson(
                platform = ChangelogPlatform.LINUX,
                showOnUpdateEnabled = false,
                lastSeenVersion = "1.9",
                shouldAutoShow = true
            )
        ).jsonObject

        assertFalse(obj["showOnUpdateEnabled"]!!.jsonPrimitive.boolean)
        assertEquals("1.9", obj["lastSeenVersion"]!!.jsonPrimitive.content)
        assertTrue(obj["shouldAutoShow"]!!.jsonPrimitive.boolean)
        assertTrue(obj["features"]!!.jsonArray.isNotEmpty())
    }

    @Test
    fun `buildUpdateCheckJson handles all update states`() {
        val available = WebAdminPayloadBuilders.buildUpdateCheckJson(
            result = UpdateCheckResult.UpdateAvailable(
                GitHubRelease(
                    tagName = "v2.0.0",
                    name = "MineServe 2.0.0",
                    body = "Release notes",
                    htmlUrl = "https://github.com/devwithzachary/MineServe/releases/tag/v2.0.0",
                    publishedAt = "2026-12-06T00:00:00Z",
                    apkDownloadUrl = null
                )
            ),
            currentVersion = "1.9.1"
        )
        val availableObj = Json.parseToJsonElement(available).jsonObject
        assertEquals("UPDATE_AVAILABLE", availableObj["status"]!!.jsonPrimitive.content)
        assertEquals("v2.0.0", availableObj["latestTag"]!!.jsonPrimitive.content)

        val upToDateObj = Json.parseToJsonElement(
            WebAdminPayloadBuilders.buildUpdateCheckJson(
                result = UpdateCheckResult.UpToDate(currentVersion = "1.9.1", latestTag = "v1.9.1"),
                currentVersion = "1.9.1"
            )
        ).jsonObject
        assertEquals("UP_TO_DATE", upToDateObj["status"]!!.jsonPrimitive.content)

        val playObj = Json.parseToJsonElement(
            WebAdminPayloadBuilders.buildPlayStoreManagedUpdateJson("1.9.1")
        ).jsonObject
        assertEquals("MANAGED_BY_PLAY_STORE", playObj["status"]!!.jsonPrimitive.content)
    }

    @Test
    fun `parseConsoleMacrosJson and buildConsoleMacrosJson round trip cleanly`() {
        val raw = """
            {
              "macros": [
                {"id": "", "label": " Day ", "command": "/time set day", "autoExecute": true},
                {"id": "bad", "label": "   ", "command": "/say hi"},
                {"id": "custom1", "label": "Save", "command": "/save-all", "autoExecute": false}
              ]
            }
        """.trimIndent()

        val parsed = WebAdminPayloadBuilders.parseConsoleMacrosJson(raw)
        assertEquals(2, parsed.size)
        assertEquals("Day", parsed[0].label)
        assertTrue(parsed[0].id.length == 8)
        assertEquals("custom1", parsed[1].id)
        assertFalse(parsed[1].autoExecute)

        val serialized = WebAdminPayloadBuilders.buildConsoleMacrosJson(parsed)
        val reparsed = WebAdminPayloadBuilders.parseConsoleMacrosJson(serialized)
        assertEquals(parsed, reparsed)
        assertTrue(WebAdminPayloadBuilders.parseConsoleMacrosJson("not-json").isEmpty())
    }

    @Test
    fun `buildServerShareJson builds LAN and connected public payloads with QR SVG`() {
        val server = MinecraftServer(
            id = "srv-1",
            name = "Survival SMP",
            type = ServerType.PAPER,
            version = "1.21.4",
            port = 25565
        )
        val json = WebAdminPayloadBuilders.buildServerShareJson(
            server = server,
            localIp = "192.168.1.50",
            publicInfo = WebSharePublicInfo(
                available = true,
                status = "connected",
                method = "MineServe Cloud",
                host = "smp.play.mineserve.app",
                port = 25565,
                address = "smp.play.mineserve.app:25565",
                panelUrl = "https://smp.panel.mineserve.app"
            )
        )
        val obj = Json.parseToJsonElement(json).jsonObject
        assertEquals("Survival SMP", obj["serverName"]!!.jsonPrimitive.content)
        assertFalse(obj["supportsBedrock"]!!.jsonPrimitive.boolean)
        val lan = obj["lan"]!!.jsonObject
        assertTrue(lan["available"]!!.jsonPrimitive.boolean)
        assertEquals("192.168.1.50:25565", lan["address"]!!.jsonPrimitive.content)
        assertFalse(lan["bedrockAvailable"]!!.jsonPrimitive.boolean)
        assertEquals(0, lan["bedrockPort"]!!.jsonPrimitive.int)
        assertEquals("", lan["qrSvg"]!!.jsonPrimitive.content)
        assertFalse(lan["inviteText"]!!.jsonPrimitive.content.contains("Bedrock Address"))

        val pub = obj["public"]!!.jsonObject
        assertTrue(pub["available"]!!.jsonPrimitive.boolean)
        assertEquals("https://smp.panel.mineserve.app", pub["panelUrl"]!!.jsonPrimitive.content)
        assertEquals(25565, pub["port"]!!.jsonPrimitive.int)
        assertFalse(pub["bedrockAvailable"]!!.jsonPrimitive.boolean)
        assertEquals("", pub["qrSvg"]!!.jsonPrimitive.content)
    }
}
