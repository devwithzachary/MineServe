package com.devwithzachary.mineserve.engine

import android.content.Context
import android.util.Log
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ScheduledTask
import com.devwithzachary.mineserve.model.ScheduledTaskType
import com.devwithzachary.mineserve.net.discord.DiscordWebhookClient
import com.devwithzachary.mineserve.repository.BackupRepository
import com.devwithzachary.mineserve.repository.ServerRepository
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class ServerSchedulerManager private constructor(
    private val context: Context,
    private val serverRepository: ServerRepository,
    private val backupRepository: BackupRepository
) {
    companion object {
        private const val TAG = "ServerSchedulerManager"

        @Volatile
        private var INSTANCE: ServerSchedulerManager? = null

        fun getInstance(
            context: Context,
            serverRepository: ServerRepository,
            backupRepository: BackupRepository
        ): ServerSchedulerManager {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ServerSchedulerManager(
                    context.applicationContext,
                    serverRepository,
                    backupRepository
                ).also { INSTANCE = it }
            }
        }
    }

    private val job = Job()
    private val scope = CoroutineScope(Dispatchers.IO + job)
    private var schedulerJob: Job? = null

    var processManagerProvider: (() -> ServerProcessManager)? = null
    var startServerCallback: ((MinecraftServer) -> Unit)? = null

    fun start() {
        if (schedulerJob?.isActive == true) return
        schedulerJob = scope.launch {
            Log.d(TAG, "ServerSchedulerManager started")
            while (isActive) {
                try {
                    evaluateTasks()
                } catch (e: Exception) {
                    Log.e(TAG, "Error evaluating scheduled tasks", e)
                }
                delay(30_000) // Check every 30 seconds
            }
        }
    }

    fun stop() {
        schedulerJob?.cancel()
        schedulerJob = null
    }

    private suspend fun evaluateTasks() {
        val servers = serverRepository.servers.value
        val now = System.currentTimeMillis()

        for (server in servers) {
            val tasks = server.automationConfig.scheduledTasks
            if (tasks.isEmpty()) continue

            var serverUpdated = false
            val updatedTasks = tasks.map { task ->
                if (!task.enabled) return@map task

                if (task.nextRunTimestamp == 0L) {
                    serverUpdated = true
                    val initialNextRun = calculateNextRun(task, now)
                    return@map task.copy(nextRunTimestamp = initialNextRun)
                }

                val isDue = checkIfTaskIsDue(task, now)
                if (isDue) {
                    executeTask(server, task)
                    serverUpdated = true
                    val nextRun = calculateNextRun(task, now)
                    task.copy(lastRunTimestamp = now, nextRunTimestamp = nextRun)
                } else {
                    task
                }
            }

            if (serverUpdated) {
                val updatedConfig = server.automationConfig.copy(scheduledTasks = updatedTasks)
                serverRepository.updateServer(server.copy(automationConfig = updatedConfig))
            }
        }
    }

    private fun checkIfTaskIsDue(task: ScheduledTask, now: Long): Boolean =
        TaskScheduleEvaluator.isTaskDue(task, now)

    fun calculateNextRun(task: ScheduledTask, referenceTime: Long = System.currentTimeMillis()): Long =
        TaskScheduleEvaluator.calculateNextRun(task, referenceTime)

    private suspend fun executeTask(server: MinecraftServer, task: ScheduledTask) {
        val processManager = processManagerProvider?.invoke() ?: return
        val isRunning = processManager.isServerRunning(server.id)
        val serverDir = serverRepository.getServerDirectory(server.id)

        Log.i(TAG, "Executing scheduled task '${task.name}' (${task.taskType}) on server ${server.name}")

        when (task.taskType) {
            ScheduledTaskType.WORLD_BACKUP ->
                runBackupTask(processManager, server, serverDir, task, isRunning, isWorldOnly = true)
            ScheduledTaskType.FULL_BACKUP ->
                runBackupTask(processManager, server, serverDir, task, isRunning, isWorldOnly = false)
            ScheduledTaskType.RESTART_SERVER -> {
                if (isRunning) {
                    processManager.sendCommand(server.id, "say [MineServe] Automated scheduled server restart in 10 seconds...")
                    delay(10_000)
                    processManager.stopServer(server.id)
                    for (i in 0 until 30) {
                        if (processManager.isServerFullyStopped(server.id)) break
                        delay(1000)
                    }
                    startServerCallback?.invoke(server)
                }
            }
            ScheduledTaskType.BROADCAST_MESSAGE -> {
                if (isRunning) {
                    processManager.sendCommand(server.id, TaskScheduleEvaluator.formatBroadcastCommand(task.command))
                }
            }
            ScheduledTaskType.CUSTOM_COMMAND -> {
                if (isRunning && task.command.isNotBlank()) {
                    processManager.sendCommand(server.id, TaskScheduleEvaluator.formatCustomCommand(task.command))
                }
            }
        }
    }

    private suspend fun runBackupTask(
        processManager: ServerProcessManager,
        server: MinecraftServer,
        serverDir: File,
        task: ScheduledTask,
        isRunning: Boolean,
        isWorldOnly: Boolean
    ) {
        if (isRunning) {
            processManager.sendCommand(server.id, "save-off")
            processManager.sendCommand(server.id, "save-all flush")
            delay(2000)
        }
        val prefix = if (isWorldOnly) "world_backup_auto" else "full_server_backup_auto"
        val label = if (isWorldOnly) "World Backup" else "Full Server Backup"
        val kind = if (isWorldOnly) "world" else "full"
        val result = backupRepository.createBackup(
            serverDir = serverDir,
            isWorldOnly = isWorldOnly,
            customName = "${prefix}_${System.currentTimeMillis()}"
        )
        if (result != null) {
            DiscordWebhookClient.notifyBackupCompleted(server, label, result.fileName)
        }
        val prunedCount = if (result != null && task.backupRetentionCount > 0) {
            backupRepository.pruneBackups(
                serverDir = serverDir,
                isWorldOnly = isWorldOnly,
                maxToKeep = task.backupRetentionCount
            )
        } else 0
        if (isRunning) {
            processManager.sendCommand(server.id, "save-on")
            val pruneNotice = if (prunedCount > 0) " (pruned $prunedCount older backup${if (prunedCount > 1) "s" else ""})" else ""
            val notice = "\r\n\u001B[32m[MineServe Scheduler] Automated $kind backup completed: ${result?.fileName ?: "done"}$pruneNotice\u001B[0m\r\n"
            processManager.getEmulator(server.id).appendBytes(notice.toByteArray(Charsets.UTF_8), notice.length)
        }
    }
}
