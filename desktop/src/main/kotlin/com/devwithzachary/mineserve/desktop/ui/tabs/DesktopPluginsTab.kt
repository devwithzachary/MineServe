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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Switch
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.api.ModrinthProjectDetails
import com.devwithzachary.mineserve.designsystem.components.MineServeCard
import com.devwithzachary.mineserve.designsystem.components.MineServeCompactTextField
import com.devwithzachary.mineserve.designsystem.components.MineServeContentValidationDialog
import com.devwithzachary.mineserve.designsystem.components.MineServeDialog
import com.devwithzachary.mineserve.designsystem.components.MineServeEmptyState
import com.devwithzachary.mineserve.designsystem.components.MineServeTableContainer
import com.devwithzachary.mineserve.designsystem.components.MineServeTableMonoText
import com.devwithzachary.mineserve.designsystem.components.MineServeTableRow
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.desktop.ui.DesktopViewModel
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.PluginModEntry
import com.devwithzachary.mineserve.util.FileStorageUtils
import java.io.File
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopPluginsTab(
    viewModel: DesktopViewModel,
    server: MinecraftServer
) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current

    val installed by viewModel.installedPlugins.collectAsState()
    val results by viewModel.modrinthResults.collectAsState()
    val modrinthBusy by viewModel.modrinthBusy.collectAsState()
    val opBusy by viewModel.operationBusy.collectAsState()
    val opProgress by viewModel.operationProgress.collectAsState()
    val opStatus by viewModel.operationStatus.collectAsState()
    val pendingContentUpload by viewModel.pendingContentUpload.collectAsState()
    val scope = rememberCoroutineScope()

    var installedFilter by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<File?>(null) }
    var selectedProject by remember(server.id) { mutableStateOf<PluginModEntry?>(null) }
    var selectedDetails by remember(server.id) { mutableStateOf<ModrinthProjectDetails?>(null) }
    var loadingDetails by remember(server.id) { mutableStateOf(false) }

    LaunchedEffect(selectedProject?.id) {
        val proj = selectedProject
        if (proj == null) {
            selectedDetails = null
            loadingDetails = false
            return@LaunchedEffect
        }
        selectedDetails = null
        loadingDetails = true
        selectedDetails = viewModel.fetchModrinthProjectDetails(proj.id)
        loadingDetails = false
    }

    val isModServer = server.type.supportsMods && !server.type.supportsPlugins
    val label = if (isModServer) "Mods" else "Plugins"

    if (!server.type.supportsPlugins && !server.type.supportsMods) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            MineServeEmptyState(
                icon = Icons.Rounded.Extension,
                title = "$label Not Supported",
                supportingText = "${server.type.displayName} does not load external plugins or mods."
            )
        }
        return
    }

    selectedProject?.let { proj ->
        DesktopModrinthDetailsDialog(
            item = proj,
            details = selectedDetails,
            isLoading = loadingDetails,
            isInstalling = modrinthBusy,
            onInstall = { viewModel.installModrinthProject(proj.id) },
            onOpenUrl = { url -> viewModel.openUrlInBrowser(url) },
            onDismiss = {
                selectedProject = null
                selectedDetails = null
            }
        )
    }

    pendingContentUpload?.takeIf { it.serverId == server.id }?.let { pending ->
        MineServeContentValidationDialog(
            fileName = pending.validation.fileName,
            serverLabel = pending.serverLabel,
            isError = pending.validation.hasBlockingError,
            issues = pending.validation.issues.map { "${it.title}: ${it.message}" },
            allowOverride = pending.validation.allowOverride,
            onDismiss = { viewModel.dismissPendingContentUpload() },
            onConfirmOverride = { viewModel.confirmPendingContentUpload() }
        )
    }

    pendingDelete?.let { file ->
        MineServeDialog(
            onDismissRequest = { pendingDelete = null },
            title = "Remove ${file.name.removeSuffix(".disabled")}?",
            confirmLabel = "Delete",
            isDestructive = true,
            icon = Icons.Rounded.Delete,
            onConfirm = {
                viewModel.deletePlugin(file)
                pendingDelete = null
            }
        ) {
            Text(
                text = "This permanently deletes ${file.name} from the server.",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }
    }

    val filteredInstalled = remember(installed, installedFilter) {
        val q = installedFilter.trim()
        if (q.isEmpty()) installed else installed.filter { it.name.contains(q, ignoreCase = true) }
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Left: Installed Plugins / Mods
        MineServeCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Installed $label (${installed.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                val jar = pickDesktopFileAsync(
                                    title = "Select $label .jar",
                                    allowedExtensions = listOf(".jar", ".zip"),
                                    enforceExtension = false
                                )
                                if (jar != null) {
                                    viewModel.requestImportPluginOrModFile(server, jar)
                                }
                            }
                        },
                        shape = ShapeDefaults.Small,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Import .jar", style = MaterialTheme.typography.labelMedium)
                    }
                    if (server.type.supportsMods) {
                        Button(
                            onClick = {
                                scope.launch {
                                    val mrpack = pickDesktopFileAsync(
                                        title = "Select Modrinth .mrpack Modpack",
                                        allowedExtensions = listOf(".mrpack"),
                                        enforceExtension = false
                                    )
                                    if (mrpack != null) {
                                        viewModel.requestImportMrpackFile(mrpack)
                                    }
                                }
                            },
                            enabled = !opBusy,
                            shape = ShapeDefaults.Small,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Import .mrpack", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            MineServeCompactTextField(
                value = installedFilter,
                onValueChange = { installedFilter = it },
                placeholder = "Filter installed $label...",
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.fillMaxWidth()
            )

            if (opBusy) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(opStatus, style = MaterialTheme.typography.labelMedium, color = colorScheme.primary)
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { (opProgress / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    color = colorScheme.primary,
                    trackColor = colorScheme.surfaceContainerHighest,
                    strokeCap = StrokeCap.Round
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (filteredInstalled.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    MineServeEmptyState(
                        icon = Icons.Rounded.Extension,
                        title = if (installed.isEmpty()) "No $label Installed" else "No Matches",
                        supportingText = if (installed.isEmpty()) {
                            "Import a local .jar or install from Modrinth on the right."
                        } else {
                            "Try clearing the filter text."
                        },
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
                    )
                }
            } else {
                MineServeTableContainer(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(filteredInstalled, key = { it.name }) { file ->
                            val enabled = !file.name.endsWith(".disabled")
                            MineServeTableRow(
                                showDivider = file != filteredInstalled.last(),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.name.removeSuffix(".disabled"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (enabled) colorScheme.onSurface else colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    MineServeTableMonoText(
                                        text = "${FileStorageUtils.formatBytes(file.length())} - ${if (enabled) "Enabled" else "Disabled"}",
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Switch(
                                        checked = enabled,
                                        onCheckedChange = { viewModel.togglePlugin(file) }
                                    )
                                    IconButton(
                                        onClick = { pendingDelete = file },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = "Delete $label",
                                            tint = colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Right: Modrinth Marketplace Browser
        MineServeCard(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Modrinth Marketplace (${server.type.displayName} ${server.version})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MineServeCompactTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = "Search Modrinth plugins & mods...",
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier
                        .weight(1f)
                        .onPreviewKeyEvent { event ->
                            if ((event.key == Key.Enter || event.key == Key.NumPadEnter) &&
                                event.type == KeyEventType.KeyDown &&
                                !modrinthBusy
                            ) {
                                viewModel.searchModrinth(query)
                                true
                            } else {
                                false
                            }
                        }
                )
                Button(
                    onClick = { viewModel.searchModrinth(query) },
                    enabled = !modrinthBusy,
                    shape = ShapeDefaults.Medium,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier.height(40.dp)
                ) {
                    Text(if (modrinthBusy) "Searching..." else "Search")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (results.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    contentAlignment = Alignment.Center
                ) {
                    MineServeEmptyState(
                        icon = Icons.Rounded.Search,
                        title = "Search Modrinth",
                        supportingText = "Enter a plugin or mod name above to browse compatible versions for ${server.type.displayName} ${server.version}.",
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(results, key = { it.id }) { item ->
                        MineServeCard(
                            onClick = { selectedProject = item },
                            containerColor = colorScheme.surfaceContainerHigh,
                            shape = ShapeDefaults.Medium,
                            contentPadding = PaddingValues(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colorScheme.onSurface
                                    )
                                    Text(
                                        text = item.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        AssistChip(
                                            onClick = {},
                                            label = {
                                                Text(
                                                    text = server.type.displayName,
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            colors = AssistChipDefaults.assistChipColors(
                                                containerColor = colorScheme.surfaceContainer,
                                                labelColor = colorScheme.onSurfaceVariant
                                            ),
                                            border = null,
                                            modifier = Modifier.height(26.dp)
                                        )
                                        item.categories.take(2).forEach { cat ->
                                            AssistChip(
                                                onClick = {},
                                                label = {
                                                    Text(
                                                        text = cat,
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                },
                                                colors = AssistChipDefaults.assistChipColors(
                                                    containerColor = colorScheme.surfaceContainer,
                                                    labelColor = colorScheme.onSurfaceVariant
                                                ),
                                                border = null,
                                                modifier = Modifier.height(26.dp)
                                            )
                                        }
                                        if (item.downloads > 0) {
                                            AssistChip(
                                                onClick = {},
                                                label = {
                                                    Text(
                                                        text = "${item.downloads} dl",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont)
                                                    )
                                                },
                                                colors = AssistChipDefaults.assistChipColors(
                                                    containerColor = colorScheme.surfaceContainer,
                                                    labelColor = colorScheme.tertiary
                                                ),
                                                border = null,
                                                modifier = Modifier.height(26.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                FilledTonalButton(
                                    onClick = { viewModel.installModrinthProject(item.id) },
                                    enabled = !modrinthBusy,
                                    shape = ShapeDefaults.Small,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = colorScheme.primaryContainer,
                                        contentColor = colorScheme.onPrimaryContainer
                                    )
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Install", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

