package com.devwithzachary.mineserve.desktop.ui.tabs

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.api.MineServeHttpClient
import com.devwithzachary.mineserve.designsystem.components.MineServeCard
import com.devwithzachary.mineserve.designsystem.components.MineServeDialog
import com.devwithzachary.mineserve.designsystem.components.MineServeEmptyState
import com.devwithzachary.mineserve.designsystem.components.MineServePreferenceRow
import com.devwithzachary.mineserve.designsystem.components.MineServeSettingsGroup
import com.devwithzachary.mineserve.designsystem.components.MineServeTableContainer
import com.devwithzachary.mineserve.designsystem.components.MineServeTableMonoText
import com.devwithzachary.mineserve.designsystem.components.MineServeTableRow
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeColors
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.desktop.DesktopHostTelemetry
import com.devwithzachary.mineserve.desktop.ui.DesktopRegionFileEntry
import com.devwithzachary.mineserve.desktop.ui.DesktopViewModel
import com.devwithzachary.mineserve.model.DimensionType
import com.devwithzachary.mineserve.model.InhabitedTimeThreshold
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.util.FileStorageUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.awt.FileDialog
import java.awt.Frame
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopWorldTab(
    viewModel: DesktopViewModel,
    server: MinecraftServer
) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current

    val dims by viewModel.worldDimensions.collectAsState()
    val regions by viewModel.regionFiles.collectAsState()
    val initialProps = remember(server.id) { viewModel.serverRepository.loadServerProperties(server.id) }
    var difficulty by remember(server.id) { mutableStateOf(initialProps.difficulty) }
    var gamemode by remember(server.id) { mutableStateOf(initialProps.gamemode) }
    var allowNether by remember(server.id) { mutableStateOf(initialProps.allowNether) }
    var spawnMonsters by remember(server.id) { mutableStateOf(initialProps.spawnMonsters) }

    var pendingResetDim by remember { mutableStateOf<DimensionType?>(null) }
    var pendingPruneThreshold by remember { mutableStateOf<InhabitedTimeThreshold?>(null) }
    var pendingDeleteRegion by remember { mutableStateOf<DesktopRegionFileEntry?>(null) }

    pendingResetDim?.let { dim ->
        MineServeDialog(
            onDismissRequest = { pendingResetDim = null },
            title = "Reset ${dim.displayName}?",
            confirmLabel = "Reset Dimension",
            isDestructive = true,
            icon = Icons.Rounded.RestartAlt,
            onConfirm = {
                viewModel.resetDimension(dim)
                pendingResetDim = null
            }
        ) {
            Text(
                text = "This permanently deletes all ${dim.displayName} region data so it regenerates fresh on next start. Stop the server first.",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }
    }

    pendingPruneThreshold?.let { threshold ->
        MineServeDialog(
            onDismissRequest = { pendingPruneThreshold = null },
            title = "Prune Chunks (${threshold.label})?",
            confirmLabel = "Prune Chunks",
            isDestructive = true,
            icon = Icons.Rounded.CleaningServices,
            onConfirm = {
                viewModel.pruneChunks(threshold)
                pendingPruneThreshold = null
            }
        ) {
            Text(
                text = "Creates an automatic world backup, then removes Anvil chunks matching '${threshold.label}'. Stop the server before pruning.",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }
    }

    pendingDeleteRegion?.let { reg ->
        MineServeDialog(
            onDismissRequest = { pendingDeleteRegion = null },
            title = "Delete ${reg.fileName}?",
            confirmLabel = "Delete Region",
            isDestructive = true,
            icon = Icons.Rounded.Delete,
            onConfirm = {
                viewModel.deleteRegionFile(reg)
                pendingDeleteRegion = null
            }
        ) {
            Text(
                text = "Deletes ${reg.fileName} (${reg.dimension.displayName}, ~${reg.estimatedChunks} chunks). Those chunks will regenerate from the world seed.",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Row 1: Dimension Footprint Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            dims.forEach { d ->
                MineServeCard(modifier = Modifier.weight(1f)) {
                    Text(
                        text = d.dimension.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = FileStorageUtils.formatBytes(d.sizeBytes),
                        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = monoFont),
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.primary
                    )
                    MineServeTableMonoText(
                        text = "${d.regionCount} region files - ~${d.estimatedChunks} chunks",
                        color = colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    FilledTonalButton(
                        onClick = { pendingResetDim = d.dimension },
                        enabled = d.exists,
                        shape = ShapeDefaults.Medium,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer,
                            disabledContainerColor = colorScheme.surfaceContainerHighest,
                            disabledContentColor = colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset ${d.dimension.displayName}")
                    }
                }
            }
        }

        // Row 2: Seed & Gamerules + Import/Export + Chunk Pruner
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            MineServeCard(
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "World Seed & Gamerules",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colorScheme.onSurface,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Level Seed",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = initialProps.levelSeed.ifBlank { "(Random seed on first generation)" },
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = monoFont),
                            color = colorScheme.onSurface
                        )
                    }
                    if (initialProps.levelSeed.isNotBlank()) {
                        IconButton(
                            onClick = {
                                viewModel.copyToClipboard(initialProps.levelSeed, "Copied seed: ${initialProps.levelSeed}")
                            }
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Seed", tint = colorScheme.primary)
                        }
                    }
                }
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Difficulty", style = MaterialTheme.typography.labelMedium, color = colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("peaceful", "easy", "normal", "hard").forEach { d ->
                            FilterChip(
                                selected = difficulty == d,
                                onClick = { difficulty = d },
                                label = { Text(d.replaceFirstChar { it.uppercase(Locale.US) }) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colorScheme.secondaryContainer,
                                    selectedLabelColor = colorScheme.onSecondaryContainer,
                                    containerColor = colorScheme.surfaceContainerHigh,
                                    labelColor = colorScheme.onSurfaceVariant
                                ),
                                border = null
                            )
                        }
                    }
                    Text("Default Gamemode", style = MaterialTheme.typography.labelMedium, color = colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("survival", "creative", "adventure").forEach { gm ->
                            FilterChip(
                                selected = gamemode == gm,
                                onClick = { gamemode = gm },
                                label = { Text(gm.replaceFirstChar { it.uppercase(Locale.US) }) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colorScheme.secondaryContainer,
                                    selectedLabelColor = colorScheme.onSecondaryContainer,
                                    containerColor = colorScheme.surfaceContainerHigh,
                                    labelColor = colorScheme.onSurfaceVariant
                                ),
                                border = null
                            )
                        }
                    }
                }
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
                MineServePreferenceRow(
                    title = "Allow Nether",
                    checked = allowNether,
                    onCheckedChange = { allowNether = it }
                )
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
                MineServePreferenceRow(
                    title = "Spawn Monsters",
                    checked = spawnMonsters,
                    onCheckedChange = { spawnMonsters = it }
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = {
                            val fresh = viewModel.serverRepository.loadServerProperties(server.id)
                            viewModel.serverRepository.saveServerProperties(
                                server.id,
                                fresh.copy(
                                    difficulty = difficulty,
                                    gamemode = gamemode,
                                    allowNether = allowNether,
                                    spawnMonsters = spawnMonsters
                                )
                            )
                            viewModel.showToast("Saved world gamerules to server.properties")
                        },
                        shape = ShapeDefaults.Medium
                    ) {
                        Text("Save World Rules")
                    }
                }
            }

            MineServeSettingsGroup(title = "Chunk Pre-Generator") {
                val pregenStates by com.devwithzachary.mineserve.engine.WorldPregenManager.states.collectAsState()
                val statuses by viewModel.processManager.serverStatuses.collectAsState()
                val pregenState = pregenStates[server.id] ?: com.devwithzachary.mineserve.engine.PregenState()
                val isServerRunning = statuses[server.id] == com.devwithzachary.mineserve.model.ServerStatus.RUNNING
                var pregenDim by remember(server.id) { mutableStateOf(DimensionType.OVERWORLD) }
                var pregenRadius by remember(server.id) { mutableStateOf(500) }

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Pre-generate chunks in a radius around spawn to eliminate exploration lag. Uses Chunky if installed, or native /forceload batches.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    Text("Dimension", style = MaterialTheme.typography.labelMedium, color = colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DimensionType.entries.forEach { d ->
                            FilterChip(
                                selected = pregenDim == d,
                                onClick = { pregenDim = d },
                                enabled = !pregenState.isRunning,
                                label = { Text(d.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colorScheme.secondaryContainer,
                                    selectedLabelColor = colorScheme.onSecondaryContainer,
                                    containerColor = colorScheme.surfaceContainerHigh,
                                    labelColor = colorScheme.onSurfaceVariant
                                ),
                                border = null
                            )
                        }
                    }
                    Text("Radius", style = MaterialTheme.typography.labelMedium, color = colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(250, 500, 1000, 2000).forEach { r ->
                            FilterChip(
                                selected = pregenRadius == r,
                                onClick = { pregenRadius = r },
                                enabled = !pregenState.isRunning,
                                label = { Text("${r}m") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colorScheme.secondaryContainer,
                                    selectedLabelColor = colorScheme.onSecondaryContainer,
                                    containerColor = colorScheme.surfaceContainerHigh,
                                    labelColor = colorScheme.onSurfaceVariant
                                ),
                                border = null
                            )
                        }
                    }
                    if (pregenState.isRunning || pregenState.percent > 0) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                progress = { (pregenState.percent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "${pregenState.statusMessage} (${pregenState.percent}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        if (pregenState.isRunning) {
                            FilledTonalButton(
                                onClick = {
                                    com.devwithzachary.mineserve.engine.WorldPregenManager.stopPregen(server.id) { cmd ->
                                        viewModel.processManager.sendCommand(server.id, cmd)
                                    }
                                    viewModel.showToast("Stopped chunk pre-generation")
                                },
                                shape = ShapeDefaults.Medium,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colorScheme.errorContainer,
                                    contentColor = colorScheme.onErrorContainer
                                )
                            ) {
                                Text("Stop Pre-Gen")
                            }
                        } else {
                            Button(
                                onClick = {
                                    val dir = viewModel.serverRepository.getServerDirectory(server.id)
                                    com.devwithzachary.mineserve.engine.WorldPregenManager.startPregen(
                                        serverId = server.id,
                                        serverDir = dir,
                                        dimension = pregenDim,
                                        centerX = 0,
                                        centerZ = 0,
                                        radiusBlocks = pregenRadius
                                    ) { cmd -> viewModel.processManager.sendCommand(server.id, cmd) }
                                    viewModel.showToast("Started ${pregenDim.displayName} pre-gen (${pregenRadius}m)")
                                },
                                enabled = isServerRunning,
                                shape = ShapeDefaults.Medium
                            ) {
                                Text(if (isServerRunning) "Start Pre-Gen" else "Start Server First")
                            }
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1.1f),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                MineServeCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "World Import & Export (.zip / .mcworld)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Import an existing Minecraft world archive (automatically backs up current world first) or export your world to a .zip file. Stop the server first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val dialog = FileDialog(null as Frame?, "Select World .zip or .mcworld Archive", FileDialog.LOAD)
                                dialog.isVisible = true
                                if (dialog.directory != null && dialog.file != null) {
                                    val f = File(dialog.directory, dialog.file)
                                    if (f.exists()) viewModel.importWorldArchive(f)
                                }
                            },
                            shape = ShapeDefaults.Medium
                        ) {
                            Text("Import World (.zip / .mcworld)")
                        }
                        FilledTonalButton(
                            onClick = {
                                val dialog = FileDialog(null as Frame?, "Save World Export .zip", FileDialog.SAVE)
                                dialog.file = "${server.name.replace(' ', '_')}_world.zip"
                                dialog.isVisible = true
                                if (dialog.directory != null && dialog.file != null) {
                                    viewModel.exportWorldZip(File(dialog.directory, dialog.file))
                                }
                            },
                            shape = ShapeDefaults.Medium
                        ) {
                            Text("Export World (.zip)")
                        }
                    }
                }

                MineServeCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "World Chunk Pruner & Optimizer",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Creates a world backup and removes Anvil chunks players only passed through briefly (based on InhabitedTime). Stop the server before pruning.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InhabitedTimeThreshold.entries.forEach { threshold ->
                            FilledTonalButton(
                                onClick = { pendingPruneThreshold = threshold },
                                shape = ShapeDefaults.Small,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colorScheme.secondaryContainer,
                                    contentColor = colorScheme.onSecondaryContainer
                                )
                            ) {
                                Text("Prune: ${threshold.label}", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // Row 3: Anvil Region File Inspector (.mca)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Anvil Region File Inspector (${regions.size} .mca files)",
                    style = MaterialTheme.typography.labelLarge,
                    color = colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                FilledTonalButton(
                    onClick = { viewModel.refreshWorldSummary(server) },
                    shape = ShapeDefaults.Small,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Refresh Regions", style = MaterialTheme.typography.labelSmall)
                }
            }

            if (regions.isEmpty()) {
                MineServeEmptyState(
                    icon = Icons.Rounded.Public,
                    title = "No Region Files Yet",
                    supportingText = "Start the server to generate Anvil .mca world regions."
                )
            } else {
                MineServeTableContainer(modifier = Modifier.fillMaxWidth()) {
                    regions.take(100).forEachIndexed { idx, reg ->
                        MineServeTableRow(
                            showDivider = idx < regions.take(100).lastIndex,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = reg.fileName,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = monoFont),
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurface
                                )
                                MineServeTableMonoText(
                                    text = "${reg.dimension.displayName} - ~${reg.estimatedChunks}/1024 chunks - ${FileStorageUtils.formatBytes(reg.sizeBytes)}",
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            FilledTonalButton(
                                onClick = { pendingDeleteRegion = reg },
                                shape = ShapeDefaults.Small,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = colorScheme.errorContainer,
                                    contentColor = colorScheme.onErrorContainer
                                ),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("Delete Region", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

