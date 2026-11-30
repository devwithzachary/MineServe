package com.devwithzachary.mineserve

import com.devwithzachary.mineserve.engine.ProxyConfigWriter
import com.devwithzachary.mineserve.engine.TaskScheduleEvaluator
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ProxyRoute
import com.devwithzachary.mineserve.model.ProxyServerConfig
import com.devwithzachary.mineserve.model.ScheduleFrequency
import com.devwithzachary.mineserve.model.ScheduledTask
import com.devwithzachary.mineserve.model.ScheduledTaskType
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.net.http.WebHttpUtils
import com.devwithzachary.mineserve.util.FileStorageUtils
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreUtilitiesTest {

    @Test
    fun proxyConfigWriterGeneratesVelocityFiles() {
        val tempDir = Files.createTempDirectory("proxy_writer_test").toFile()
        try {
            val lobby = MinecraftServer(id = "srv-1", name = "Lobby", type = ServerType.PAPER, version = "1.21.4", port = 25566)
            val proxy = MinecraftServer(
                id = "proxy-1",
                name = "Velocity",
                type = ServerType.VELOCITY,
                version = "3.4.0",
                port = 25565,
                proxyConfig = ProxyServerConfig(
                    routes = listOf(ProxyRoute(alias = "Lobby 1", targetServerId = "srv-1", port = 25566))
                )
            )

            val result = ProxyConfigWriter.generateProxyConfigs(proxy, proxy.proxyConfig, tempDir, listOf(lobby, proxy))
            assertTrue(File(tempDir, "velocity.toml").exists())
            assertTrue(File(tempDir, "forwarding.secret").exists())
            assertEquals("lobby-1", result.routes.first().alias)
            assertTrue(File(tempDir, "velocity.toml").readText().contains("lobby-1 = \"127.0.0.1:25566\""))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun taskScheduleEvaluatorHandlesIntervalAndCommands() {
        val now = 1_700_000_000_000L
        val task = ScheduledTask(
            id = "t1",
            serverId = "srv-1",
            name = "Backup",
            taskType = ScheduledTaskType.WORLD_BACKUP,
            frequency = ScheduleFrequency.INTERVAL,
            intervalMinutes = 15,
            lastRunTimestamp = now - 20 * 60_000L,
            nextRunTimestamp = now - 1000L
        )
        assertTrue(TaskScheduleEvaluator.isTaskDue(task, now))
        assertEquals(now + 15 * 60_000L, TaskScheduleEvaluator.calculateNextRun(task, now))
        assertEquals("say Restarting", TaskScheduleEvaluator.formatBroadcastCommand("Restarting"))
        assertEquals("say Restarting", TaskScheduleEvaluator.formatBroadcastCommand("/say Restarting"))
        assertEquals("save-all", TaskScheduleEvaluator.formatCustomCommand("/save-all"))
    }

    @Test
    fun fileStorageUtilsEnforcesSiblingSafeContainment() {
        val root = Files.createTempDirectory("path_safe_root").toFile()
        val sibling = File(root.parentFile, "${root.name}_sibling")
        try {
            assertTrue(FileStorageUtils.isValidServerId("server-1"))
            assertFalse(FileStorageUtils.isValidServerId("../etc"))
            assertTrue(FileStorageUtils.isPathInside(File(root, "plugins/test.jar"), root))
            assertFalse(FileStorageUtils.isPathInside(sibling, root))
            assertNotNull(FileStorageUtils.resolveSafeChild(root, "world.zip"))
            assertNull(FileStorageUtils.resolveSafeChild(root, "../secret.txt"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun webHttpUtilsResolvesModularStaticAssetsSafely() {
        assertEquals("index.html", WebHttpUtils.resolveStaticAssetName("/"))
        assertEquals("js/core.js", WebHttpUtils.resolveStaticAssetName("/js/core.js"))
        assertEquals("css/base.css", WebHttpUtils.resolveStaticAssetName("/css/base.css"))
        assertEquals("application/javascript; charset=utf-8", WebHttpUtils.contentTypeForAsset("js/core.js"))
        assertEquals("text/css; charset=utf-8", WebHttpUtils.contentTypeForAsset("css/base.css"))
        assertNull(WebHttpUtils.resolveStaticAssetName("/js/../secret.js"))
        assertNull(WebHttpUtils.resolveStaticAssetName("/css/Sub/bad.css"))
    }

    @Test
    fun webHttpUtilsLoadsCoreWebAdminAssets() {
        assertNotNull(WebHttpUtils.loadWebAdminAsset("index.html"))
        assertNotNull(WebHttpUtils.loadWebAdminAsset("mineserve-m3-tokens.css"))
        assertNotNull(WebHttpUtils.loadWebAdminAsset("css/base.css"))
        assertNotNull(WebHttpUtils.loadWebAdminAsset("js/core.js"))
        assertNull(WebHttpUtils.loadWebAdminAsset("does-not-exist.txt"))
    }

    @Test
    fun duplicateFileSafeCreatesNumberedCopiesInsideRootOnly() {
        val root = Files.createTempDirectory("mineserve_dup_test").toFile()
        val outside = Files.createTempFile("mineserve_outside", ".txt").toFile()
        try {
            val original = File(root, "config.yml").apply { writeText("port: 25565\n") }
            val copy1 = FileStorageUtils.duplicateFileSafe(root, original)
            val copy2 = FileStorageUtils.duplicateFileSafe(root, original)
            assertNotNull(copy1)
            assertNotNull(copy2)
            assertEquals("config_copy.yml", copy1!!.name)
            assertEquals("config_copy2.yml", copy2!!.name)
            assertEquals("port: 25565\n", copy1.readText())
            assertEquals("port: 25565\n", copy2.readText())

            val extensionless = File(root, "README").apply { writeText("hi") }
            val copyExtless = FileStorageUtils.duplicateFileSafe(root, extensionless)
            assertEquals("README_copy", copyExtless?.name)

            val folder = File(root, "plugins").apply { mkdirs() }
            assertNull(FileStorageUtils.duplicateFileSafe(root, folder))
            assertNull(FileStorageUtils.duplicateFileSafe(root, outside))
        } finally {
            outside.delete()
            root.deleteRecursively()
        }
    }
}
