package com.devwithzachary.mineserve.desktop.ui.tabs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.designsystem.components.MineServeCard
import com.devwithzachary.mineserve.designsystem.components.MineServeEmptyState
import com.devwithzachary.mineserve.designsystem.components.MineServePreferenceRow
import com.devwithzachary.mineserve.designsystem.components.MineServeSettingsGroup
import com.devwithzachary.mineserve.designsystem.components.MineServeTableContainer
import com.devwithzachary.mineserve.designsystem.components.MineServeTableMonoText
import com.devwithzachary.mineserve.designsystem.components.MineServeTableRow
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.desktop.ui.DesktopViewModel
import com.devwithzachary.mineserve.engine.CronExpression
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ScheduleFrequency
import com.devwithzachary.mineserve.model.ScheduledTask
import com.devwithzachary.mineserve.model.ScheduledTaskType
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopAutomationTab(
    viewModel: DesktopViewModel,
    server: MinecraftServer
) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current
    val cfg = server.automationConfig

    var idleSleep by remember(server.id) { mutableStateOf(cfg.idleSleepEnabled) }
    var idleMinutes by remember(server.id) { mutableStateOf(cfg.idleSleepTimeoutMinutes.toString()) }
    var autoWake by remember(server.id) { mutableStateOf(cfg.autoWakeOnPing) }

    var newTaskName by remember { mutableStateOf("") }
    var newTaskType by remember { mutableStateOf(ScheduledTaskType.WORLD_BACKUP) }
    var newFrequency by remember { mutableStateOf(ScheduleFrequency.INTERVAL) }
    var newIntervalMin by remember { mutableStateOf("360") }
    var newDailyHour by remember { mutableStateOf("04") }
    var newDailyMinute by remember { mutableStateOf("00") }
    var newDayInterval by remember { mutableStateOf("2") }
    var newDaysOfWeek by remember { mutableStateOf(setOf(Calendar.SUNDAY)) }
    var newCronExpr by remember { mutableStateOf("0 */6 * * *") }
    var newRetentionCount by remember { mutableStateOf("5") }
    var newCommand by remember { mutableStateOf("") }

    var discordEnabled by remember(server.id) { mutableStateOf(server.discordWebhookConfig.enabled) }
    var discordUrl by remember(server.id) { mutableStateOf(server.discordWebhookConfig.webhookUrl) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Smart Idle Sleep & Auto-Wake
        MineServeSettingsGroup(title = "Smart Idle Sleep & Auto-Wake") {
            MineServePreferenceRow(
                title = "Enable Idle Auto-Sleep",
                subtitle = "Automatically stop the server after inactivity to save CPU and RAM",
                checked = idleSleep,
                onCheckedChange = { idleSleep = it },
                icon = Icons.Rounded.PowerSettingsNew
            )
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
            MineServePreferenceRow(
                title = "Auto-Wake on Player Ping",
                subtitle = "Wake the server automatically when a player joins or pings the port",
                checked = autoWake,
                onCheckedChange = { autoWake = it }
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = idleMinutes,
                    onValueChange = { idleMinutes = it },
                    label = { Text("Idle Timeout (minutes)") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                    modifier = Modifier.width(200.dp)
                )
                Button(
                    onClick = {
                        val updated = cfg.copy(
                            idleSleepEnabled = idleSleep,
                            idleSleepTimeoutMinutes = idleMinutes.toIntOrNull()?.coerceIn(1, 240) ?: 30,
                            autoWakeOnPing = autoWake
                        )
                        viewModel.serverRepository.updateServer(server.copy(automationConfig = updated))
                        viewModel.showToast("Saved automation settings")
                    },
                    shape = ShapeDefaults.Medium
                ) {
                    Text("Save Idle Policy")
                }
            }
        }

        // Scheduled Tasks (Interval & Cron)
        MineServeCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(
                    text = "Scheduled Tasks (${cfg.scheduledTasks.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newTaskName,
                    onValueChange = { newTaskName = it },
                    label = { Text("Task Name (optional)") },
                    singleLine = true,
                    modifier = Modifier.width(200.dp)
                )
                ScheduledTaskType.entries.forEach { t ->
                    FilterChip(
                        selected = newTaskType == t,
                        onClick = { newTaskType = t },
                        label = { Text(t.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colorScheme.secondaryContainer,
                            selectedLabelColor = colorScheme.onSecondaryContainer,
                            containerColor = colorScheme.surfaceContainerHigh,
                            labelColor = colorScheme.onSurfaceVariant
                        ),
                        border = null
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                ScheduleFrequency.entries.forEach { freq ->
                    FilterChip(
                        selected = newFrequency == freq,
                        onClick = { newFrequency = freq },
                        label = { Text(freq.displayName) },
                        border = null
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                when (newFrequency) {
                    ScheduleFrequency.INTERVAL -> {
                        OutlinedTextField(
                            value = newIntervalMin,
                            onValueChange = { newIntervalMin = it },
                            label = { Text("Every (min)") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.width(130.dp)
                        )
                    }
                    ScheduleFrequency.DAILY_TIME,
                    ScheduleFrequency.EVERY_X_DAYS,
                    ScheduleFrequency.WEEKLY_DAYS -> {
                        if (newFrequency == ScheduleFrequency.EVERY_X_DAYS) {
                            OutlinedTextField(
                                value = newDayInterval,
                                onValueChange = { newDayInterval = it },
                                label = { Text("Every (days)") },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                                modifier = Modifier.width(120.dp)
                            )
                        }
                        OutlinedTextField(
                            value = newDailyHour,
                            onValueChange = { newDailyHour = it },
                            label = { Text("Hour (0-23)") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.width(115.dp)
                        )
                        OutlinedTextField(
                            value = newDailyMinute,
                            onValueChange = { newDailyMinute = it },
                            label = { Text("Minute (0-59)") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.width(125.dp)
                        )
                    }
                    ScheduleFrequency.CUSTOM_CRON -> {
                        OutlinedTextField(
                            value = newCronExpr,
                            onValueChange = { newCronExpr = it },
                            label = { Text("Cron Expression") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.width(190.dp)
                        )
                    }
                }
                if (newTaskType == ScheduledTaskType.WORLD_BACKUP || newTaskType == ScheduledTaskType.FULL_BACKUP) {
                    OutlinedTextField(
                        value = newRetentionCount,
                        onValueChange = { newRetentionCount = it },
                        label = { Text("Keep Backups") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                        modifier = Modifier.width(130.dp)
                    )
                }
                if (newTaskType == ScheduledTaskType.CUSTOM_COMMAND || newTaskType == ScheduledTaskType.BROADCAST_MESSAGE) {
                    OutlinedTextField(
                        value = newCommand,
                        onValueChange = { newCommand = it },
                        label = { Text(if (newTaskType == ScheduledTaskType.CUSTOM_COMMAND) "Console Command" else "Broadcast Text") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                        modifier = Modifier.width(240.dp)
                    )
                }
                Button(
                    onClick = {
                        val trimmedCron = newCronExpr.trim()
                        if (newFrequency == ScheduleFrequency.CUSTOM_CRON && CronExpression.parse(trimmedCron) == null) {
                            viewModel.showToast("Invalid cron expression. Expected 5 fields (e.g. 0 */6 * * *).")
                            return@Button
                        }
                        val task = ScheduledTask(
                            id = UUID.randomUUID().toString().take(8),
                            serverId = server.id,
                            name = newTaskName.trim().ifBlank { newTaskType.displayName },
                            enabled = true,
                            taskType = newTaskType,
                            frequency = newFrequency,
                            intervalMinutes = newIntervalMin.toIntOrNull()?.coerceAtLeast(1) ?: 360,
                            dailyHour = newDailyHour.toIntOrNull()?.coerceIn(0, 23) ?: 4,
                            dailyMinute = newDailyMinute.toIntOrNull()?.coerceIn(0, 59) ?: 0,
                            dayInterval = if (newFrequency == ScheduleFrequency.EVERY_X_DAYS) {
                                newDayInterval.toIntOrNull()?.coerceIn(1, 365) ?: 2
                            } else 1,
                            daysOfWeek = if (newFrequency == ScheduleFrequency.WEEKLY_DAYS) {
                                newDaysOfWeek.sorted().ifEmpty { listOf(Calendar.SUNDAY) }
                            } else emptyList(),
                            cronExpression = if (newFrequency == ScheduleFrequency.CUSTOM_CRON) trimmedCron else "",
                            command = newCommand.trim(),
                            backupRetentionCount = newRetentionCount.toIntOrNull()?.coerceIn(1, 50) ?: 5
                        )
                        viewModel.serverRepository.updateServer(
                            server.copy(automationConfig = cfg.copy(scheduledTasks = cfg.scheduledTasks + task))
                        )
                        newTaskName = ""
                        newCommand = ""
                        viewModel.showToast("Added scheduled task ${task.name}")
                    },
                    shape = ShapeDefaults.Medium
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Task")
                }
            }
            if (newFrequency == ScheduleFrequency.WEEKLY_DAYS) {
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Calendar.SUNDAY to "Sun",
                        Calendar.MONDAY to "Mon",
                        Calendar.TUESDAY to "Tue",
                        Calendar.WEDNESDAY to "Wed",
                        Calendar.THURSDAY to "Thu",
                        Calendar.FRIDAY to "Fri",
                        Calendar.SATURDAY to "Sat"
                    ).forEach { (dayInt, dayLabel) ->
                        val selected = dayInt in newDaysOfWeek
                        FilterChip(
                            selected = selected,
                            onClick = {
                                newDaysOfWeek = if (selected && newDaysOfWeek.size > 1) {
                                    newDaysOfWeek - dayInt
                                } else {
                                    newDaysOfWeek + dayInt
                                }
                            },
                            label = { Text(dayLabel) },
                            border = null
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (cfg.scheduledTasks.isEmpty()) {
                MineServeEmptyState(
                    icon = Icons.Rounded.Schedule,
                    title = "No Scheduled Tasks",
                    supportingText = "Add an automated backup, restart, or command schedule above."
                )
            } else {
                MineServeTableContainer(modifier = Modifier.fillMaxWidth()) {
                    cfg.scheduledTasks.forEachIndexed { idx, task ->
                        MineServeTableRow(
                            showDivider = idx < cfg.scheduledTasks.lastIndex,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurface
                                )
                                MineServeTableMonoText(
                                    text = "${task.taskType.displayName} - ${task.frequencyDescription}",
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Switch(
                                    checked = task.enabled,
                                    onCheckedChange = { enabled ->
                                        val next = cfg.scheduledTasks.map { if (it.id == task.id) it.copy(enabled = enabled) else it }
                                        viewModel.serverRepository.updateServer(server.copy(automationConfig = cfg.copy(scheduledTasks = next)))
                                    }
                                )
                                IconButton(
                                    onClick = {
                                        val next = cfg.scheduledTasks.filterNot { it.id == task.id }
                                        viewModel.serverRepository.updateServer(server.copy(automationConfig = cfg.copy(scheduledTasks = next)))
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = "Delete task",
                                        tint = colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Discord Webhook Event Notifications
        MineServeSettingsGroup(title = "Discord Webhook Notifications") {
            MineServePreferenceRow(
                title = "Enable Webhook Alerts",
                subtitle = "Send server start, stop, crash, and player events to Discord",
                checked = discordEnabled,
                onCheckedChange = { discordEnabled = it },
                icon = Icons.Rounded.Notifications
            )
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = discordUrl,
                    onValueChange = { discordUrl = it },
                    label = { Text("Discord Webhook URL") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    FilledTonalButton(
                        onClick = {
                            viewModel.scope.launch {
                                val res = com.devwithzachary.mineserve.net.discord.DiscordWebhookClient.sendTestMessage(discordUrl.trim(), server.name)
                                viewModel.showToast(
                                    res.fold(
                                        onSuccess = { "Sent test message to Discord!" },
                                        onFailure = { it.message ?: "Discord webhook test failed" }
                                    )
                                )
                            }
                        },
                        shape = ShapeDefaults.Medium
                    ) {
                        Text("Test")
                    }
                    Button(
                        onClick = {
                            val updated = server.discordWebhookConfig.copy(
                                enabled = discordEnabled,
                                webhookUrl = discordUrl.trim()
                            )
                            viewModel.serverRepository.updateServer(server.copy(discordWebhookConfig = updated))
                            viewModel.showToast("Saved Discord webhook settings")
                        },
                        shape = ShapeDefaults.Medium
                    ) {
                        Text("Save Webhook")
                    }
                }
            }
        }
    }
}
