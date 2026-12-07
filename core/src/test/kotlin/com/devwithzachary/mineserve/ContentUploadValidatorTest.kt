package com.devwithzachary.mineserve

import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.net.http.WebAdminPayloadBuilders
import com.devwithzachary.mineserve.util.ContentUploadValidator
import com.devwithzachary.mineserve.util.DetectedContentKind
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentUploadValidatorTest {

    private fun buildZipFile(dir: File, name: String, entries: Map<String, String>): File {
        val out = File(dir, name)
        ZipOutputStream(FileOutputStream(out)).use { zos ->
            entries.forEach { (path, content) ->
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return out
    }

    @Test
    fun `detects loader mismatches, multi-loader jars, and client-only content`() {
        val tempDir = Files.createTempDirectory("content-validator-test").toFile()
        try {
            val fabricJar = buildZipFile(
                tempDir,
                "fabric-server-mod.jar",
                mapOf("fabric.mod.json" to """{"schemaVersion":1,"id":"my_mod","environment":"*"}""")
            )
            val fabricOnPaper = ContentUploadValidator.validatePluginOrModUpload(fabricJar, fabricJar.name, ServerType.PAPER)
            assertTrue(fabricOnPaper.hasBlockingError)
            assertTrue(fabricOnPaper.issues.any { it.code == "LOADER_MISMATCH" })

            val fabricOnFabric = ContentUploadValidator.validatePluginOrModUpload(fabricJar, fabricJar.name, ServerType.FABRIC)
            assertFalse(fabricOnFabric.hasIssues)

            val paperJar = buildZipFile(
                tempDir,
                "essentials.jar",
                mapOf("plugin.yml" to "name: Essentials\nmain: com.example.Main\napi-version: '1.21'\n")
            )
            val paperOnFabric = ContentUploadValidator.validatePluginOrModUpload(paperJar, paperJar.name, ServerType.FABRIC)
            assertTrue(paperOnFabric.hasBlockingError)
            assertTrue(paperOnFabric.issues.any { it.code == "LOADER_MISMATCH" })

            val forgeJar = buildZipFile(
                tempDir,
                "forge-mod.jar",
                mapOf("META-INF/mods.toml" to "modLoader=\"javafml\"\n[[dependencies.example]]\nmodId=\"forge\"\n")
            )
            val forgeOnNeo = ContentUploadValidator.validatePluginOrModUpload(forgeJar, forgeJar.name, ServerType.NEOFORGE)
            assertTrue(forgeOnNeo.hasBlockingError)
            assertTrue(forgeOnNeo.issues.any { it.code == "LOADER_MISMATCH" })

            val neoJar = buildZipFile(
                tempDir,
                "neoforge-mod.jar",
                mapOf("META-INF/neoforge.mods.toml" to "modLoader=\"javafml\"\n")
            )
            val neoOnNeo = ContentUploadValidator.validatePluginOrModUpload(neoJar, neoJar.name, ServerType.NEOFORGE)
            assertFalse(neoOnNeo.hasIssues)

            val universalJar = buildZipFile(
                tempDir,
                "luckperms-universal.jar",
                mapOf(
                    "plugin.yml" to "name: LuckPerms\nmain: me.lucko.LP\n",
                    "fabric.mod.json" to """{"schemaVersion":1,"id":"luckperms"}""",
                    "velocity-plugin.json" to """{"id":"luckperms"}"""
                )
            )
            assertFalse(ContentUploadValidator.validatePluginOrModUpload(universalJar, universalJar.name, ServerType.PAPER).hasIssues)
            assertFalse(ContentUploadValidator.validatePluginOrModUpload(universalJar, universalJar.name, ServerType.FABRIC).hasIssues)
            assertFalse(ContentUploadValidator.validatePluginOrModUpload(universalJar, universalJar.name, ServerType.VELOCITY).hasIssues)

            val clientEnvJar = buildZipFile(
                tempDir,
                "web_upload_123.bin",
                mapOf("fabric.mod.json" to """{"schemaVersion":1,"id":"sodium","environment":"client"}""")
            )
            val clientResult = ContentUploadValidator.validatePluginOrModUpload(clientEnvJar, "sodium-fabric-0.6.jar", ServerType.FABRIC)
            assertTrue(clientResult.hasWarning)
            assertFalse(clientResult.hasBlockingError)
            assertTrue(clientResult.issues.any { it.code == "CLIENT_ONLY_MOD" })

            val resourcePack = buildZipFile(
                tempDir,
                "fancy-textures.jar",
                mapOf(
                    "pack.mcmeta" to """{"pack":{"pack_format":34,"description":"RP"}}""",
                    "assets/minecraft/textures/block/stone.png" to "png"
                )
            )
            val rpResult = ContentUploadValidator.validatePluginOrModUpload(resourcePack, resourcePack.name, ServerType.PAPER)
            assertTrue(rpResult.hasBlockingError)
            assertEquals(listOf(DetectedContentKind.RESOURCE_OR_SHADER_PACK), rpResult.detectedKinds)

            val datapack = buildZipFile(
                tempDir,
                "terralith-dp.jar",
                mapOf(
                    "pack.mcmeta" to """{"pack":{"pack_format":48,"description":"DP"}}""",
                    "data/minecraft/tags/function/tick.json" to "{}"
                )
            )
            val dpResult = ContentUploadValidator.validatePluginOrModUpload(datapack, datapack.name, ServerType.PAPER)
            assertTrue(dpResult.hasWarning)
            assertTrue(dpResult.issues.any { it.code == "DATAPACK_WRONG_FOLDER" })

            val badZip = File(tempDir, "broken.jar").apply { writeText("not-a-zip") }
            val badResult = ContentUploadValidator.validatePluginOrModUpload(badZip, badZip.name, ServerType.PAPER)
            assertTrue(badResult.hasBlockingError)
            assertFalse(badResult.allowOverride)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `validates mrpack loader, client-only modpacks, and json payload`() {
        val tempDir = Files.createTempDirectory("mrpack-validator-test").toFile()
        try {
            val fabricPack = buildZipFile(
                tempDir,
                "fabulously-optimized.mrpack",
                mapOf(
                    "modrinth.index.json" to """
                        {
                          "name": "Fabulously Optimized",
                          "dependencies": { "minecraft": "1.21.4", "fabric-loader": "0.16.9" },
                          "files": [
                            { "path": "mods/sodium.jar", "env": { "client": "required", "server": "unsupported" }, "downloads": [] }
                          ]
                        }
                    """.trimIndent()
                )
            )
            val packOnForge = ContentUploadValidator.validateModpackUpload(fabricPack, fabricPack.name, ServerType.FORGE, "1.20.1")
            assertTrue(packOnForge.hasBlockingError)
            assertTrue(packOnForge.issues.any { it.code == "LOADER_MISMATCH" })
            assertTrue(packOnForge.issues.any { it.code == "CLIENT_ONLY_MODPACK" })
            assertTrue(packOnForge.issues.any { it.code == "VERSION_MISMATCH" })

            val json = Json.parseToJsonElement(WebAdminPayloadBuilders.buildContentValidationJson(packOnForge)).jsonObject
            assertTrue(json["validationWarning"]!!.jsonPrimitive.boolean)
            assertTrue(json["hasBlockingError"]!!.jsonPrimitive.boolean)
            assertTrue(json["issues"]!!.jsonArray.isNotEmpty())
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
