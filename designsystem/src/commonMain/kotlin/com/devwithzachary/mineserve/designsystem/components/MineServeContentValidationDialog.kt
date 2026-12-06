package com.devwithzachary.mineserve.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily

@Composable
fun MineServeContentValidationDialog(
    fileName: String,
    serverLabel: String,
    isError: Boolean,
    issues: List<String>,
    allowOverride: Boolean,
    onDismiss: () -> Unit,
    onConfirmOverride: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current

    MineServeDialog(
        onDismissRequest = onDismiss,
        title = if (isError) "Incompatible File Detected" else "Content Upload Warning",
        confirmLabel = if (allowOverride) "Upload Anyway" else "OK",
        dismissLabel = if (allowOverride) "Cancel" else null,
        icon = Icons.Rounded.Warning,
        isDestructive = isError,
        onConfirm = {
            if (allowOverride) onConfirmOverride() else onDismiss()
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                shape = ShapeDefaults.Small,
                color = colorScheme.surfaceContainer,
                border = null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = fileName,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = monoFont,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = "Target: $serverLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }

            issues.forEach { issue ->
                Text(
                    text = issue,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
