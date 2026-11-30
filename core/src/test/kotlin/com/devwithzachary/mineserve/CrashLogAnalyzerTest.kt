package com.devwithzachary.mineserve

import com.devwithzachary.mineserve.engine.CrashLogAnalyzer
import com.devwithzachary.mineserve.model.CrashIssueType
import com.devwithzachary.mineserve.model.QuickFixType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class CrashLogAnalyzerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun blankOrHealthyLogsReturnNull() {
        assertNull(CrashLogAnalyzer.parseLogContent(""))
        assertNull(CrashLogAnalyzer.parseLogContent("[12:00:00 INFO]: Done (2.1s)! For help, type \"help\""))
    }

    @Test
    fun detectsUnsupportedJavaClassVersion() {
        val log65 = "java.lang.UnsupportedClassVersionError: net/minecraft/Main has been compiled by a more recent version of the Java Runtime (class file version 65.0), this version of the Java Runtime only recognizes class file versions up to 61.0"
        val report21 = CrashLogAnalyzer.parseLogContent(log65)
        assertNotNull(report21)
        assertEquals(CrashIssueType.INCOMPATIBLE_JAVA_VERSION, report21!!.issueType)
        assertEquals(QuickFixType.CHANGE_JAVA_VERSION, report21.suggestedFixes.first().actionType)
        assertEquals("21", report21.suggestedFixes.first().payload)

        val log69 = "java.lang.UnsupportedClassVersionError: net/minecraft/Main has been compiled by a more recent version of the Java Runtime (class file version 69.0), this version of the Java Runtime only recognizes class file versions up to 65.0"
        val report25 = CrashLogAnalyzer.parseLogContent(log69)
        assertEquals("25", report25!!.suggestedFixes.first().payload)
    }

    @Test
    fun detectsOutOfMemoryEulaAndPortBindErrors() {
        val oom = CrashLogAnalyzer.parseLogContent("java.lang.OutOfMemoryError: Java heap space")
        assertEquals(CrashIssueType.OUT_OF_MEMORY, oom!!.issueType)
        assertEquals(QuickFixType.INCREASE_RAM, oom.suggestedFixes.first().actionType)

        val eula = CrashLogAnalyzer.parseLogContent("You need to agree to the EULA in order to run the server.")
        assertEquals(CrashIssueType.EULA_NOT_ACCEPTED, eula!!.issueType)
        assertEquals(QuickFixType.ACCEPT_EULA, eula.suggestedFixes.first().actionType)

        val bind = CrashLogAnalyzer.parseLogContent("**** FAILED TO BIND TO PORT!\njava.net.BindException: Address already in use")
        assertEquals(CrashIssueType.PORT_ALREADY_IN_USE, bind!!.issueType)
        assertEquals(QuickFixType.CHANGE_PORT, bind.suggestedFixes.first().actionType)
    }

    @Test
    fun detectsModConflictChunkCorruptionAndConfigSyntax() {
        val modErr = CrashLogAnalyzer.parseLogContent("net.fabricmc.loader.impl.FormattedException: ModResolutionException")
        assertEquals(CrashIssueType.MOD_CONFLICT_OR_MISSING_DEP, modErr!!.issueType)
        assertEquals("mods", modErr.suggestedFixes.first().payload)

        val chunkErr = CrashLogAnalyzer.parseLogContent("ERROR: Corrupted region file r.0.0.mca")
        assertEquals(CrashIssueType.CORRUPTED_WORLD_CHUNK, chunkErr!!.issueType)

        val yamlErr = CrashLogAnalyzer.parseLogContent("org.yaml.snakeyaml.scanner.ScannerException: mapping values are not allowed here")
        assertEquals(CrashIssueType.SYNTAX_ERROR_CONFIG, yamlErr!!.issueType)
    }

    @Test
    fun analyzeServerPrefersCrashReportsOverLatestAndDebugLogs() {
        val serverDir = tempFolder.newFolder("srv")
        val logsDir = File(serverDir, "logs").apply { mkdirs() }
        val crashDir = File(serverDir, "crash-reports").apply { mkdirs() }

        File(logsDir, "debug.log").writeText("java.lang.OutOfMemoryError: Java heap space")
        val debugOnly = CrashLogAnalyzer.analyzeServer(serverDir)
        assertEquals(CrashIssueType.OUT_OF_MEMORY, debugOnly!!.issueType)
        assertEquals("logs/debug.log", debugOnly.sourceFile)

        File(logsDir, "latest.log").writeText("You need to agree to the EULA")
        val latest = CrashLogAnalyzer.analyzeServer(serverDir)
        assertEquals(CrashIssueType.EULA_NOT_ACCEPTED, latest!!.issueType)
        assertEquals("logs/latest.log", latest.sourceFile)

        File(crashDir, "crash-2026-11-30.txt").writeText("java.net.BindException: Address already in use")
        val crash = CrashLogAnalyzer.analyzeServer(serverDir)
        assertEquals(CrashIssueType.PORT_ALREADY_IN_USE, crash!!.issueType)
        assertEquals("crash-reports/crash-2026-11-30.txt", crash.sourceFile)
    }
}
