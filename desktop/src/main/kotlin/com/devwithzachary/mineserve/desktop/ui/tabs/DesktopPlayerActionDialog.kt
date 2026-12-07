package com.devwithzachary.mineserve.desktop.ui.tabs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.designsystem.components.MineServeCompactTextField
import com.devwithzachary.mineserve.designsystem.components.MineServeDialog
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily

private enum class DesktopPlayerActionTab(val label: String) {
    GAMEMODE("Gamemode"),
    TELEPORT("Teleport"),
    GIVE("Give Item"),
    MODERATION("Kick / Ban")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopPlayerActionDialog(
    playerName: String,
    onlinePlayers: List<String>,
    onDismiss: () -> Unit,
    onSendCommand: (String) -> Unit,
    onBanWithReason: (String, String) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    var selectedTab by remember { mutableStateOf(DesktopPlayerActionTab.GAMEMODE) }
    var tpTarget by remember(playerName) { mutableStateOf("") }
    var tpX by remember(playerName) { mutableStateOf("0") }
    var tpY by remember(playerName) { mutableStateOf("64") }
    var tpZ by remember(playerName) { mutableStateOf("0") }
    var itemInput by remember(playerName) { mutableStateOf("minecraft:diamond") }
    var amountInput by remember(playerName) { mutableStateOf("16") }
    var modReason by remember(playerName) { mutableStateOf("") }

    val otherPlayers = remember(onlinePlayers, playerName) {
        onlinePlayers.filter { !it.equals(playerName, ignoreCase = true) }
    }

    MineServeDialog(
        onDismissRequest = onDismiss,
        title = "Manage $playerName",
        confirmLabel = "Done",
        onConfirm = onDismiss,
        dismissLabel = null
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DesktopPlayerActionTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        label = { Text(tab.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colorScheme.secondaryContainer,
                            selectedLabelColor = colorScheme.onSecondaryContainer
                        ),
                        border = null
                    )
                }
            }

            when (selectedTab) {
                DesktopPlayerActionTab.GAMEMODE -> {
                    Text("Set Gamemode", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            "Survival" to "survival",
                            "Creative" to "creative",
                            "Adventure" to "adventure",
                            "Spectator" to "spectator"
                        ).forEach { (label, mode) ->
                            FilledTonalButton(
                                onClick = { onSendCommand("gamemode $mode $playerName") },
                                shape = ShapeDefaults.Small
                            ) {
                                Text(label)
                            }
                        }
                    }
                }
                DesktopPlayerActionTab.TELEPORT -> {
                    if (otherPlayers.isNotEmpty()) {
                        Text("Teleport to Player", style = MaterialTheme.typography.labelLarge)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            otherPlayers.forEach { other ->
                                FilledTonalButton(
                                    onClick = { onSendCommand("tp $playerName $other") },
                                    shape = ShapeDefaults.Small
                                ) {
                                    Text(other)
                                }
                            }
                        }
                    }
                    val monoFont = LocalMineServeMonoFontFamily.current
                    MineServeCompactTextField(
                        value = tpTarget,
                        onValueChange = { tpTarget = it },
                        label = "Target Player (optional)",
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MineServeCompactTextField(
                            value = tpX,
                            onValueChange = { tpX = it },
                            label = "X",
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.weight(1f)
                        )
                        MineServeCompactTextField(
                            value = tpY,
                            onValueChange = { tpY = it },
                            label = "Y",
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.weight(1f)
                        )
                        MineServeCompactTextField(
                            value = tpZ,
                            onValueChange = { tpZ = it },
                            label = "Z",
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            val cleanTarget = tpTarget.trim()
                            val dest = if (cleanTarget.isNotEmpty()) cleanTarget else "${tpX.trim()} ${tpY.trim()} ${tpZ.trim()}"
                            if (dest.isNotBlank()) onSendCommand("tp $playerName $dest")
                        },
                        shape = ShapeDefaults.Small
                    ) {
                        Text("Teleport")
                    }
                }
                DesktopPlayerActionTab.GIVE -> {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "Diamond" to "minecraft:diamond",
                            "Iron" to "minecraft:iron_ingot",
                            "Steak" to "minecraft:cooked_beef",
                            "Golden Apple" to "minecraft:golden_apple",
                            "Torch" to "minecraft:torch",
                            "Ender Pearl" to "minecraft:ender_pearl"
                        ).forEach { (label, id) ->
                            FilterChip(
                                selected = itemInput == id,
                                onClick = { itemInput = id },
                                label = { Text(label) },
                                border = null
                            )
                        }
                    }
                    val monoFont = LocalMineServeMonoFontFamily.current
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MineServeCompactTextField(
                            value = itemInput,
                            onValueChange = { itemInput = it },
                            label = "Item ID",
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.weight(1f)
                        )
                        MineServeCompactTextField(
                            value = amountInput,
                            onValueChange = { amountInput = it.filter { ch -> ch.isDigit() } },
                            label = "Qty",
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.width(88.dp)
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            val item = itemInput.trim()
                            val qty = (amountInput.toIntOrNull() ?: 1).coerceIn(1, 640)
                            if (item.isNotEmpty()) onSendCommand("give $playerName $item $qty")
                        },
                        shape = ShapeDefaults.Small
                    ) {
                        Text("Give Item")
                    }
                }
                DesktopPlayerActionTab.MODERATION -> {
                    MineServeCompactTextField(
                        value = modReason,
                        onValueChange = { modReason = it },
                        label = "Reason (optional)",
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Griefing", "Cheating / Hacking", "Spam / Harassment").forEach { preset ->
                            FilterChip(
                                selected = modReason == preset,
                                onClick = { modReason = preset },
                                label = { Text(preset) },
                                border = null
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                val r = modReason.trim().ifBlank { "Kicked by an operator." }
                                onSendCommand("kick $playerName $r")
                                onDismiss()
                            },
                            shape = ShapeDefaults.Small
                        ) {
                            Text("Kick Player")
                        }
                        FilledTonalButton(
                            onClick = {
                                val r = modReason.trim().ifBlank { "Banned by an operator." }
                                onBanWithReason(playerName, r)
                                onDismiss()
                            },
                            shape = ShapeDefaults.Small,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.errorContainer,
                                contentColor = colorScheme.onErrorContainer
                            )
                        ) {
                            Text("Ban Player")
                        }
                    }
                }
            }
        }
    }
}
