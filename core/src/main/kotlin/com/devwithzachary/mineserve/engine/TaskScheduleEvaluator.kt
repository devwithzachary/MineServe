package com.devwithzachary.mineserve.engine

import com.devwithzachary.mineserve.model.ScheduleFrequency
import com.devwithzachary.mineserve.model.ScheduledTask
import java.util.Calendar

/**
 * Shared schedule due-time evaluation, next-run calculation, and command formatting
 * used by both Android and Desktop task schedulers.
 */
object TaskScheduleEvaluator {

    private const val MIN_RETRIGGER_WINDOW_MS = 50_000L
    private const val MILLIS_PER_MINUTE = 60_000L
    private const val MILLIS_PER_HOUR = 3_600_000L
    private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

    fun isTaskDue(task: ScheduledTask, now: Long): Boolean {
        if (task.lastRunTimestamp > 0L && now - task.lastRunTimestamp < MIN_RETRIGGER_WINDOW_MS) {
            return false
        }
        if (task.nextRunTimestamp > 0L) {
            return now >= task.nextRunTimestamp
        }
        return when (task.frequency) {
            ScheduleFrequency.INTERVAL -> {
                if (task.lastRunTimestamp == 0L) {
                    false
                } else {
                    val intervalMs = task.intervalMinutes.coerceAtLeast(1) * MILLIS_PER_MINUTE
                    now - task.lastRunTimestamp >= intervalMs
                }
            }
            ScheduleFrequency.DAILY_TIME, ScheduleFrequency.EVERY_X_DAYS -> {
                val cal = Calendar.getInstance().apply { timeInMillis = now }
                cal.get(Calendar.HOUR_OF_DAY) == task.dailyHour && cal.get(Calendar.MINUTE) == task.dailyMinute
            }
            ScheduleFrequency.WEEKLY_DAYS -> {
                val cal = Calendar.getInstance().apply { timeInMillis = now }
                val currentDow = cal.get(Calendar.DAY_OF_WEEK)
                val isDayMatch = task.daysOfWeek.isEmpty() || task.daysOfWeek.contains(currentDow)
                val isTimeMatch = cal.get(Calendar.HOUR_OF_DAY) == task.dailyHour && cal.get(Calendar.MINUTE) == task.dailyMinute
                isDayMatch && isTimeMatch
            }
            ScheduleFrequency.CUSTOM_CRON -> {
                val cal = Calendar.getInstance().apply { timeInMillis = now }
                CronExpression.parse(task.cronExpression)?.matches(cal) ?: false
            }
        }
    }

    fun calculateNextRun(task: ScheduledTask, referenceTime: Long = System.currentTimeMillis()): Long {
        return when (task.frequency) {
            ScheduleFrequency.INTERVAL -> {
                val mins = task.intervalMinutes.coerceAtLeast(1)
                referenceTime + (mins * MILLIS_PER_MINUTE)
            }
            ScheduleFrequency.DAILY_TIME, ScheduleFrequency.EVERY_X_DAYS -> {
                val dayStep = task.dayInterval.coerceAtLeast(1)
                val cal = buildTimeCalendar(referenceTime, task.dailyHour, task.dailyMinute)
                if (cal.timeInMillis <= referenceTime) {
                    cal.add(Calendar.DAY_OF_YEAR, dayStep)
                }
                cal.timeInMillis
            }
            ScheduleFrequency.WEEKLY_DAYS -> calculateNextWeeklyRun(task, referenceTime)
            ScheduleFrequency.CUSTOM_CRON -> {
                val cron = CronExpression.parse(task.cronExpression)
                val next = cron?.next(referenceTime) ?: 0L
                if (next > 0L) next else referenceTime + MILLIS_PER_HOUR
            }
        }
    }

    fun formatBroadcastCommand(rawCommand: String): String {
        return when {
            rawCommand.startsWith("/") -> rawCommand.removePrefix("/")
            rawCommand.startsWith("say ", ignoreCase = true) -> rawCommand
            else -> "say $rawCommand"
        }
    }

    fun formatCustomCommand(rawCommand: String): String =
        if (rawCommand.startsWith("/")) rawCommand.removePrefix("/") else rawCommand

    private fun buildTimeCalendar(referenceTime: Long, hour: Int, minute: Int): Calendar {
        return Calendar.getInstance().apply {
            timeInMillis = referenceTime
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    private fun calculateNextWeeklyRun(task: ScheduledTask, referenceTime: Long): Long {
        val selectedDays = task.daysOfWeek.ifEmpty { listOf(Calendar.SUNDAY) }
        val weekInterval = task.weekInterval.coerceAtLeast(1)
        val cal = buildTimeCalendar(referenceTime, task.dailyHour, task.dailyMinute)
        if (cal.timeInMillis <= referenceTime) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        val maxDaysAhead = (7 * weekInterval + 7).coerceAtMost(90)
        for (d in 0 until maxDaysAhead) {
            if (selectedDays.contains(cal.get(Calendar.DAY_OF_WEEK))) {
                if (weekInterval <= 1 || task.lastRunTimestamp == 0L) {
                    return cal.timeInMillis
                }
                val elapsedDays = (cal.timeInMillis - task.lastRunTimestamp) / MILLIS_PER_DAY
                if (elapsedDays >= (weekInterval - 1) * 7L + 1L) {
                    return cal.timeInMillis
                }
            }
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return cal.timeInMillis
    }
}
