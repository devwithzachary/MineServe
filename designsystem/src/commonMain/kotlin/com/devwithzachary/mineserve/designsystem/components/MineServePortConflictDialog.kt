package com.devwithzachary.mineserve.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily

@Composable
fun MineServePortConflictDialog(
    serverName: String,
    currentPort: Int,
    protocolLabel: String,
    conflictMessage: String,
    suggestedPort: Int,
    onDismiss: () -> Unit,
    onChangePortAndStart: (Int) -> Unit,
    onStartAnyway: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current
    var portInput by remember(currentPort, suggestedPort) {
        mutableStateOf(suggestedPort.toString())
    }
    val parsedPort = portInput.trim().toIntOrNull()
    val isValidPort = parsedPort != null && parsedPort in 1..65535 && parsedPort != currentPort

    MineServeDialog(
        onDismissRequest = onDismiss,
        title = "Port $currentPort Already in Use",
        confirmLabel = "Change Port & Start",
        icon = Icons.Rounded.Warning,
        confirmEnabled = isValidPort,
        onConfirm = {
            if (parsedPort != null && parsedPort in 1..65535) {
                onChangePortAndStart(parsedPort)
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = conflictMessage.ifBlank {
                    "Cannot start '$serverName' cleanly because $protocolLabel port $currentPort is already in use."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )

            MineServeCompactTextField(
                value = portInput,
                onValueChange = { raw ->
                    portInput = raw.filter { it.isDigit() }.take(5)
                },
                label = "New $protocolLabel Port (1-65535)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = monoFont),
                isError = portInput.isNotEmpty() && !isValidPort,
                modifier = Modifier.fillMaxWidth()
            )
            if (parsedPort == currentPort) {
                Text(
                    text = "Pick a different port from $currentPort, or choose Start Anyway.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.error
                )
            } else if (portInput.isNotEmpty() && (parsedPort == null || parsedPort !in 1..65535)) {
                Text(
                    text = "Enter a valid port between 1 and 65535.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (parsedPort != suggestedPort) {
                    FilledTonalButton(
                        onClick = { portInput = suggestedPort.toString() },
                        shape = ShapeDefaults.Small
                    ) {
                        Text("Use $suggestedPort")
                    }
                } else {
                    Text(
                        text = "Suggested port $suggestedPort is free.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.primary
                    )
                }

                TextButton(onClick = onStartAnyway) {
                    Text("Start Anyway")
                }
            }
        }
    }
}
