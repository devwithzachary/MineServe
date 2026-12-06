package com.devwithzachary.mineserve.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import kotlin.random.Random

data class MineServeMacroUiItem(
    val id: String,
    val label: String,
    val command: String,
    val autoExecute: Boolean
)

private const val MACRO_ID_HEX_CHARS = "0123456789abcdef"

fun generateMacroId(random: Random = Random.Default): String = buildString(8) {
    repeat(8) {
        append(MACRO_ID_HEX_CHARS[random.nextInt(MACRO_ID_HEX_CHARS.length)])
    }
}

/**
 * Horizontally scrollable Material 3 quick-macro chip bar with a leading Customize trigger.
 */
@Composable
fun MineServeMacroBar(
    macros: List<MineServeMacroUiItem>,
    onMacroClick: (MineServeMacroUiItem) -> Unit,
    onCustomizeClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val colorScheme = MaterialTheme.colorScheme

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item {
            SuggestionChip(
                onClick = onCustomizeClick,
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
                onClick = { onMacroClick(macro) },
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
}

/**
 * Shared Material 3 dialog for adding, deleting, and resetting console quick macros.
 */
@Composable
fun MineServeMacroEditorDialog(
    macros: List<MineServeMacroUiItem>,
    onSave: (List<MineServeMacroUiItem>) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current
    var labelInput by remember { mutableStateOf("") }
    var commandInput by remember { mutableStateOf("") }
    var autoExecute by remember { mutableStateOf(true) }

    MineServeDialog(
        onDismissRequest = onDismiss,
        title = "Custom Console Macros",
        icon = Icons.Rounded.Tune,
        confirmLabel = "Done",
        dismissLabel = null,
        onConfirm = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quick shortcuts above the console",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onResetDefaults) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset Defaults")
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(macros, key = { it.id }) { macro ->
                    Surface(
                        shape = ShapeDefaults.Small,
                        color = colorScheme.surfaceContainer,
                        border = null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = macro.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${macro.command} (${if (macro.autoExecute) "auto-run" else "fill input"})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = monoFont,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { onSave(macros.filter { it.id != macro.id }) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Delete macro",
                                    tint = colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                shape = ShapeDefaults.Medium,
                color = colorScheme.surfaceContainer,
                border = null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Add Custom Macro",
                        style = MaterialTheme.typography.labelLarge,
                        color = colorScheme.primary
                    )
                    OutlinedTextField(
                        value = labelInput,
                        onValueChange = { labelInput = it },
                        label = { Text("Label (e.g. Day)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = commandInput,
                        onValueChange = { commandInput = it },
                        label = { Text("Command (e.g. /time set day)") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Run command immediately",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurface
                        )
                        Switch(
                            checked = autoExecute,
                            onCheckedChange = { autoExecute = it }
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            val cleanLabel = labelInput.trim()
                            val cleanCmd = commandInput.trimStart()
                            if (cleanLabel.isNotBlank() && cleanCmd.isNotBlank()) {
                                val next = macros + MineServeMacroUiItem(
                                    id = generateMacroId(),
                                    label = cleanLabel,
                                    command = cleanCmd,
                                    autoExecute = autoExecute
                                )
                                onSave(next)
                                labelInput = ""
                                commandInput = ""
                                autoExecute = true
                            }
                        },
                        enabled = labelInput.isNotBlank() && commandInput.isNotBlank(),
                        shape = ShapeDefaults.Small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Macro")
                    }
                }
            }
        }
    }
}
