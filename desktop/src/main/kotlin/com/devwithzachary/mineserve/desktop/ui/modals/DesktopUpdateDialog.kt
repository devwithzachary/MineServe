package com.devwithzachary.mineserve.desktop.ui.modals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.api.GitHubRelease
import com.devwithzachary.mineserve.designsystem.components.MineServeDialog
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily

@Composable
fun DesktopUpdateDialog(
    release: GitHubRelease,
    currentVersion: String,
    onDownload: (String) -> Unit,
    onSkipVersion: (String) -> Unit,
    onDisableAutoCheck: () -> Unit,
    onDismiss: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current

    MineServeDialog(
        onDismissRequest = onDismiss,
        title = "Update Available",
        icon = Icons.Rounded.SystemUpdateAlt,
        confirmLabel = "Open Release",
        dismissLabel = "Later",
        onConfirm = {
            onDownload(release.htmlUrl)
            onDismiss()
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "v$currentVersion -> ${release.tagName}",
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = monoFont),
                color = colorScheme.primary
            )
            if (release.name.isNotBlank()) {
                Text(
                    text = release.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface
                )
            }
            if (release.body.isNotBlank()) {
                Surface(
                    shape = ShapeDefaults.Medium,
                    color = colorScheme.surfaceContainer,
                    border = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                ) {
                    Text(
                        text = release.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = { onSkipVersion(release.tagName) }) {
                    Text("Skip This Version", color = colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = onDisableAutoCheck) {
                    Text("Disable Auto-Check", color = colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
