package com.devwithzachary.mineserve.engine

import com.devwithzachary.mineserve.model.ServerStatus

object ConsoleOutputParser {

    fun parseBuffer(
        serverId: String,
        buffer: ByteArray,
        length: Int,
        session: ActiveServerSession,
        onPlayerJoined: (String) -> Unit = {},
        onPlayerLeft: (String) -> Unit = {},
        onUpdateStatus: (String, ServerStatus) -> Unit
    ) {
        val text = String(buffer, 0, length, Charsets.UTF_8)
        val lines = text.split("\n", "\r")
        parseLines(serverId, lines, session, onPlayerJoined, onPlayerLeft, onUpdateStatus)
    }

    fun parseLines(
        serverId: String,
        lines: List<String>,
        session: ActiveServerSession,
        onPlayerJoined: (String) -> Unit = {},
        onPlayerLeft: (String) -> Unit = {},
        onUpdateStatus: (String, ServerStatus) -> Unit
    ) {
        for (rawLine in lines) {
            for (event in ServerConsoleEventParser.parseLine(rawLine)) {
                when (event) {
                    is ConsoleEvent.ServerReady -> onUpdateStatus(serverId, ServerStatus.RUNNING)
                    is ConsoleEvent.ServerStopping -> onUpdateStatus(serverId, ServerStatus.STOPPING)
                    is ConsoleEvent.PlayerJoined -> {
                        val added = session.onlinePlayers.add(event.username)
                        session.idleStartTimeMillis = null
                        session.isAutoSleeping = false
                        if (added) onPlayerJoined(event.username)
                    }
                    is ConsoleEvent.PlayerLeft -> {
                        val removed = session.onlinePlayers.remove(event.username)
                        if (session.onlinePlayers.isEmpty()) {
                            session.idleStartTimeMillis = System.currentTimeMillis()
                        }
                        if (removed) onPlayerLeft(event.username)
                    }
                    is ConsoleEvent.LagWarning -> {
                        val now = System.currentTimeMillis()
                        session.totalLagWarnings++
                        session.lastLagWarningTime = now
                        session.lastTpsLogTime = now
                        val (nextTps, nextMspt) = ServerConsoleEventParser.computeLagDropTps(session.currentTps, event.msBehind)
                        session.currentTps = nextTps
                        session.currentMspt = nextMspt
                    }
                    is ConsoleEvent.TpsSample -> {
                        session.currentTps = event.tps
                        session.currentMspt = if (event.tps >= 19.95) 20.0 else (1000.0 / event.tps)
                        session.lastTpsLogTime = System.currentTimeMillis()
                    }
                    is ConsoleEvent.MsptSample -> {
                        session.currentMspt = event.mspt
                        session.currentTps = if (event.mspt <= 50.0) 20.0 else (1000.0 / event.mspt).coerceIn(0.0, 20.0)
                        session.lastTpsLogTime = System.currentTimeMillis()
                    }
                }
            }
        }
    }
}
