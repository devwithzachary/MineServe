package com.devwithzachary.mineserve.desktop.ui.modals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devwithzachary.mineserve.designsystem.components.MineServeDialog
import com.devwithzachary.mineserve.designsystem.components.MineServePreferenceRow
import com.devwithzachary.mineserve.designsystem.components.MineServeSettingsGroup
import com.devwithzachary.mineserve.designsystem.components.NetworkAddressChip
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.desktop.DesktopPlatform
import com.devwithzachary.mineserve.desktop.SystemdServiceInstaller
import com.devwithzachary.mineserve.desktop.ui.DesktopViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopHeadlessSettingsSection(
    viewModel: DesktopViewModel,
    lanIp: String,
    webPort: Int
) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current

    val webRunning by viewModel.webAdminRunning.collectAsState()
    val headlessEnabled by viewModel.headlessModeEnabled.collectAsState()
    var newAdminPass by remember { mutableStateOf("") }
    var showSwitchConfirm by remember { mutableStateOf(false) }
    var showServicePreview by remember { mutableStateOf(false) }

    val cliHeadlessCommand = remember(viewModel.paths.rootDir, webPort, viewModel.webServer.bindHost) {
        SystemdServiceInstaller.cliCommandForCurrentOs(
            dataDir = viewModel.paths.rootDir,
            port = webPort,
            bindHost = viewModel.webServer.bindHost
        )
    }
    val cliGuiCommand = remember { SystemdServiceInstaller.guiCommandForCurrentOs() }
    val serviceConfig = remember(viewModel.paths.rootDir, webPort, viewModel.webServer.bindHost) {
        SystemdServiceInstaller.generateForCurrentOs(
            dataDir = viewModel.paths.rootDir,
            port = webPort,
            bindHost = viewModel.webServer.bindHost
        )
    }
    val serviceHint = remember { SystemdServiceInstaller.serviceInstallHintForCurrentOs() }

    if (showSwitchConfirm) {
        MineServeDialog(
            onDismissRequest = { showSwitchConfirm = false },
            title = "Switch to Headless Mode Now?",
            confirmLabel = "Switch to Headless",
            icon = Icons.Rounded.Terminal,
            onConfirm = {
                showSwitchConfirm = false
                viewModel.switchToHeadlessNow()
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "The desktop window will close while all running servers and the Web Remote Admin stay online.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Local: http://127.0.0.1:$webPort\nLAN: http://$lanIp:$webPort",
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                    color = colorScheme.onSurface
                )
                Text(
                    text = "Reopen later by launching with --gui or turning off Headless Mode in Web Admin -> App Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }
    }

    MineServeSettingsGroup(title = "Headless Mode & Remote Admin") {
        MineServePreferenceRow(
            title = "Start in Headless Mode (No GUI Window)",
            subtitle = "Keep Web Admin active without opening a desktop window on launch. Override any time with --gui.",
            checked = headlessEnabled,
            onCheckedChange = { enabled -> viewModel.setHeadlessModeEnabled(enabled) },
            icon = Icons.Rounded.Terminal
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (viewModel.canSwitchToHeadlessNow) {
                FilledTonalButton(
                    onClick = { showSwitchConfirm = true },
                    shape = ShapeDefaults.Medium
                ) {
                    Icon(Icons.Rounded.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Switch to Headless Now")
                }
            }
            FilledTonalButton(
                onClick = { viewModel.copyToClipboard(cliHeadlessCommand, "Copied --headless CLI command") },
                shape = ShapeDefaults.Medium
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy --headless CLI")
            }
        }
        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
        MineServePreferenceRow(
            title = "Web Remote Admin Panel",
            subtitle = if (webRunning) "Running on port $webPort" else "Manage all servers remotely from a browser on your LAN",
            checked = webRunning,
            onCheckedChange = { enabled -> viewModel.setWebAdminEnabled(enabled) },
            icon = Icons.Rounded.Dns
        )
        if (webRunning) {
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
            FlowRow(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                NetworkAddressChip(
                    address = "http://127.0.0.1:$webPort",
                    isPublicTunnel = false,
                    onCopied = { viewModel.copyToClipboard(it, "Copied local Web Admin URL") }
                )
                NetworkAddressChip(
                    address = "http://$lanIp:$webPort",
                    isPublicTunnel = true,
                    onCopied = { viewModel.copyToClipboard(it, "Copied LAN Web Admin URL") }
                )
                Button(
                    onClick = { viewModel.openUrlInBrowser("http://127.0.0.1:$webPort") },
                    shape = ShapeDefaults.Medium
                ) {
                    Text("Open in Browser")
                }
            }
        }
        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newAdminPass,
                onValueChange = { newAdminPass = it },
                label = { Text("Reset Primary 'admin' Password (6+ chars)") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val clean = newAdminPass.trim()
                    if (clean.length < 6) {
                        viewModel.showToast("Password must be at least 6 characters")
                    } else {
                        viewModel.userRepository.syncPrimaryOwnerCredentials("admin", clean)
                        newAdminPass = ""
                        viewModel.showToast("Updated 'admin' Owner password")
                    }
                },
                shape = ShapeDefaults.Medium
            ) {
                Text("Update Password")
            }
        }
    }

    MineServeSettingsGroup(title = "Always-On Background Service (${DesktopPlatform.shortName})") {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = serviceHint,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant
            )
            Surface(
                color = colorScheme.surfaceContainerLowest,
                shape = ShapeDefaults.Medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                SelectionContainer {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Headless: $cliHeadlessCommand",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = monoFont,
                                fontSize = 11.5.sp
                            ),
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = "Force GUI: $cliGuiCommand",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = monoFont,
                                fontSize = 11.5.sp
                            ),
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = { viewModel.copyToClipboard(serviceConfig, "Copied ${DesktopPlatform.shortName} service config") },
                    shape = ShapeDefaults.Medium
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Service Config")
                }
                FilledTonalButton(
                    onClick = { showServicePreview = !showServicePreview },
                    shape = ShapeDefaults.Medium
                ) {
                    Text(if (showServicePreview) "Hide Service Config" else "Show Service Config")
                }
            }
            if (showServicePreview) {
                Surface(
                    color = colorScheme.surfaceContainerLowest,
                    shape = ShapeDefaults.Medium,
                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp)
                ) {
                    SelectionContainer {
                        Text(
                            text = serviceConfig.trimEnd(),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = monoFont,
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Normal
                            ),
                            color = colorScheme.onSurface,
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}
