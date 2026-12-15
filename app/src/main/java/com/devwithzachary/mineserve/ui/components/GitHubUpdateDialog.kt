package com.devwithzachary.mineserve.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.api.GitHubRelease
import com.devwithzachary.mineserve.designsystem.components.MineServeUpdateDialog
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeColors

@Composable
fun GitHubUpdateDialog(
    release: GitHubRelease,
    currentVersion: String,
    onDismiss: () -> Unit,
    onDownload: (String) -> Unit,
    onDisableFuturePrompts: () -> Unit
) {
    val extended = LocalMineServeColors.current
    val hasApk = release.apkDownloadUrl != null

    MineServeUpdateDialog(
        latestTag = release.tagName,
        currentVersion = currentVersion,
        releaseName = release.name,
        releaseNotes = release.body,
        downloadLabel = if (hasApk) "Download APK from GitHub" else "Open Release on GitHub",
        downloadIcon = if (hasApk) Icons.Rounded.Download else Icons.AutoMirrored.Rounded.OpenInNew,
        onDownload = { onDownload(release.apkDownloadUrl ?: release.htmlUrl) },
        onDisableFuturePrompts = onDisableFuturePrompts,
        onDismiss = onDismiss,
        noticeContent = {
            Surface(
                shape = ShapeDefaults.Medium,
                color = extended.warningContainer,
                contentColor = extended.onWarningContainer,
                border = null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = extended.warning,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Migrating from Google Play Store?",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }

                    Text(
                        text = "Google Play and direct GitHub releases use different Android signing keys. Android will prevent updating in-place over the Play Store build.\n\n" +
                            "1. Back up your servers in Server Details -> Backups.\n" +
                            "2. Uninstall the Play Store version.\n" +
                            "3. Install the GitHub APK (future GitHub updates will install in place without uninstalling).",
                        style = MaterialTheme.typography.bodySmall
                    )

                    Text(
                        text = "F-Droid users receive updates directly through F-Droid.",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    )
}
