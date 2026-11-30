package com.devwithzachary.mineserve.util

import com.devwithzachary.mineserve.model.ServerType
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchiveImportersTest {

    private fun createZip(dest: File, entries: Map<String, String>) {
        ZipOutputStream(FileOutputStream(dest)).use { zos ->
            for ((path, content) in entries) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
    }

    @Test
    fun `WorldArchiveImporter unwraps nested world folder, replaces stale files, and extracts sibling nether`() {
        val tempRoot = Files.createTempDirectory("mineserve-world-import-test").toFile()
        try {
            val serverDir = File(tempRoot, "server").apply { mkdirs() }
            val oldWorldDir = File(serverDir, "world").apply { mkdirs() }
            File(oldWorldDir, "old_marker.txt").writeText("stale")

            val zipFile = File(tempRoot, "ponyville.zip")
            createZip(
                zipFile,
                mapOf(
                    "__MACOSX/._ponyville" to "junk",
                    "Ponyville/level.dat" to "level-bytes",
                    "Ponyville/region/r.0.0.mca" to "region-bytes",
                    "Ponyville_nether/DIM-1/region/r.0.0.mca" to "nether-bytes"
                )
            )

            val res = WorldArchiveImporter.importWorldFromZip(
                serverDir = serverDir,
                zipFile = zipFile,
                levelName = "world",
                isBedrockServer = false
            )
            assertTrue(res.isSuccess)
            assertFalse(File(serverDir, "world/old_marker.txt").exists())
            assertEquals("level-bytes", File(serverDir, "world/level.dat").readText())
            assertEquals("region-bytes", File(serverDir, "world/region/r.0.0.mca").readText())
            assertEquals("nether-bytes", File(serverDir, "world_nether/DIM-1/region/r.0.0.mca").readText())
            assertFalse(File(serverDir, "world/Ponyville").exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `WorldArchiveImporter rejects resource pack and enforces edition checks`() {
        val tempRoot = Files.createTempDirectory("mineserve-world-validate-test").toFile()
        try {
            val serverDir = File(tempRoot, "server").apply { mkdirs() }

            val resourcePackZip = File(tempRoot, "love_tolerance.zip")
            createZip(
                resourcePackZip,
                mapOf(
                    "pack.mcmeta" to """{"pack":{"pack_format":34}}""",
                    "assets/minecraft/textures/block/stone.png" to "png"
                )
            )
            val packRes = WorldArchiveImporter.importWorldFromZip(serverDir, resourcePackZip)
            assertTrue(packRes.isFailure)
            assertTrue(packRes.exceptionOrNull()?.message?.contains("Resource Pack", ignoreCase = true) == true)

            val bedrockZip = File(tempRoot, "bedrock_world.mcworld")
            createZip(
                bedrockZip,
                mapOf(
                    "level.dat" to "bds-dat",
                    "db/CURRENT" to "MANIFEST-000001"
                )
            )
            val javaImport = WorldArchiveImporter.importWorldFromZip(serverDir, bedrockZip, isBedrockServer = false)
            assertTrue(javaImport.isFailure)
            assertTrue(javaImport.exceptionOrNull()?.message?.contains("Bedrock", ignoreCase = true) == true)

            val bdsImport = WorldArchiveImporter.importWorldFromZip(serverDir, bedrockZip, isBedrockServer = true)
            assertTrue(bdsImport.isSuccess)
            assertEquals("MANIFEST-000001", File(serverDir, "worlds/world/db/CURRENT").readText())
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `ServerArchiveImporter unwraps wrapper folder even with placeholder files and detects loader`() {
        val tempRoot = Files.createTempDirectory("mineserve-server-import-test").toFile()
        try {
            val serverDir = File(tempRoot, "srv1").apply { mkdirs() }
            File(serverDir, "eula.txt").writeText("eula=false\n")
            File(serverDir, "server.properties").writeText("motd=Default\n")
            File(serverDir, "server_config.json").writeText("{}")

            val serverZip = File(tempRoot, "pony-fabric-server.zip")
            createZip(
                serverZip,
                mapOf(
                    "MyPonyServer/fabric-server-launch.jar" to "jar",
                    "MyPonyServer/mods/unicopia.jar" to "mod",
                    "MyPonyServer/server.properties" to "motd=PonySMP\n"
                )
            )

            val res = ServerArchiveImporter.importServerZip(
                zipFile = serverZip,
                targetServerDir = serverDir,
                requestedType = ServerType.PAPER,
                bedrockBinaryName = "bedrock_server.exe"
            )
            assertTrue(res.isSuccess)
            val info = res.getOrThrow()
            assertEquals("fabric-server-launch.jar", info.jarFileName)
            assertEquals(ServerType.FABRIC, info.detectedType)
            assertTrue(File(serverDir, "fabric-server-launch.jar").isFile)
            assertTrue(File(serverDir, "mods/unicopia.jar").isFile)
            assertTrue(File(serverDir, "server.properties").readText().contains("PonySMP"))
            assertTrue(File(serverDir, "eula.txt").readText().contains("eula=true"))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun `ServerArchiveImporter rejects world-only or resource-pack zips and detects NeoForge args`() {
        val tempRoot = Files.createTempDirectory("mineserve-server-validate-test").toFile()
        try {
            val serverDir = File(tempRoot, "srv2").apply { mkdirs() }

            val worldOnlyZip = File(tempRoot, "world_only.zip")
            createZip(
                worldOnlyZip,
                mapOf(
                    "MyMap/level.dat" to "dat",
                    "MyMap/region/r.0.0.mca" to "mca"
                )
            )
            val worldRes = ServerArchiveImporter.importServerZip(worldOnlyZip, serverDir, ServerType.PAPER, "bedrock_server.exe")
            assertTrue(worldRes.isFailure)
            assertTrue(worldRes.exceptionOrNull()?.message?.contains("Import World", ignoreCase = true) == true)

            val packZip = File(tempRoot, "pack_only.zip")
            createZip(packZip, mapOf("pack.mcmeta" to "{}"))
            val packRes = ServerArchiveImporter.importServerZip(packZip, serverDir, ServerType.PAPER, "bedrock_server.exe")
            assertTrue(packRes.isFailure)
            assertTrue(packRes.exceptionOrNull()?.message?.contains("Resource Pack", ignoreCase = true) == true)

            val neoZip = File(tempRoot, "neoforge_pack.zip")
            createZip(
                neoZip,
                mapOf(
                    "NeoPack/libraries/net/neoforged/neoforge/21.1.0/win_args.txt" to "-Dforge=true",
                    "NeoPack/mods/example.jar" to "mod"
                )
            )
            val neoRes = ServerArchiveImporter.importServerZip(neoZip, serverDir, ServerType.FORGE, "bedrock_server.exe")
            assertTrue(neoRes.isSuccess)
            assertEquals(ServerType.NEOFORGE, neoRes.getOrThrow().detectedType)
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
