package com.devwithzachary.mineserve.desktop

import com.devwithzachary.mineserve.auth.PanelUser
import com.devwithzachary.mineserve.auth.Permission
import com.devwithzachary.mineserve.auth.UserRepository
import com.devwithzachary.mineserve.engine.CrashLogAnalyzer
import com.devwithzachary.mineserve.engine.CronExpression
import com.devwithzachary.mineserve.model.DiscordWebhookConfig
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.QuickFixType
import com.devwithzachary.mineserve.model.ScheduleFrequency
import com.devwithzachary.mineserve.model.ScheduledTask
import com.devwithzachary.mineserve.model.ScheduledTaskType
import com.devwithzachary.mineserve.model.findNextAvailablePort
import com.devwithzachary.mineserve.util.FileStorageUtils
import java.io.File
import java.io.OutputStream
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject


internal class DesktopWebAutomationHandlers(
    private val paths: DesktopDataPaths,
    private val serverRepository: DesktopServerRepository,
    private val processManager: DesktopProcessManager,
    private val userRepository: UserRepository
) {

    fun handlePerformanceRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        currentUser: PanelUser,
        effectiveIp: String,
        requirePerm: (Permission) -> Boolean
    ) {
        if (sub == "aikar" && method == "POST") {
            if (!requirePerm(Permission.SERVER_SETTINGS_WRITE)) return
            val aikar = "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 -XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC -XX:+AlwaysPreTouch -XX:G1NewSizePercent=30 -XX:G1MaxNewSizePercent=40 -XX:G1HeapRegionSize=8M -XX:G1ReservePercent=20 -XX:G1HeapWastePercent=5 -XX:G1MixedGCCountTarget=4 -XX:InitiatingHeapOccupancyPercent=15 -XX:G1MixedGCLiveThresholdPercent=90 -XX:G1RSetUpdatingPauseTimePercent=5 -XX:SurvivorRatio=32 -XX:+PerfDisableSharedMem -XX:MaxTenuringThreshold=1"
            serverRepository.updateServer(server.copy(jvmArgs = aikar))
            userRepository.recordAudit(currentUser, "AIKAR_APPLY", server.name, "Applied Aikar's G1GC flags", effectiveIp)
            DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true))
        } else {
            val m = processManager.serverMetrics.value[server.id]
            val serverDir = serverRepository.getServerDirectory(server.id)
            val diskBytes = FileStorageUtils.calculateDirectorySize(serverDir)
            val freeBytes = paths.rootDir.usableSpace
            DesktopWebJsonUtils.sendJson(
                out, 200, "OK",
                JSONObject()
                    .put("status", processManager.getServerStatus(server.id).name)
                    .put("cpuPercentage", m?.cpuPercentage?.toDouble() ?: 0.0)
                    .put("ramUsedMb", m?.ramUsedMb ?: 0L)
                    .put("ramMaxMb", server.allocatedRamMb)
                    .put("allocatedRamMb", server.allocatedRamMb)
                    .put("tps", m?.tps ?: 20.0)
                    .put("mspt", m?.mspt ?: 0.0)
                    .put("uptimeSeconds", m?.uptimeSeconds ?: 0L)
                    .put("serverStorageBytes", diskBytes)
                    .put("freeDeviceStorageBytes", freeBytes)
                    .put("aikarApplied", server.jvmArgs.contains("G1NewSizePercent"))
            )
        }
    }


    fun handleAutomationRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        subAction: String? = null,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String
    ) {
        val cfg = server.automationConfig
        when {
            sub == null && method == "GET" -> {
                val arr = JSONArray()
                cfg.scheduledTasks.forEach { t ->
                    arr.put(
                        JSONObject()
                            .put("id", t.id)
                            .put("name", t.name)
                            .put("enabled", t.enabled)
                            .put("taskType", t.taskType.name)
                            .put("taskTypeDisplay", t.taskType.displayName)
                            .put("frequency", t.frequency.name)
                            .put("frequencyDescription", t.frequencyDescription)
                            .put("intervalMinutes", t.intervalMinutes)
                            .put("dailyHour", t.dailyHour)
                            .put("dailyMinute", t.dailyMinute)
                            .put("dayInterval", t.dayInterval)
                            .put("daysOfWeek", JSONArray(t.daysOfWeek))
                            .put("weekInterval", t.weekInterval)
                            .put("cronExpression", t.cronExpression)
                            .put("command", t.command)
                            .put("backupRetentionCount", t.backupRetentionCount)
                            .put("lastRunTimestamp", t.lastRunTimestamp)
                    )
                }
                DesktopWebJsonUtils.sendJson(
                    out, 200, "OK",
                    JSONObject()
                        .put("idleSleepEnabled", cfg.idleSleepEnabled)
                        .put("idleSleepTimeoutMinutes", cfg.idleSleepTimeoutMinutes)
                        .put("autoWakeOnPing", cfg.autoWakeOnPing)
                        .put("scheduledTasks", arr)
                )
            }
            sub == null && method == "POST" -> {
                val j = DesktopWebJsonUtils.parseJson(body)
                val updated = cfg.copy(
                    idleSleepEnabled = j.optBoolean("idleSleepEnabled", cfg.idleSleepEnabled),
                    idleSleepTimeoutMinutes = j.optInt("idleSleepTimeoutMinutes", cfg.idleSleepTimeoutMinutes).coerceIn(1, 240),
                    autoWakeOnPing = j.optBoolean("autoWakeOnPing", cfg.autoWakeOnPing)
                )
                serverRepository.updateServer(server.copy(automationConfig = updated))
                userRepository.recordAudit(currentUser, "AUTOMATION_SAVE", server.name, "Updated automation settings", effectiveIp)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true))
            }
            sub == "tasks" && method == "POST" -> {
                val j = DesktopWebJsonUtils.parseJson(body)
                val act = (subAction?.takeIf { it.isNotBlank() } ?: j.optString("action", "add")).lowercase()
                val tasks = cfg.scheduledTasks.toMutableList()
                when (act) {
                    "add" -> {
                        val tType = runCatching { ScheduledTaskType.valueOf(j.optString("taskType", "WORLD_BACKUP")) }.getOrDefault(ScheduledTaskType.WORLD_BACKUP)
                        val freq = runCatching { ScheduleFrequency.valueOf(j.optString("frequency", "INTERVAL")) }.getOrDefault(ScheduleFrequency.INTERVAL)
                        val cronExpr = j.optString("cronExpression", "").trim()
                        if (freq == ScheduleFrequency.CUSTOM_CRON && CronExpression.parse(cronExpr) == null) {
                            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Invalid cron expression (expected 5 fields)."))
                            return
                        }
                        val daysArr = j.optJSONArray("daysOfWeek")
                        val daysList = buildList {
                            if (daysArr != null) {
                                for (i in 0 until daysArr.length()) {
                                    val day = daysArr.optInt(i, -1)
                                    if (day in 1..7) add(day)
                                }
                            }
                        }.distinct()
                        tasks.add(
                            ScheduledTask(
                                id = UUID.randomUUID().toString().take(8),
                                serverId = server.id,
                                name = j.optString("name", tType.displayName).trim().ifBlank { tType.displayName },
                                enabled = true,
                                taskType = tType,
                                frequency = freq,
                                intervalMinutes = j.optInt("intervalMinutes", 360).coerceAtLeast(1),
                                dailyHour = j.optInt("dailyHour", 4).coerceIn(0, 23),
                                dailyMinute = j.optInt("dailyMinute", 0).coerceIn(0, 59),
                                dayInterval = j.optInt("dayInterval", 1).coerceIn(1, 365),
                                daysOfWeek = daysList,
                                weekInterval = j.optInt("weekInterval", 1).coerceIn(1, 52),
                                cronExpression = cronExpr,
                                command = j.optString("command", ""),
                                backupRetentionCount = j.optInt("backupRetentionCount", 5).coerceIn(1, 50)
                            )
                        )
                    }
                    "toggle" -> {
                        val tid = j.optString("taskId", "")
                        val idx = tasks.indexOfFirst { it.id == tid }
                        if (idx >= 0) tasks[idx] = tasks[idx].copy(enabled = !tasks[idx].enabled)
                    }
                    "delete" -> {
                        val tid = j.optString("taskId", "")
                        tasks.removeAll { it.id == tid }
                    }
                }
                serverRepository.updateServer(server.copy(automationConfig = cfg.copy(scheduledTasks = tasks)))
                userRepository.recordAudit(currentUser, "AUTOMATION_TASK_${act.uppercase()}", server.name, act, effectiveIp)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true))
            }
            else -> DesktopWebJsonUtils.sendJson(out, 405, "Method Not Allowed", JSONObject().put("error", "Method not allowed"))
        }
    }

    fun handleDiscordRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String
    ) {
        val cfg = server.discordWebhookConfig
        when {
            sub == null && method == "GET" -> {
                DesktopWebJsonUtils.sendJson(
                    out, 200, "OK",
                    JSONObject()
                        .put("enabled", cfg.enabled)
                        .put("webhookUrl", cfg.webhookUrl)
                        .put("notifyServerStart", cfg.notifyServerStart)
                        .put("notifyServerStop", cfg.notifyServerStop)
                        .put("notifyServerCrash", cfg.notifyServerCrash)
                        .put("notifyPlayerJoin", cfg.notifyPlayerJoin)
                        .put("notifyPlayerLeave", cfg.notifyPlayerLeave)
                        .put("notifyBackupComplete", cfg.notifyBackupComplete)
                        .put("includePlayerSkins", cfg.includePlayerSkins)
                )
            }
            sub == null && method == "POST" -> {
                val j = DesktopWebJsonUtils.parseJson(body)
                val updated = DiscordWebhookConfig(
                    enabled = j.optBoolean("enabled", cfg.enabled),
                    webhookUrl = j.optString("webhookUrl", cfg.webhookUrl).trim(),
                    notifyServerStart = j.optBoolean("notifyServerStart", cfg.notifyServerStart),
                    notifyServerStop = j.optBoolean("notifyServerStop", cfg.notifyServerStop),
                    notifyServerCrash = j.optBoolean("notifyServerCrash", cfg.notifyServerCrash),
                    notifyPlayerJoin = j.optBoolean("notifyPlayerJoin", cfg.notifyPlayerJoin),
                    notifyPlayerLeave = j.optBoolean("notifyPlayerLeave", cfg.notifyPlayerLeave),
                    notifyBackupComplete = j.optBoolean("notifyBackupComplete", cfg.notifyBackupComplete),
                    includePlayerSkins = j.optBoolean("includePlayerSkins", cfg.includePlayerSkins)
                )
                serverRepository.updateServer(server.copy(discordWebhookConfig = updated))
                userRepository.recordAudit(currentUser, "DISCORD_SAVE", server.name, "Updated Discord webhook", effectiveIp)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true))
            }
            sub == "test" && method == "POST" -> {
                val url = DesktopWebJsonUtils.parseJson(body).optString("webhookUrl", cfg.webhookUrl).trim()
                val res = kotlinx.coroutines.runBlocking {
                    com.devwithzachary.mineserve.net.discord.DiscordWebhookClient.sendTestMessage(url, server.name)
                }
                res.fold(
                    onSuccess = { DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true)) },
                    onFailure = { err -> DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", err.message ?: "Discord webhook test failed.")) }
                )
            }
            else -> DesktopWebJsonUtils.sendJson(out, 405, "Method Not Allowed", JSONObject().put("error", "Method not allowed"))
        }
    }

    fun handleCrashRoutes(
        out: OutputStream,
        method: String,
        server: MinecraftServer,
        sub: String?,
        body: String,
        currentUser: PanelUser,
        effectiveIp: String,
        requirePerm: (Permission) -> Boolean
    ) {
        val serverDir = serverRepository.getServerDirectory(server.id)
        when {
            sub == null && method == "GET" -> {
                if (!requirePerm(Permission.SERVER_VIEW)) return
                val report = processManager.crashReports.value[server.id]
                    ?: CrashLogAnalyzer.analyzeServer(serverDir)
                    ?: CrashLogAnalyzer.parseLogContent(processManager.getRecentConsoleLines(server.id, 200).joinToString("\n"))
                if (report == null) {
                    DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("hasCrash", false))
                    return
                }
                val fixesArr = JSONArray().apply {
                    report.suggestedFixes.forEach { fix ->
                        put(
                            JSONObject()
                                .put("label", fix.label)
                                .put("description", fix.description)
                                .put("actionType", fix.actionType.name)
                                .put("payload", fix.payload)
                        )
                    }
                }
                val reportObj = JSONObject()
                    .put("title", report.title)
                    .put("severity", report.severity.name)
                    .put("issueType", report.issueType.name)
                    .put("summary", report.summary)
                    .put("explanation", report.explanation)
                    .put("sourceFile", report.sourceFile)
                    .put("logSnippet", report.logSnippet)
                    .put("suggestedFixes", fixesArr)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("hasCrash", true).put("report", reportObj))
            }
            sub == "fix" && method == "POST" -> {
                if (!requirePerm(Permission.SERVER_SETTINGS_WRITE)) return
                val j = DesktopWebJsonUtils.parseJson(body)
                val actionName = j.optString("actionType", "").trim()
                val payload = j.optString("payload", "").trim()
                val actionType = runCatching { QuickFixType.valueOf(actionName) }.getOrNull()
                if (actionType == null) {
                    DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "Unsupported quick fix: $actionName"))
                    return
                }
                val message = when (actionType) {
                    QuickFixType.ACCEPT_EULA -> {
                        File(serverDir, "eula.txt").writeText("eula=true\n")
                        serverRepository.updateServer(server.copy(eulaAccepted = true))
                        "Accepted EULA in eula.txt"
                    }
                    QuickFixType.CHANGE_JAVA_VERSION -> {
                        val jVer = payload.toIntOrNull() ?: 21
                        serverRepository.updateServer(server.copy(javaVersion = jVer))
                        "Switched Java runtime to Java $jVer"
                    }
                    QuickFixType.INCREASE_RAM -> {
                        val nextRam = (payload.toIntOrNull() ?: (server.allocatedRamMb + 1024)).coerceIn(512, 65536)
                        serverRepository.updateServer(server.copy(allocatedRamMb = nextRam))
                        "Updated RAM allocation to ${nextRam} MB"
                    }
                    QuickFixType.CHANGE_PORT -> {
                        val newPort = payload.toIntOrNull()?.coerceIn(1024, 65535)
                            ?: findNextAvailablePort(serverRepository.servers.value, 25565)
                        serverRepository.updateServer(server.copy(port = newPort))
                        val props = serverRepository.loadServerProperties(server.id)
                        serverRepository.saveServerProperties(server.id, props.copy(serverPort = newPort))
                        "Changed server port to $newPort"
                    }
                    QuickFixType.DELETE_FILE -> {
                        val target = FileStorageUtils.resolveSafePath(serverDir, payload)
                        if (target == null || !target.exists()) {
                            DesktopWebJsonUtils.sendJson(out, 400, "Bad Request", JSONObject().put("error", "File not found: $payload"))
                            return
                        }
                        if (target.isDirectory) target.deleteRecursively() else target.delete()
                        "Deleted $payload"
                    }
                    QuickFixType.OPEN_FILE_EDITOR -> "Open $payload in the File Editor"
                }
                processManager.dismissCrashReport(server.id)
                userRepository.recordAudit(currentUser, "CRASH_FIX", server.name, message, effectiveIp)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true).put("message", message))
            }
            sub == "dismiss" && method == "POST" -> {
                if (!requirePerm(Permission.SERVER_VIEW)) return
                processManager.dismissCrashReport(server.id)
                DesktopWebJsonUtils.sendJson(out, 200, "OK", JSONObject().put("success", true))
            }
            else -> DesktopWebJsonUtils.sendJson(out, 405, "Method Not Allowed", JSONObject().put("error", "Method not allowed"))
        }
    }
}
