package com.devwithzachary.mineserve.admin.web

import android.content.Context
import com.devwithzachary.mineserve.api.ModrinthApiClient
import com.devwithzachary.mineserve.cloud.MineServeCloudManager
import com.devwithzachary.mineserve.diagnostics.DiagnosticManager
import com.devwithzachary.mineserve.diagnostics.LogFilterMode
import com.devwithzachary.mineserve.engine.ChunkOptimizer
import com.devwithzachary.mineserve.engine.ProxyNetworkManager
import com.devwithzachary.mineserve.engine.ServerProcessManager
import com.devwithzachary.mineserve.engine.ServerSchedulerManager
import com.devwithzachary.mineserve.engine.ServerSoftwareManager
import com.devwithzachary.mineserve.engine.WorldManager
import com.devwithzachary.mineserve.engine.WorldPregenManager
import com.devwithzachary.mineserve.model.ChunkPruneOptions
import com.devwithzachary.mineserve.model.DimensionType
import com.devwithzachary.mineserve.model.DiscordWebhookConfig
import com.devwithzachary.mineserve.model.InhabitedTimeThreshold
import com.devwithzachary.mineserve.net.discord.DiscordWebhookClient
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ProxyRoute
import com.devwithzachary.mineserve.model.ScheduleFrequency
import com.devwithzachary.mineserve.model.ScheduledTask
import com.devwithzachary.mineserve.model.ScheduledTaskType
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.model.TunnelProvider
import com.devwithzachary.mineserve.model.WebMapPluginType
import com.devwithzachary.mineserve.modpack.ModpackInstaller
import com.devwithzachary.mineserve.net.portforward.PortForwardManager
import com.devwithzachary.mineserve.net.portforward.PortForwardProtocol
import com.devwithzachary.mineserve.net.portforward.PortForwardState
import com.devwithzachary.mineserve.repository.BackupRepository
import com.devwithzachary.mineserve.repository.PluginRepository
import com.devwithzachary.mineserve.repository.ServerRepository
import com.devwithzachary.mineserve.system.SafeguardConfig
import com.devwithzachary.mineserve.system.SafeguardPreferences
import com.devwithzachary.mineserve.tunnel.TunnelManager
import com.devwithzachary.mineserve.tunnel.TunnelState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

import com.devwithzachary.mineserve.util.FileStorageUtils


internal class WebAdminSystemHandlers(
    private val context: Context,
    private val serverRepository: ServerRepository,
    private val processManager: ServerProcessManager
) {
    private val safeguardPrefs by lazy { SafeguardPreferences(context) }

    suspend fun handleGetPerformance(serverId: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val metrics = processManager.serverMetrics.value[serverId]
        val serverDir = serverRepository.getServerDirectory(serverId)
        val serverBytes = serverRepository.getServerStorageBytes(serverId)
        val freeBytes = serverDir.usableSpace

        val obj = JSONObject()
            .put("status", processManager.getServerStatus(serverId).name)
            .put("allocatedRamMb", server.allocatedRamMb)
            .put("jvmArgs", server.jvmArgs)
            .put("aikarApplied", server.jvmArgs.contains("G1NewSizePercent"))
            .put("serverStorageBytes", serverBytes)
            .put("freeDeviceStorageBytes", freeBytes)
            .put("cpuPercentage", metrics?.cpuPercentage?.toDouble() ?: 0.0)
            .put("ramUsedMb", metrics?.ramUsedMb ?: 0)
            .put("ramMaxMb", metrics?.ramMaxMb ?: server.allocatedRamMb)
            .put("tps", metrics?.tps ?: 20.0)
            .put("mspt", metrics?.mspt ?: 0.0)
            .put("uptimeSeconds", metrics?.uptimeSeconds ?: 0L)
        return webApiOk(obj)
    }

    suspend fun handleApplyAikarFlags(serverId: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val aikarFlags = "-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200 " +
            "-XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC -XX:+AlwaysPreTouch " +
            "-XX:G1NewSizePercent=30 -XX:G1MaxNewSizePercent=40 -XX:G1HeapRegionSize=8M " +
            "-XX:G1ReservePercent=20 -XX:G1HeapWastePercent=5 -XX:G1MixedGCCountTarget=4 " +
            "-XX:InitiatingHeapOccupancyPercent=15 -XX:G1MixedGCLiveThresholdPercent=90 " +
            "-XX:G1RSetUpdatingPauseTimePercent=5 -XX:SurvivorRatio=32 -XX:+PerfDisableSharedMem " +
            "-XX:MaxTenuringThreshold=1"
        serverRepository.updateServer(server.copy(jvmArgs = aikarFlags))
        return webApiOk(JSONObject().put("success", true).put("jvmArgs", aikarFlags))
    }

    // --- Automation ---

    fun handleGetAutomation(serverId: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val cfg = server.automationConfig
        val tasksArr = JSONArray()
        for (t in cfg.scheduledTasks) {
            tasksArr.put(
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
                    .put("cronExpression", t.cronExpression)
                    .put("command", t.command)
                    .put("backupRetentionCount", t.backupRetentionCount)
                    .put("lastRunTimestamp", t.lastRunTimestamp)
            )
        }
        return webApiOk(
            JSONObject()
                .put("idleSleepEnabled", cfg.idleSleepEnabled)
                .put("idleSleepTimeoutMinutes", cfg.idleSleepTimeoutMinutes)
                .put("autoWakeOnPing", cfg.autoWakeOnPing)
                .put("scheduledTasks", tasksArr)
        )
    }

    suspend fun handleSaveAutomation(serverId: String, body: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val json = parseWebJsonObject(body)
        val updatedCfg = server.automationConfig.copy(
            idleSleepEnabled = json.optBoolean("idleSleepEnabled", server.automationConfig.idleSleepEnabled),
            idleSleepTimeoutMinutes = json.optInt("idleSleepTimeoutMinutes", server.automationConfig.idleSleepTimeoutMinutes).coerceIn(1, 240),
            autoWakeOnPing = json.optBoolean("autoWakeOnPing", server.automationConfig.autoWakeOnPing)
        )
        serverRepository.updateServer(server.copy(automationConfig = updatedCfg))
        return webApiOk(JSONObject().put("success", true))
    }

    suspend fun handleAutomationTask(serverId: String, action: String, body: String): WebApiResult {
        val server = serverRepository.getServer(serverId) ?: return webApiNotFound("Server not found")
        val json = parseWebJsonObject(body)
        val tasks = server.automationConfig.scheduledTasks.toMutableList()

        when (action) {
            "add" -> {
                val taskType = runCatching { ScheduledTaskType.valueOf(json.optString("taskType", "WORLD_BACKUP")) }
                    .getOrDefault(ScheduledTaskType.WORLD_BACKUP)
                val frequency = runCatching { ScheduleFrequency.valueOf(json.optString("frequency", "INTERVAL")) }
                    .getOrDefault(ScheduleFrequency.INTERVAL)
                val taskName = json.optString("name", taskType.displayName).trim().ifBlank { taskType.displayName }
                val newTask = ScheduledTask(
                    id = UUID.randomUUID().toString().take(8),
                    serverId = serverId,
                    name = taskName,
                    enabled = true,
                    taskType = taskType,
                    frequency = frequency,
                    intervalMinutes = json.optInt("intervalMinutes", 360).coerceAtLeast(1),
                    dailyHour = json.optInt("dailyHour", 4).coerceIn(0, 23),
                    dailyMinute = json.optInt("dailyMinute", 0).coerceIn(0, 59),
                    cronExpression = json.optString("cronExpression", ""),
                    command = json.optString("command", ""),
                    backupRetentionCount = json.optInt("backupRetentionCount", 5).coerceIn(1, 50)
                )
                tasks.add(newTask)
            }
            "toggle" -> {
                val taskId = json.optString("taskId", "")
                val idx = tasks.indexOfFirst { it.id == taskId }
                if (idx < 0) return webApiNotFound("Task not found")
                tasks[idx] = tasks[idx].copy(enabled = !tasks[idx].enabled)
            }
            "delete" -> {
                val taskId = json.optString("taskId", "")
                tasks.removeAll { it.id == taskId }
            }
            else -> return webApiBadRequest("Unknown task action: $action")
        }

        val updatedCfg = server.automationConfig.copy(scheduledTasks = tasks)
        serverRepository.updateServer(server.copy(automationConfig = updatedCfg))
        return webApiOk(JSONObject().put("success", true))
    }

    // --- World ---


    fun handleGetSafeguards(): WebApiResult {
        val cfg = safeguardPrefs.load()
        return webApiOk(
            JSONObject()
                .put("batteryAutoStopEnabled", cfg.batteryAutoStopEnabled)
                .put("minBatteryPercent", cfg.minBatteryPercent)
                .put("thermalAutoStopEnabled", cfg.thermalAutoStopEnabled)
                .put("maxBatteryTempC", cfg.maxBatteryTempC)
        )
    }

    fun handleSaveSafeguards(body: String): WebApiResult {
        val current = safeguardPrefs.load()
        val json = parseWebJsonObject(body)
        val updated = SafeguardConfig(
            batteryAutoStopEnabled = json.optBoolean("batteryAutoStopEnabled", current.batteryAutoStopEnabled),
            minBatteryPercent = json.optInt("minBatteryPercent", current.minBatteryPercent).coerceIn(5, 50),
            thermalAutoStopEnabled = json.optBoolean("thermalAutoStopEnabled", current.thermalAutoStopEnabled),
            maxBatteryTempC = json.optInt("maxBatteryTempC", current.maxBatteryTempC).coerceIn(35, 60)
        )
        safeguardPrefs.save(updated)
        return webApiOk(
            JSONObject()
                .put("success", true)
                .put("batteryAutoStopEnabled", updated.batteryAutoStopEnabled)
                .put("minBatteryPercent", updated.minBatteryPercent)
                .put("thermalAutoStopEnabled", updated.thermalAutoStopEnabled)
                .put("maxBatteryTempC", updated.maxBatteryTempC)
        )
    }

    suspend fun handleCaptureLogcat(filterName: String?): WebApiResult {
        val mode = runCatching { LogFilterMode.valueOf((filterName ?: "").uppercase()) }
            .getOrDefault(LogFilterMode.MINESERVE_TAGS)
        val logs = DiagnosticManager.captureLogcat(mode, 600)
        return webApiOk(
            JSONObject()
                .put("filter", mode.name)
                .put("logs", logs)
        )
    }

    suspend fun handleRunSelfTest(): WebApiResult {
        val results = DiagnosticManager.runNetworkSelfTest(context)
        val arr = JSONArray()
        for (r in results) {
            arr.put(
                JSONObject()
                    .put("name", r.name)
                    .put("passed", r.passed)
                    .put("detail", r.detail)
            )
        }
        return webApiOk(JSONObject().put("checks", arr))
    }

    suspend fun exportDiagnosticZip(filterName: String?): Pair<File?, WebApiResult?> {
        val mode = runCatching { LogFilterMode.valueOf((filterName ?: "").uppercase()) }
            .getOrDefault(LogFilterMode.MINESERVE_TAGS)
        val logs = DiagnosticManager.captureLogcat(mode, 600)
        val checks = DiagnosticManager.runNetworkSelfTest(context)
        val zipFile = DiagnosticManager.exportDiagnosticBundle(context, logs, checks)
            ?: return Pair(null, WebApiResult(500, "Internal Server Error", JSONObject().put("error", "Failed to export diagnostic bundle.")))
        return Pair(zipFile, null)
    }


}
