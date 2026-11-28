package com.devwithzachary.mineserve.desktop.ui.modals

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.auth.AuditLogCsvExporter
import com.devwithzachary.mineserve.auth.UserRole
import com.devwithzachary.mineserve.designsystem.components.MineServeCard
import com.devwithzachary.mineserve.designsystem.components.MineServeDialog
import com.devwithzachary.mineserve.designsystem.components.MineServeEmptyState
import com.devwithzachary.mineserve.designsystem.components.MineServeTableContainer
import com.devwithzachary.mineserve.designsystem.components.MineServeTableMonoText
import com.devwithzachary.mineserve.designsystem.components.MineServeTableRow
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeColors
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.desktop.DesktopHostTelemetry
import com.devwithzachary.mineserve.desktop.ui.DesktopModal
import com.devwithzachary.mineserve.desktop.ui.DesktopViewModel
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.model.determineJavaVersion
import com.devwithzachary.mineserve.util.FileStorageUtils
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun ImportServerZipModal(viewModel: DesktopViewModel) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current

    val hostMem = remember { DesktopHostTelemetry.getMemoryInfo() }
    val maxRam = (hostMem.totalMb.toInt() - 1024).coerceAtLeast(2048)
    val supportedTypes = remember { ServerType.entries.filter { it != ServerType.CUSTOM } }

    var pickedZip by remember { mutableStateOf<File?>(null) }
    var name by remember { mutableStateOf("Imported Server") }
    var type by remember { mutableStateOf(ServerType.PAPER) }
    var version by remember { mutableStateOf("1.21.4") }
    var portText by remember { mutableStateOf("25565") }
    var ramMb by remember { mutableIntStateOf(2048.coerceAtMost(maxRam)) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(type) {
        if (type == ServerType.BEDROCK_BDS && portText == "25565") {
            portText = "19132"
        } else if (type != ServerType.BEDROCK_BDS && portText == "19132") {
            portText = "25565"
        }
    }

    DesktopM3ModalSurface(width = 660.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Import Existing Server (.zip)",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = { if (!busy) viewModel.openModal(DesktopModal.NONE) }, enabled = !busy) {
                Icon(Icons.Rounded.Close, contentDescription = "Close")
            }
        }
        Spacer(modifier = Modifier.height(12.dp))

        MineServeCard(
            containerColor = colorScheme.surfaceContainer,
            shape = ShapeDefaults.Medium,
            contentPadding = PaddingValues(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (pickedZip != null) Icons.Rounded.CheckCircle else Icons.Rounded.FolderZip,
                        contentDescription = null,
                        tint = if (pickedZip != null) colorScheme.primary else colorScheme.onSurfaceVariant
                    )
                    Column {
                        Text(
                            text = pickedZip?.name ?: "No .zip archive selected",
                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = monoFont),
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (pickedZip != null) {
                            MineServeTableMonoText(
                                text = "Validated archive - ${FileStorageUtils.formatBytes(pickedZip!!.length())}",
                                color = colorScheme.primary
                            )
                        }
                    }
                }
                FilledTonalButton(
                    onClick = {
                        val dialog = FileDialog(null as Frame?, "Select Server .zip Archive", FileDialog.LOAD)
                        dialog.isVisible = true
                        if (dialog.directory != null && dialog.file != null) {
                            val f = File(dialog.directory, dialog.file)
                            if (f.exists() && f.name.endsWith(".zip", ignoreCase = true)) {
                                pickedZip = f
                                name = f.nameWithoutExtension
                            } else {
                                viewModel.showToast("Please select a valid .zip archive")
                            }
                        }
                    },
                    shape = ShapeDefaults.Medium
                ) {
                    Text("Choose .zip")
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text("Server Engine", style = MaterialTheme.typography.labelLarge, color = colorScheme.primary)
        Spacer(modifier = Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            supportedTypes.chunked(3).forEach { rowTypes ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    rowTypes.forEach { t ->
                        val active = type == t
                        Surface(
                            onClick = { type = t },
                            shape = ShapeDefaults.Small,
                            color = if (active) colorScheme.primaryContainer else colorScheme.surfaceContainer,
                            contentColor = if (active) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
                            border = null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = t.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }
                    repeat(3 - rowTypes.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Server Name") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = version,
                onValueChange = { version = it },
                label = { Text("Minecraft Version") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                modifier = Modifier.width(150.dp)
            )
            OutlinedTextField(
                value = portText,
                onValueChange = { portText = it },
                label = { Text("Port") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                modifier = Modifier.width(110.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Allocated Memory", style = MaterialTheme.typography.bodyMedium)
            MineServeTableMonoText(text = "$ramMb MB", color = colorScheme.primary)
        }
        Slider(
            value = ramMb.toFloat(),
            onValueChange = { ramMb = ((it.toInt() / 256) * 256).coerceIn(512, maxRam) },
            valueRange = 512f..maxRam.toFloat()
        )

        Spacer(modifier = Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(
                onClick = {
                    val zip = pickedZip
                    if (zip == null) {
                        viewModel.showToast("Pick a .zip archive first")
                        return@Button
                    }
                    busy = true
                    val resolvedPort = (portText.toIntOrNull() ?: if (type == ServerType.BEDROCK_BDS) 19132 else 25565).coerceIn(1, 65535)
                    val initialJar = if (type == ServerType.BEDROCK_BDS) com.devwithzachary.mineserve.desktop.DesktopPlatform.bedrockBinaryName else "server.jar"
                    viewModel.scope.launch {
                        try {
                            val srv = viewModel.serverRepository.createServer(
                                name = name.trim().ifBlank { "Imported Server" },
                                type = type,
                                version = version.trim(),
                                port = resolvedPort,
                                ramMb = ramMb,
                                motd = "Imported MineServe Server",
                                jarFileName = initialJar,
                                eulaAccepted = true
                            )
                            val dir = viewModel.serverRepository.getServerDirectory(srv.id)
                            val res = FileStorageUtils.extractZipSafe(zip, dir, deleteZipAfter = false)
                            if (res.isFailure) {
                                viewModel.serverRepository.deleteServer(srv.id)
                                viewModel.showToast("Import failed: ${res.exceptionOrNull()?.message ?: "Unable to extract zip"}")
                                return@launch
                            }
                            val topEntries = dir.listFiles()?.filter { it.name != "__MACOSX" } ?: emptyList()
                            if (topEntries.size == 1 && topEntries.first().isDirectory) {
                                val inner = topEntries.first()
                                inner.listFiles()?.forEach { child ->
                                    val target = File(dir, child.name)
                                    if (!child.renameTo(target)) {
                                        if (child.isDirectory) child.copyRecursively(target, overwrite = true) else child.copyTo(target, overwrite = true)
                                        child.deleteRecursively()
                                    }
                                }
                                inner.deleteRecursively()
                            }
                            val detectedJar = if (type == ServerType.BEDROCK_BDS) {
                                com.devwithzachary.mineserve.desktop.DesktopPlatform.bedrockBinaryName
                            } else {
                                val jars = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".jar", ignoreCase = true) } ?: emptyList()
                                (jars.firstOrNull { it.name.equals("server.jar", ignoreCase = true) } ?: jars.firstOrNull())?.name ?: "server.jar"
                            }
                            if (detectedJar != srv.jarFileName) {
                                viewModel.serverRepository.updateServer(srv.copy(jarFileName = detectedJar))
                            }
                            File(dir, "eula.txt").writeText("eula=true\n")
                            viewModel.selectServer(srv.id)
                            viewModel.openModal(DesktopModal.NONE)
                            viewModel.showToast("Imported ${srv.name} ($detectedJar)!")
                        } finally {
                            busy = false
                        }
                    }
                },
                enabled = !busy,
                shape = ShapeDefaults.Medium
            ) {
                Text(if (busy) "Extracting..." else "Import Server")
            }
        }
    }
}

