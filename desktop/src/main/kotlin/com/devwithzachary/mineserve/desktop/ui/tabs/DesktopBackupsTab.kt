package com.devwithzachary.mineserve.desktop.ui.tabs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.backup.cloud.CloudProviderType
import com.devwithzachary.mineserve.designsystem.components.MineServeCard
import com.devwithzachary.mineserve.designsystem.components.MineServeDialog
import com.devwithzachary.mineserve.designsystem.components.MineServeEmptyState
import com.devwithzachary.mineserve.designsystem.components.MineServePreferenceRow
import com.devwithzachary.mineserve.designsystem.components.MineServeSettingsGroup
import com.devwithzachary.mineserve.designsystem.components.MineServeTableContainer
import com.devwithzachary.mineserve.designsystem.components.MineServeTableMonoText
import com.devwithzachary.mineserve.designsystem.components.MineServeTableRow
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.desktop.ui.DesktopModal
import com.devwithzachary.mineserve.desktop.ui.DesktopViewModel
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.util.FileStorageUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopBackupsTab(
    viewModel: DesktopViewModel,
    server: MinecraftServer
) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current
    val localBackups by viewModel.localBackups.collectAsState()
    val cloudBackups by viewModel.cloudBackups.collectAsState()
    val cloudVersion by viewModel.cloudManager.statusVersion.collectAsState()
    val cloudLinked = remember(cloudVersion) { viewModel.cloudManager.isLinked }
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US) }
    val backupsDir = remember(server.id) { viewModel.serverRepository.getBackupsDirectory(server.id) }
    val scope = rememberCoroutineScope()

    var pendingRestore by remember { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    var pendingCloudRestore by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingCloudDelete by remember { mutableStateOf<Pair<String, String>?>(null) }

    var cloudSyncEnabled by remember(server.id) { mutableStateOf(server.cloudBackupConfig.enabled) }
    var cloudProvider by remember(server.id) { mutableStateOf(server.cloudBackupConfig.provider) }
    var webDavUrl by remember(server.id) { mutableStateOf(server.cloudBackupConfig.webDavUrl) }
    var webDavUser by remember(server.id) { mutableStateOf(server.cloudBackupConfig.webDavUsername) }
    var webDavPass by remember(server.id) { mutableStateOf(server.cloudBackupConfig.webDavPassword) }
    var webDavRemotePath by remember(server.id) { mutableStateOf(server.cloudBackupConfig.webDavRemotePath) }

    LaunchedEffect(server.id, cloudVersion) {
        viewModel.refreshCloudBackups()
    }

    pendingRestore?.let { fileName ->
        MineServeDialog(
            onDismissRequest = { pendingRestore = null },
            title = "Restore Backup?",
            confirmLabel = "Restore",
            icon = Icons.Rounded.Restore,
            onConfirm = {
                viewModel.restoreBackup(fileName)
                pendingRestore = null
            }
        ) {
            Text(
                text = "Restoring $fileName overwrites matching world and server files. Make sure the server is stopped first.",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }
    }

    pendingDelete?.let { fileName ->
        MineServeDialog(
            onDismissRequest = { pendingDelete = null },
            title = "Delete Backup?",
            confirmLabel = "Delete",
            isDestructive = true,
            icon = Icons.Rounded.Delete,
            onConfirm = {
                viewModel.deleteBackup(fileName)
                pendingDelete = null
            }
        ) {
            Text(
                text = "Permanently delete local snapshot $fileName?",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }
    }

    pendingCloudRestore?.let { (backupId, fileName) ->
        MineServeDialog(
            onDismissRequest = { pendingCloudRestore = null },
            title = "Restore Cloud Snapshot?",
            confirmLabel = "Download & Restore",
            icon = Icons.Rounded.Restore,
            onConfirm = {
                viewModel.restoreCloudBackup(backupId, fileName)
                pendingCloudRestore = null
            }
        ) {
            Text(
                text = "Download $fileName from MineServe Cloud and overwrite matching world and server files? Make sure the server is stopped first.",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }
    }

    pendingCloudDelete?.let { (backupId, fileName) ->
        MineServeDialog(
            onDismissRequest = { pendingCloudDelete = null },
            title = "Delete Cloud Snapshot?",
            confirmLabel = "Delete",
            isDestructive = true,
            icon = Icons.Rounded.Delete,
            onConfirm = {
                viewModel.deleteCloudBackup(backupId, fileName)
                pendingCloudDelete = null
            }
        ) {
            Text(
                text = "Permanently delete $fileName from MineServe Cloud storage?",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Left: Local Snapshots
        MineServeCard(
            modifier = Modifier
                .weight(1.25f)
                .fillMaxHeight()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Local Snapshots (${localBackups.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(
                        onClick = { viewModel.createBackup(worldOnly = true) },
                        shape = ShapeDefaults.Medium
                    ) {
                        Icon(Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("World Backup")
                    }
                    FilledTonalButton(
                        onClick = { viewModel.createBackup(worldOnly = false) },
                        shape = ShapeDefaults.Medium
                    ) {
                        Text("Full Backup")
                    }
                    IconButton(onClick = {
                        backupsDir.mkdirs()
                        viewModel.openInFileManager(backupsDir)
                    }) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = "Open Backups Folder",
                            tint = colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (localBackups.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    MineServeEmptyState(
                        icon = Icons.Rounded.Archive,
                        title = "No Local Backups",
                        supportingText = "Create a World Backup or Full Server snapshot above."
                    )
                }
            } else {
                MineServeTableContainer(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(localBackups, key = { it.fileName }) { b ->
                            MineServeTableRow(
                                showDivider = b != localBackups.last(),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Archive,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = b.fileName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = monoFont),
                                        fontWeight = FontWeight.Medium,
                                        color = colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    MineServeTableMonoText(
                                        text = "${if (b.isWorldOnly) "World" else "Full"} - ${FileStorageUtils.formatBytes(b.sizeBytes)} - ${dateFormat.format(Date(b.timestamp))}",
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (cloudLinked) {
                                        FilledTonalButton(
                                            onClick = { viewModel.uploadBackupToCloud(b.fileName) },
                                            shape = ShapeDefaults.Small,
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = colorScheme.tertiaryContainer,
                                                contentColor = colorScheme.onTertiaryContainer
                                            ),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Cloud", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    FilledTonalButton(
                                        onClick = { pendingRestore = b.fileName },
                                        shape = ShapeDefaults.Small,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier.height(30.dp)
                                    ) {
                                        Text("Restore", style = MaterialTheme.typography.labelSmall)
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                val dest = pickDesktopSaveFileAsync("Export Backup .zip", b.fileName, ".zip")
                                                if (dest != null) {
                                                    viewModel.exportBackup(b.fileName, dest)
                                                }
                                            }
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Download,
                                            contentDescription = "Export backup .zip",
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { pendingDelete = b.fileName },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = "Delete backup",
                                            tint = colorScheme.error,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Right: Cloud Quota, Off-Device Snapshots & WebDAV Sync Config
        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            MineServeCard(modifier = Modifier.fillMaxWidth()) {
                val cloudJson = remember(cloudVersion, cloudBackups) {
                    viewModel.cloudManager.toStatusJson()
                }
                val tier = cloudJson.optString("tier", "FREE").uppercase(Locale.US)
                val usedBytes = cloudJson.optLong("storageUsedBytes", 0L)
                val quotaBytes = when (tier) {
                    "PRO" -> 50L * 1024L * 1024L * 1024L
                    "PLUS" -> 10L * 1024L * 1024L * 1024L
                    else -> 0L
                }
                val quotaProgress = if (quotaBytes > 0L) (usedBytes.toFloat() / quotaBytes.toFloat()).coerceIn(0f, 1f) else 0f

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cloud,
                            contentDescription = null,
                            tint = colorScheme.tertiary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "MineServe Cloud Snapshots",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            if (cloudLinked) viewModel.refreshCloudBackups()
                            else viewModel.openModal(DesktopModal.CLOUD)
                        },
                        shape = ShapeDefaults.Small,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colorScheme.tertiaryContainer,
                            contentColor = colorScheme.onTertiaryContainer
                        )
                    ) {
                        Text(
                            text = if (cloudLinked) "Refresh" else "Sign In / Plans",
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (!cloudLinked) {
                    Text(
                        text = "Store encrypted off-device backups in Cloudflare R2 (10 GB on Plus, 50 GB on Pro). Link your MineServe Cloud account to upload and restore snapshots.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                } else {
                    if (quotaBytes > 0L) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Cloud Storage ($tier)",
                                style = MaterialTheme.typography.labelMedium,
                                color = colorScheme.onSurfaceVariant
                            )
                            MineServeTableMonoText(
                                text = "${FileStorageUtils.formatBytes(usedBytes)} / ${FileStorageUtils.formatBytes(quotaBytes)}",
                                color = colorScheme.tertiary
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { quotaProgress },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = colorScheme.tertiary,
                            trackColor = colorScheme.surfaceContainerHighest,
                            strokeCap = StrokeCap.Round
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    if (cloudBackups.isEmpty()) {
                        Text(
                            text = "No cloud snapshots uploaded for this server yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    } else {
                        MineServeTableContainer(modifier = Modifier.fillMaxWidth()) {
                            cloudBackups.forEachIndexed { idx, item ->
                                val id = item.optString("backupId", item.optString("id", ""))
                                val name = item.optString("fileName", id)
                                val size = item.optLong("sizeBytes", 0L)
                                MineServeTableRow(
                                    showDivider = idx < cloudBackups.lastIndex,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = monoFont),
                                            color = colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        MineServeTableMonoText(
                                            text = FileStorageUtils.formatBytes(size),
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        FilledTonalButton(
                                            onClick = { pendingCloudRestore = id to name },
                                            shape = ShapeDefaults.Small,
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            modifier = Modifier.height(30.dp)
                                        ) {
                                            Text("Restore", style = MaterialTheme.typography.labelSmall)
                                        }
                                        IconButton(
                                            onClick = {
                                                scope.launch {
                                                    val dest = pickDesktopSaveFileAsync("Save Cloud Backup .zip", name, ".zip")
                                                    if (dest != null) {
                                                        viewModel.downloadCloudBackupToFile(id, name, dest)
                                                    }
                                                }
                                            },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Download,
                                                contentDescription = "Download cloud backup",
                                                tint = colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { pendingCloudDelete = id to name },
                                            modifier = Modifier.size(30.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Delete,
                                                contentDescription = "Delete cloud backup",
                                                tint = colorScheme.error,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            MineServeSettingsGroup(title = "Encrypted Off-Device Sync") {
                MineServePreferenceRow(
                    title = "Auto-Sync Backups",
                    subtitle = "Upload new local backups automatically using ${cloudProvider.displayName}",
                    checked = cloudSyncEnabled,
                    onCheckedChange = { cloudSyncEnabled = it },
                    icon = Icons.Rounded.CloudUpload
                )
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CloudProviderType.entries.filter { it != CloudProviderType.SAF_FOLDER }.forEach { provider ->
                            val selected = cloudProvider == provider
                            FilledTonalButton(
                                onClick = { cloudProvider = provider },
                                shape = ShapeDefaults.Small,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (selected) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh,
                                    contentColor = if (selected) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant
                                )
                            ) {
                                Text(
                                    text = provider.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    if (cloudProvider == CloudProviderType.WEBDAV) {
                        OutlinedTextField(
                            value = webDavUrl,
                            onValueChange = { webDavUrl = it },
                            label = { Text("WebDAV Endpoint URL") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = webDavUser,
                                onValueChange = { webDavUser = it },
                                label = { Text("Username") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = webDavPass,
                                onValueChange = { webDavPass = it },
                                label = { Text("Password") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = webDavRemotePath,
                            onValueChange = { webDavRemotePath = it },
                            label = { Text("Remote Folder Path") },
                            placeholder = { Text("/MineServe/Backups") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (cloudProvider == CloudProviderType.WEBDAV) {
                            FilledTonalButton(
                                onClick = {
                                    viewModel.testWebDavConnection(
                                        server.cloudBackupConfig.copy(
                                            enabled = cloudSyncEnabled,
                                            provider = cloudProvider,
                                            webDavUrl = webDavUrl.trim(),
                                            webDavUsername = webDavUser.trim(),
                                            webDavPassword = webDavPass,
                                            webDavRemotePath = webDavRemotePath.trim().ifBlank { "/MineServe/Backups" }
                                        )
                                    )
                                },
                                shape = ShapeDefaults.Medium
                            ) {
                                Text("Test Connection", maxLines = 1, softWrap = false)
                            }
                            FilledTonalButton(
                                onClick = {
                                    val updated = server.cloudBackupConfig.copy(
                                        enabled = cloudSyncEnabled,
                                        provider = cloudProvider,
                                        webDavUrl = webDavUrl.trim(),
                                        webDavUsername = webDavUser.trim(),
                                        webDavPassword = webDavPass,
                                        webDavRemotePath = webDavRemotePath.trim().ifBlank { "/MineServe/Backups" }
                                    )
                                    val nextSrv = server.copy(cloudBackupConfig = updated)
                                    viewModel.serverRepository.updateServer(nextSrv)
                                    viewModel.uploadLatestBackupToWebDav(nextSrv)
                                },
                                shape = ShapeDefaults.Medium
                            ) {
                                Text("Sync Latest", maxLines = 1, softWrap = false)
                            }
                        }
                        Button(
                            onClick = {
                                val next = server.cloudBackupConfig.copy(
                                    enabled = cloudSyncEnabled,
                                    provider = cloudProvider,
                                    webDavUrl = webDavUrl.trim(),
                                    webDavUsername = webDavUser.trim(),
                                    webDavPassword = webDavPass,
                                    webDavRemotePath = webDavRemotePath.trim().ifBlank { "/MineServe/Backups" }
                                )
                                viewModel.serverRepository.updateServer(server.copy(cloudBackupConfig = next))
                                viewModel.showToast("Saved cloud backup sync settings")
                            },
                            shape = ShapeDefaults.Medium
                        ) {
                            Text("Save Sync Settings", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
