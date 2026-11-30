package com.devwithzachary.mineserve.repository

import com.devwithzachary.mineserve.model.ConsoleMacro
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class ConsoleMacroStore(private val file: File) {
    companion object {
        val DEFAULT_MACROS = listOf(
            ConsoleMacro(id = "1", label = "Day", command = "/time set day", autoExecute = true),
            ConsoleMacro(id = "2", label = "Clear Weather", command = "/weather clear", autoExecute = true),
            ConsoleMacro(id = "3", label = "Save World", command = "/save-all", autoExecute = true),
            ConsoleMacro(id = "4", label = "Check TPS", command = "/tps", autoExecute = true),
            ConsoleMacro(id = "5", label = "Whitelist ON", command = "/whitelist on", autoExecute = true),
            ConsoleMacro(id = "6", label = "OP Player", command = "/op ", autoExecute = false),
            ConsoleMacro(id = "7", label = "Creative", command = "/gamemode creative ", autoExecute = false),
            ConsoleMacro(id = "8", label = "Survival", command = "/gamemode survival ", autoExecute = false),
            ConsoleMacro(id = "9", label = "Broadcast", command = "/say Hello World!", autoExecute = false),
            ConsoleMacro(id = "10", label = "Stop Server", command = "/stop", autoExecute = true)
        )
    }

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    @Synchronized
    fun getMacros(): List<ConsoleMacro> {
        if (!file.exists() || !file.isFile) return DEFAULT_MACROS
        return try {
            val list = json.decodeFromString<List<ConsoleMacro>>(file.readText())
            if (list.isEmpty()) DEFAULT_MACROS else list
        } catch (_: Exception) {
            // Fall back to default macros if the persisted file is unreadable or corrupt.
            DEFAULT_MACROS
        }
    }

    @Synchronized
    fun saveMacros(macros: List<ConsoleMacro>): List<ConsoleMacro> {
        val sanitized = macros.mapNotNull { macro ->
            val label = macro.label.trim()
            val command = macro.command.trimStart()
            if (label.isBlank() || command.isBlank()) {
                null
            } else {
                macro.copy(
                    id = macro.id.trim().ifBlank { UUID.randomUUID().toString().take(8) },
                    label = label,
                    command = command
                )
            }
        }.take(40)
        file.parentFile?.mkdirs()
        val tempFile = File(file.parentFile, "${file.name}.tmp")
        tempFile.writeText(json.encodeToString(sanitized))
        if (!tempFile.renameTo(file)) {
            file.writeText(tempFile.readText())
            tempFile.delete()
        }
        return sanitized
    }

    @Synchronized
    fun resetToDefaults(): List<ConsoleMacro> {
        return saveMacros(DEFAULT_MACROS)
    }
}
