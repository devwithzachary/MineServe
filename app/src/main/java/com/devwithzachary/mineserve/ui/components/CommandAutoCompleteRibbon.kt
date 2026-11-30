package com.devwithzachary.mineserve.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.util.MinecraftCommandRegistry as SharedMinecraftCommandRegistry

object MinecraftCommandRegistry {
    val ROOT_COMMANDS: List<String> get() = SharedMinecraftCommandRegistry.ROOT_COMMANDS
    val SUBCOMMANDS: Map<String, List<String>> get() = SharedMinecraftCommandRegistry.SUBCOMMANDS

    fun getSuggestions(input: String, onlinePlayers: List<String> = emptyList()): List<String> =
        SharedMinecraftCommandRegistry.getSuggestions(input, onlinePlayers)

    fun applySuggestion(currentInput: String, suggestion: String): String =
        SharedMinecraftCommandRegistry.applySuggestion(currentInput, suggestion)
}

@Composable
fun CommandAutoCompleteRibbon(
    commandText: String,
    onSuggestionSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val suggestions = MinecraftCommandRegistry.getSuggestions(commandText)
    if (suggestions.isEmpty()) return

    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(colorScheme.surfaceContainerLow)
            .padding(vertical = 4.dp)
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(suggestions) { item ->
                SuggestionChip(
                    onClick = {
                        val updated = MinecraftCommandRegistry.applySuggestion(commandText, item)
                        onSuggestionSelected(updated)
                    },
                    label = {
                        Text(
                            text = item,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            color = colorScheme.primary
                        )
                    },
                    shape = ShapeDefaults.Small,
                    colors = SuggestionChipDefaults.suggestionChipColors(
                        containerColor = colorScheme.surfaceContainerHigh,
                        labelColor = colorScheme.primary
                    ),
                    border = null
                )
            }
        }
    }
}
