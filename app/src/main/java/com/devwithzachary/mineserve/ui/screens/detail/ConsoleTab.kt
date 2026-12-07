package com.devwithzachary.mineserve.ui.screens.detail

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.R
import com.devwithzachary.mineserve.designsystem.components.ConsoleTerminalPane
import com.devwithzachary.mineserve.designsystem.components.MineServeMacroBar
import com.devwithzachary.mineserve.designsystem.components.MineServeMacroEditorDialog
import com.devwithzachary.mineserve.designsystem.components.MineServeMacroUiItem
import com.devwithzachary.mineserve.engine.TerminalEmulator
import com.devwithzachary.mineserve.model.ConsoleMacro
import com.devwithzachary.mineserve.repository.ConsolePreferences
import com.devwithzachary.mineserve.util.MinecraftCommandRegistry

@Composable
fun ConsoleTab(
    emulator: TerminalEmulator,
    refreshTrigger: Long,
    onSendCommand: (String) -> Unit,
    @Suppress("UNUSED_PARAMETER") onResizeTerminal: (Int, Int) -> Unit,
    modifier: Modifier = Modifier,
    onlinePlayers: List<String> = emptyList()
) {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val uiPrefs = remember(context) {
        context.getSharedPreferences("mineserve_ui_prefs", Context.MODE_PRIVATE)
    }
    val keepScreenAwake = remember { uiPrefs.getBoolean("keep_screen_awake", true) }
    val view = LocalView.current
    DisposableEffect(view, keepScreenAwake) {
        val previousKeepScreenOn = view.keepScreenOn
        if (keepScreenAwake) {
            view.keepScreenOn = true
        }
        onDispose {
            view.keepScreenOn = previousKeepScreenOn
        }
    }

    val consolePrefs = remember { ConsolePreferences(context) }
    var macros by remember { mutableStateOf(consolePrefs.getMacros()) }
    var showMacroEditor by remember { mutableStateOf(false) }
    var commandText by remember { mutableStateOf("") }

    val logLines = remember(emulator, refreshTrigger) {
        emulator.getRecentLines(maxLines = 500)
    }
    val commandSuggestions = remember(commandText, onlinePlayers) {
        MinecraftCommandRegistry.getSuggestions(commandText, onlinePlayers)
    }

    if (showMacroEditor) {
        MineServeMacroEditorDialog(
            macros = macros.map { MineServeMacroUiItem(it.id, it.label, it.command, it.autoExecute) },
            onSave = { updated ->
                val domainMacros = updated.map { ConsoleMacro(it.id, it.label, it.command, it.autoExecute) }
                macros = domainMacros
                consolePrefs.saveMacros(domainMacros)
            },
            onResetDefaults = {
                macros = consolePrefs.resetMacrosToDefaults()
                showMacroEditor = false
            },
            onDismiss = { showMacroEditor = false }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colorScheme.surface)
            .imePadding()
    ) {
        ConsoleTerminalPane(
            lines = logLines,
            commandInput = commandText,
            onCommandInputChange = { commandText = it },
            onSendCommand = {
                val cmd = commandText.trim()
                if (cmd.isNotEmpty()) {
                    onSendCommand(cmd)
                    consolePrefs.addCommandToHistory(cmd)
                    commandText = ""
                }
            },
            commandPlaceholder = stringResource(R.string.console_input_placeholder),
            macroBarContent = {
                MineServeMacroBar(
                    macros = macros.map { MineServeMacroUiItem(it.id, it.label, it.command, it.autoExecute) },
                    onMacroClick = { clicked ->
                        val macro = macros.firstOrNull { it.id == clicked.id } ?: return@MineServeMacroBar
                        if (macro.autoExecute) {
                            onSendCommand(macro.command)
                            consolePrefs.addCommandToHistory(macro.command)
                        } else {
                            commandText = macro.command
                        }
                    },
                    onCustomizeClick = { showMacroEditor = true },
                    contentPadding = PaddingValues(horizontal = 4.dp)
                )
            },
            commandSuggestions = commandSuggestions,
            onCommandSuggestionClick = { suggestion ->
                commandText = MinecraftCommandRegistry.applySuggestion(commandText, suggestion)
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}
