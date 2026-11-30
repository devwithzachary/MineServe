package com.devwithzachary.mineserve.desktop.ui.tabs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ClearAll
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.designsystem.components.ConsoleTerminalPane
import com.devwithzachary.mineserve.designsystem.components.MineServeCard
import com.devwithzachary.mineserve.desktop.ui.DesktopViewModel
import com.devwithzachary.mineserve.model.ConsoleMacro
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.QuickFixType
import com.devwithzachary.mineserve.model.ServerMetrics
import com.devwithzachary.mineserve.util.MinecraftCommandRegistry

@Composable
fun DesktopConsoleTab(
    viewModel: DesktopViewModel,
    server: MinecraftServer,
    metrics: ServerMetrics?
) {
    val colorScheme = MaterialTheme.colorScheme
    val refreshTriggers by viewModel.processManager.refreshTriggers.collectAsState()
    val crashReports by viewModel.processManager.crashReports.collectAsState()
    val crashReport = crashReports[server.id]
    val trigger = refreshTriggers[server.id] ?: 0L
    val lines = remember(server.id, trigger) {
        viewModel.processManager.getRecentConsoleLines(server.id, 2000)
    }
    var commandText by remember(server.id) { mutableStateOf("") }
    val commandHistory = remember(server.id) { mutableStateListOf<String>() }
    var historyIndex by remember(server.id) { mutableIntStateOf(-1) }
    var draftCommand by remember(server.id) { mutableStateOf("") }
    val onlinePlayers = metrics?.onlinePlayers ?: emptyList()
    val commandSuggestions = remember(commandText, onlinePlayers) {
        MinecraftCommandRegistry.getSuggestions(commandText, onlinePlayers)
    }

    val macros by viewModel.consoleMacros.collectAsState()
    var showMacroEditor by remember { mutableStateOf(false) }

    fun executeMacro(macro: ConsoleMacro) {
        if (macro.autoExecute) {
            viewModel.processManager.sendCommand(server.id, macro.command)
            viewModel.showToast("Sent: ${macro.command}")
        } else {
            commandText = macro.command
            historyIndex = -1
        }
    }

    if (showMacroEditor) {
        DesktopMacroEditorDialog(
            macros = macros,
            onSave = { viewModel.saveConsoleMacros(it) },
            onResetDefaults = { viewModel.resetConsoleMacros() },
            onDismiss = { showMacroEditor = false }
        )
    }

    fun submitCommand() {
        val cmd = commandText.trim()
        if (cmd.isNotEmpty()) {
            viewModel.processManager.sendCommand(server.id, cmd)
            if (commandHistory.firstOrNull() != cmd) {
                commandHistory.add(0, cmd)
                while (commandHistory.size > 50) {
                    commandHistory.removeAt(commandHistory.lastIndex)
                }
            }
            historyIndex = -1
            draftCommand = ""
            commandText = ""
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        val showSideInspector = maxWidth >= 1100.dp
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            MineServeCard(
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                if (crashReport != null) {
                    Surface(
                        color = colorScheme.errorContainer.copy(alpha = 0.7f),
                        shape = ShapeDefaults.Medium,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Crash Diagnosis: ${crashReport.title}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.onErrorContainer
                                )
                                TextButton(onClick = { viewModel.processManager.dismissCrashReport(server.id) }) {
                                    Text("Dismiss", color = colorScheme.onErrorContainer)
                                }
                            }
                            Text(
                                text = crashReport.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onErrorContainer
                            )
                            if (crashReport.suggestedFixes.isNotEmpty()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    crashReport.suggestedFixes.forEach { fix ->
                                        FilledTonalButton(
                                            onClick = {
                                                val dir = viewModel.serverRepository.getServerDirectory(server.id)
                                                when (fix.actionType) {
                                                    QuickFixType.ACCEPT_EULA -> {
                                                        java.io.File(dir, "eula.txt").writeText("eula=true\n")
                                                        viewModel.serverRepository.updateServer(server.copy(eulaAccepted = true))
                                                        viewModel.showToast("Accepted EULA in eula.txt")
                                                    }
                                                    QuickFixType.CHANGE_JAVA_VERSION -> {
                                                        val jVer = fix.payload.toIntOrNull() ?: 21
                                                        viewModel.serverRepository.updateServer(server.copy(javaVersion = jVer))
                                                        viewModel.showToast("Switched Java runtime to Java $jVer")
                                                    }
                                                    QuickFixType.INCREASE_RAM -> {
                                                        val nextRam = fix.payload.toIntOrNull() ?: (server.allocatedRamMb + 1024)
                                                        viewModel.serverRepository.updateServer(server.copy(allocatedRamMb = nextRam))
                                                        viewModel.showToast("Updated RAM allocation to ${nextRam} MB")
                                                    }
                                                    else -> viewModel.openServerSettings()
                                                }
                                                viewModel.processManager.dismissCrashReport(server.id)
                                            },
                                            shape = ShapeDefaults.Small
                                        ) {
                                            Text(fix.label)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Live Server Console (${lines.size} lines)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                viewModel.processManager.clearConsole(server.id)
                                viewModel.showToast("Console cleared")
                            },
                            shape = ShapeDefaults.Small,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.surfaceContainerHigh,
                                contentColor = colorScheme.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ClearAll,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Clear",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                if (lines.isEmpty()) {
                                    viewModel.showToast("Console is empty")
                                } else {
                                    viewModel.copyToClipboard(
                                        lines.joinToString("\n"),
                                        "Copied ${lines.size} console lines to clipboard"
                                    )
                                }
                            },
                            shape = ShapeDefaults.Small,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.surfaceContainerHigh,
                                contentColor = colorScheme.onSurface
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Copy Console Output",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                ConsoleTerminalPane(
                    lines = lines,
                    commandInput = commandText,
                    onCommandInputChange = {
                        commandText = it
                        historyIndex = -1
                    },
                    onSendCommand = { submitCommand() },
                    emptyPlaceholder = "[MineServe] Server console ready. Press Start to launch ${server.name}.",
                    commandPlaceholder = "Enter server command (e.g. say Hello, list, op Steve, save-all)...",
                    macroBarContent = {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                SuggestionChip(
                                    onClick = {
                                        viewModel.refreshConsoleMacros()
                                        showMacroEditor = true
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Tune,
                                            contentDescription = "Customize Macros",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = "Macros",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    shape = ShapeDefaults.Small,
                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                        containerColor = colorScheme.primaryContainer,
                                        labelColor = colorScheme.onPrimaryContainer,
                                        iconContentColor = colorScheme.onPrimaryContainer
                                    ),
                                    border = null
                                )
                            }
                            items(macros, key = { it.id }) { macro ->
                                SuggestionChip(
                                    onClick = { executeMacro(macro) },
                                    label = {
                                        Text(
                                            text = macro.label,
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    },
                                    shape = ShapeDefaults.Small,
                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                        containerColor = colorScheme.surfaceContainerHigh,
                                        labelColor = colorScheme.onSurface
                                    ),
                                    border = null
                                )
                            }
                        }
                    },
                    commandSuggestions = commandSuggestions,
                    onCommandSuggestionClick = { suggestion ->
                        commandText = MinecraftCommandRegistry.applySuggestion(commandText, suggestion)
                        historyIndex = -1
                    },
                    onHistoryUp = {
                        if (commandHistory.isNotEmpty()) {
                            if (historyIndex == -1) draftCommand = commandText
                            historyIndex = (historyIndex + 1).coerceAtMost(commandHistory.lastIndex)
                            commandText = commandHistory[historyIndex]
                        }
                    },
                    onHistoryDown = {
                        if (historyIndex >= 0) {
                            historyIndex -= 1
                            commandText = if (historyIndex >= 0) commandHistory[historyIndex] else draftCommand
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            }

            if (showSideInspector) {
                Column(
                    modifier = Modifier.width(320.dp).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    MineServeCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Quick Commands",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurface
                            )
                            TextButton(
                                onClick = {
                                    viewModel.refreshConsoleMacros()
                                    showMacroEditor = true
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("Customize", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val topMacros = macros.take(4)
                        if (topMacros.isEmpty()) {
                            Text(
                                text = "Add custom macros to pin shortcuts here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        } else {
                            topMacros.chunked(2).forEachIndexed { rowIdx, pair ->
                                if (rowIdx > 0) Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    pair.forEach { macro ->
                                        QuickCommandButton(macro.label, Modifier.weight(1f)) {
                                            executeMacro(macro)
                                        }
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    MineServeCard(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        val players = metrics?.onlinePlayers ?: emptyList()
                        Text(
                            text = "Online Players (${players.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (players.isEmpty()) {
                            Text(
                                text = "No players currently online.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                itemsIndexed(players) { _, player ->
                                    Surface(
                                        shape = ShapeDefaults.Medium,
                                        color = colorScheme.surfaceContainerHigh,
                                        contentColor = colorScheme.onSurface,
                                        border = null,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = player,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colorScheme.onSurface
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                QuickCommandButton("OP", Modifier) {
                                                    viewModel.processManager.sendCommand(server.id, "op $player")
                                                    viewModel.showToast("Sent: op $player")
                                                }
                                                QuickCommandButton("Kick", Modifier) {
                                                    viewModel.processManager.sendCommand(server.id, "kick $player")
                                                    viewModel.showToast("Sent: kick $player")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickCommandButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    FilledTonalButton(
        onClick = onClick,
        shape = ShapeDefaults.Small,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = colorScheme.surfaceContainerHigh,
            contentColor = colorScheme.onSurface
        ),
        modifier = modifier.height(32.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1
        )
    }
}

