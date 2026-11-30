package com.devwithzachary.mineserve.util

object MinecraftCommandRegistry {
    val ROOT_COMMANDS = listOf(
        "/ban", "/ban-ip", "/clear", "/clone", "/deop", "/difficulty", "/effect",
        "/enchant", "/gamemode", "/give", "/help", "/kick", "/kill", "/list",
        "/op", "/pardon", "/reload", "/save-all", "/save-off", "/save-on", "/say",
        "/seed", "/setblock", "/stop", "/teleport", "/tell", "/tellraw", "/time",
        "/tp", "/tps", "/weather", "/whitelist", "/worldborder"
    )

    val SUBCOMMANDS = mapOf(
        "/time set " to listOf("day", "night", "noon", "midnight", "0", "6000", "12000", "18000"),
        "/time " to listOf("set ", "add ", "query "),
        "/weather " to listOf("clear", "rain", "thunder"),
        "/gamemode " to listOf("survival", "creative", "adventure", "spectator"),
        "/difficulty " to listOf("peaceful", "easy", "normal", "hard"),
        "/whitelist " to listOf("on", "off", "list", "add ", "remove ", "reload"),
        "/effect give " to listOf("speed", "slowness", "haste", "strength", "instant_health", "jump_boost", "regeneration", "night_vision"),
        "/effect " to listOf("give ", "clear "),
        "/save-all " to listOf("flush")
    )

    val PLAYER_PREFIXES = listOf(
        "/whitelist remove ",
        "/whitelist add ",
        "/gamemode survival ",
        "/gamemode creative ",
        "/gamemode adventure ",
        "/gamemode spectator ",
        "/teleport ",
        "/pardon ",
        "/deop ",
        "/kick ",
        "/give ",
        "/tell ",
        "/clear ",
        "/kill ",
        "/ban ",
        "/op ",
        "/tp "
    )

    fun getSuggestions(input: String, onlinePlayers: List<String> = emptyList()): List<String> {
        val trimmed = input.trimStart()
        if (!trimmed.startsWith("/")) return emptyList()

        if (onlinePlayers.isNotEmpty()) {
            for (prefix in PLAYER_PREFIXES) {
                if (trimmed.startsWith(prefix, ignoreCase = true)) {
                    val arg = trimmed.substring(prefix.length)
                    if (!arg.contains(' ')) {
                        return onlinePlayers.filter { it.startsWith(arg, ignoreCase = true) }
                    }
                }
            }
        }

        for ((prefix, subList) in SUBCOMMANDS) {
            if (trimmed.startsWith(prefix, ignoreCase = true)) {
                val arg = trimmed.substring(prefix.length)
                return if (arg.isBlank()) {
                    subList
                } else {
                    subList.filter { it.startsWith(arg, ignoreCase = true) }
                }
            }
        }

        return ROOT_COMMANDS.filter { it.startsWith(trimmed, ignoreCase = true) }
    }

    fun applySuggestion(currentInput: String, suggestion: String): String {
        val trimmed = currentInput.trimStart()
        for (prefix in PLAYER_PREFIXES) {
            if (trimmed.startsWith(prefix, ignoreCase = true) && !trimmed.substring(prefix.length).contains(' ')) {
                return "$prefix$suggestion "
            }
        }
        for ((prefix, _) in SUBCOMMANDS) {
            if (trimmed.startsWith(prefix, ignoreCase = true)) {
                return "$prefix$suggestion"
            }
        }
        return if (suggestion.endsWith(" ")) suggestion else "$suggestion "
    }
}
