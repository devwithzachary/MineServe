package com.devwithzachary.mineserve.engine

import kotlin.math.min

sealed interface ConsoleEvent {
    data object ServerReady : ConsoleEvent
    data object ServerStopping : ConsoleEvent
    data class PlayerJoined(val username: String) : ConsoleEvent
    data class PlayerLeft(val username: String) : ConsoleEvent
    data class LagWarning(val msBehind: Double) : ConsoleEvent
    data class TpsSample(val tps: Double) : ConsoleEvent
    data class MsptSample(val mspt: Double) : ConsoleEvent
}

/**
 * Reassembles complete console lines across raw byte-chunk reads (such as PTY streams).
 */
class ConsoleLineBuffer {
    private val pending = StringBuilder()

    fun append(buffer: ByteArray, length: Int): List<String> {
        if (length <= 0) return emptyList()
        pending.append(String(buffer, 0, length, Charsets.UTF_8))
        val complete = mutableListOf<String>()
        var start = 0
        for (i in 0 until pending.length) {
            val ch = pending[i]
            if (ch == '\n' || ch == '\r') {
                if (i > start) {
                    complete.add(pending.substring(start, i))
                }
                start = i + 1
            }
        }
        if (start > 0) {
            pending.delete(0, start)
        }
        if (pending.length > MAX_PENDING_CHARS) {
            complete.add(pending.toString())
            pending.setLength(0)
        }
        return complete
    }

    fun flush(): List<String> {
        if (pending.isEmpty()) return emptyList()
        val tail = pending.toString()
        pending.setLength(0)
        return listOf(tail)
    }

    private companion object {
        const val MAX_PENDING_CHARS = 16 * 1024
    }
}

/**
 * Shared console log parser used by both Android and Desktop server process managers.
 */
object ServerConsoleEventParser {

    private val ANSI_CSI_REGEX = Regex("""\u001B\[[0-9;?]*[ -/]*[@-~]""")
    private val ANSI_OSC_REGEX = Regex("""\u001B\][^\u0007\u001B]*(?:\u0007|\u001B\\)""")
    private val MC_SECTION_COLOR_REGEX = Regex("""§[0-9a-fk-orx]""", RegexOption.IGNORE_CASE)

    private val LOG_PREFIX_REGEX = Regex(
        """^(?:(?:\d{4}-\d{2}-\d{2}\s+)?\d{2}:\d{2}:\d{2}(?:[.,:]\d+)?\s+)?(?:\[[^\]]+\]:?\s*)+"""
    )

    private val BDS_JOIN_REGEX = Regex("""Player connected:\s+([^,\r\n]+?)(?:,|$)""", RegexOption.IGNORE_CASE)
    private val BDS_LEAVE_REGEX = Regex("""Player disconnected:\s+([^,\r\n]+?)(?:,|$)""", RegexOption.IGNORE_CASE)

    private val VELOCITY_JOIN_REGEX = Regex(
        """\[connected player\]\s+([^\s(]+(?:\s+[^\s(]+)*?)\s+\([^)]*\)\s+has connected\b""",
        RegexOption.IGNORE_CASE
    )
    private val VELOCITY_LEAVE_REGEX = Regex(
        """\[connected player\]\s+([^\s(]+(?:\s+[^\s(]+)*?)\s+\([^)]*\)\s+has disconnected\b""",
        RegexOption.IGNORE_CASE
    )

    private val BUNGEECORD_JOIN_REGEX = Regex(
        """\[(?:/[^|\]]+\|)?([a-zA-Z0-9_.*+-]{1,32})\]\s+<->\s+InitialHandler\s+has connected\b""",
        RegexOption.IGNORE_CASE
    )
    private val BUNGEECORD_LEAVE_REGEX = Regex(
        """\[(?:/[^|\]]+\|)?([a-zA-Z0-9_.*+-]{1,32})\]\s+->\s+UpstreamBridge\s+has disconnected\b""",
        RegexOption.IGNORE_CASE
    )

    private val JAVA_JOIN_REGEX = Regex(
        """^([a-zA-Z0-9_.*+-](?:[a-zA-Z0-9_.*+\- ]{0,30}[a-zA-Z0-9_.*+-])?)(?:\s+\(formerly [^)]+\))?\s+joined the game\b""",
        RegexOption.IGNORE_CASE
    )
    private val JAVA_LOGGED_IN_REGEX = Regex(
        """^([a-zA-Z0-9_.*+-](?:[a-zA-Z0-9_.*+\- ]{0,30}[a-zA-Z0-9_.*+-])?)\[[^\]]+\]\s+logged in\b""",
        RegexOption.IGNORE_CASE
    )
    private val JAVA_LEAVE_REGEX = Regex(
        """^([a-zA-Z0-9_.*+-](?:[a-zA-Z0-9_.*+\- ]{0,30}[a-zA-Z0-9_.*+-])?)(?:\s+\([^)]+\))?\s+(?:left the game|lost connection|logged out)\b""",
        RegexOption.IGNORE_CASE
    )

    private val LAG_WARNING_REGEX = Regex(
        """Can't keep up!.*?Running\s+(\d+)ms\s+or\s+(\d+)\s+ticks behind""",
        RegexOption.IGNORE_CASE
    )
    private val PAPER_TPS_REGEX = Regex(
        """TPS from last [^:]+:\s*\*?([0-9.]+)""",
        RegexOption.IGNORE_CASE
    )
    private val TICK_MSPT_REGEX = Regex(
        """(?:Average tick time|The average tick time is):\s*([0-9.]+)\s*ms""",
        RegexOption.IGNORE_CASE
    )

    fun stripFormatting(rawLine: String): String {
        return rawLine
            .replace(ANSI_OSC_REGEX, "")
            .replace(ANSI_CSI_REGEX, "")
            .replace(MC_SECTION_COLOR_REGEX, "")
            .trim()
    }

    fun parseLine(rawLine: String): List<ConsoleEvent> {
        val line = stripFormatting(rawLine)
        if (line.isBlank()) return emptyList()

        val events = mutableListOf<ConsoleEvent>()

        if (isServerReadyLine(line)) {
            events.add(ConsoleEvent.ServerReady)
        }

        val joinedPlayer = extractJoinedPlayer(line)
        if (joinedPlayer != null) {
            events.add(ConsoleEvent.PlayerJoined(joinedPlayer))
        } else {
            val leftPlayer = extractLeftPlayer(line)
            if (leftPlayer != null) {
                events.add(ConsoleEvent.PlayerLeft(leftPlayer))
            }
        }

        if (line.contains("Can't keep up!", ignoreCase = true)) {
            val match = LAG_WARNING_REGEX.find(line)
            val msBehind = match?.groupValues?.get(1)?.toDoubleOrNull() ?: 1000.0
            events.add(ConsoleEvent.LagWarning(msBehind))
        }

        if (line.contains("TPS from last", ignoreCase = true)) {
            val match = PAPER_TPS_REGEX.find(line)
            match?.groupValues?.get(1)?.toDoubleOrNull()?.let { parsedTps ->
                events.add(ConsoleEvent.TpsSample(parsedTps.coerceIn(0.0, 20.0)))
            }
        }

        if (line.contains("average tick time", ignoreCase = true)) {
            val match = TICK_MSPT_REGEX.find(line)
            match?.groupValues?.get(1)?.toDoubleOrNull()?.let { parsedMspt ->
                events.add(ConsoleEvent.MsptSample(parsedMspt))
            }
        }

        if (isServerStoppingLine(line)) {
            events.add(ConsoleEvent.ServerStopping)
        }

        return events
    }

    private fun isServerReadyLine(line: String): Boolean {
        return line.contains("Done (") ||
            line.contains("For help, type \"help\"") ||
            line.contains("Time elapsed:") ||
            line.contains("Listening on /") ||
            line.contains("Server started.")
    }

    private fun isServerStoppingLine(line: String): Boolean {
        return line.contains("Stopping the server") ||
            line.contains("Stopping server") ||
            line.contains("Closing listener") ||
            line.contains("Thank you and goodbye") ||
            line.contains("Quit correctly") ||
            line.contains("Stopping other threads")
    }

    private fun extractJoinedPlayer(line: String): String? {
        BDS_JOIN_REGEX.find(line)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        VELOCITY_JOIN_REGEX.find(line)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        BUNGEECORD_JOIN_REGEX.find(line)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }

        val payload = line.replace(LOG_PREFIX_REGEX, "").trim()
        JAVA_JOIN_REGEX.find(payload)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        JAVA_LOGGED_IN_REGEX.find(payload)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return null
    }

    private fun extractLeftPlayer(line: String): String? {
        BDS_LEAVE_REGEX.find(line)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        VELOCITY_LEAVE_REGEX.find(line)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        BUNGEECORD_LEAVE_REGEX.find(line)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }

        val payload = line.replace(LOG_PREFIX_REGEX, "").trim()
        JAVA_LEAVE_REGEX.find(payload)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        return null
    }

    fun computeLagDropTps(currentTps: Double, msBehind: Double): Pair<Double, Double> {
        val dropTps = (20.0 * (1.0 - (msBehind / (msBehind + 1000.0)).coerceIn(0.0, 0.95))).coerceIn(1.0, 19.5)
        val nextTps = min(currentTps, dropTps)
        val nextMspt = (1000.0 / nextTps).coerceIn(50.0, 500.0)
        return nextTps to nextMspt
    }
}
