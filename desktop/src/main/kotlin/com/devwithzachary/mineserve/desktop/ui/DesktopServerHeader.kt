package com.devwithzachary.mineserve.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.designsystem.components.MetricTelemetryTile
import com.devwithzachary.mineserve.designsystem.components.MineServePortConflictDialog
import com.devwithzachary.mineserve.designsystem.components.NetworkAddressChip
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeColors
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.desktop.FirewallCheckResult
import com.devwithzachary.mineserve.desktop.DesktopFirewallChecker
import com.devwithzachary.mineserve.desktop.DesktopHostTelemetry
import com.devwithzachary.mineserve.desktop.DesktopPortForwardState
import com.devwithzachary.mineserve.desktop.DesktopTunnelState
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ServerMetrics
import com.devwithzachary.mineserve.model.ServerStatus
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.net.tunnel.CloudTunnelProtocolHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DesktopServerHeader(
    viewModel: DesktopViewModel,
    server: MinecraftServer,
    status: ServerStatus,
    metrics: ServerMetrics?,
    activeTab: DesktopTab
) {
    val colorScheme = MaterialTheme.colorScheme
    val extended = LocalMineServeColors.current
    val tunnelState by viewModel.tunnelState.collectAsState()
    val portForwardState by viewModel.portForwardState.collectAsState()
    val pendingPortConflict by viewModel.pendingPortConflict.collectAsState()
    val isRunning = status == ServerStatus.RUNNING || status == ServerStatus.STARTING
    var showShareDialog by remember(server.id) { mutableStateOf(false) }
    var localIp by remember { mutableStateOf("127.0.0.1") }
    var fwStatus by remember(server.id, server.port, server.type) {
        mutableStateOf(
            FirewallCheckResult(
                firewallName = "none",
                isActive = false,
                isPortConfirmedOpen = true,
                warningMessage = null,
                fixCommand = null
            )
        )
    }

    LaunchedEffect(server.id, server.port, server.type) {
        while (isActive) {
            val (ip, fw) = withContext(Dispatchers.IO) {
                val detectedIp = DesktopHostTelemetry.getLocalIpAddress() ?: "127.0.0.1"
                val check = DesktopFirewallChecker.checkInboundPort(
                    server.port,
                    isUdp = server.type == ServerType.BEDROCK_BDS || server.type == ServerType.BEDROCK_GEYSER
                )
                detectedIp to check
            }
            localIp = ip
            fwStatus = fw
            delay(30_000)
        }
    }

    val lanAddress = "$localIp:${server.port}"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Unified Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: Server identity, runtime metadata, and connection chips
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = server.name,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        DesktopStatusBadge(status)
                    }

                    Text(
                        text = "${server.type.displayName} ${server.version} / Java ${server.javaVersion} / ${server.allocatedRamMb} MB",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                // Right: Open Folder + Start / Restart / Stop actions
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                        tooltip = { PlainTooltip { Text("Open Folder") } },
                        state = rememberTooltipState()
                    ) {
                        IconButton(
                            onClick = {
                                viewModel.openInFileManager(viewModel.serverRepository.getServerDirectory(server.id))
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = "Open Folder",
                                tint = colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = { viewModel.requestStartServer(server) },
                        enabled = !isRunning && status != ServerStatus.STOPPING,
                        shape = ShapeDefaults.Medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary,
                            disabledContainerColor = colorScheme.surfaceContainerHighest,
                            disabledContentColor = colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Start", fontWeight = FontWeight.SemiBold)
                    }

                    FilledTonalButton(
                        onClick = { viewModel.processManager.restartServer(server) },
                        enabled = isRunning,
                        shape = ShapeDefaults.Medium,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer,
                            disabledContainerColor = colorScheme.surfaceContainerHighest,
                            disabledContentColor = colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restart")
                    }

                    FilledTonalButton(
                        onClick = { viewModel.processManager.stopServer(server.id) },
                        enabled = isRunning,
                        shape = ShapeDefaults.Medium,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer,
                            disabledContainerColor = colorScheme.surfaceContainerHighest,
                            disabledContentColor = colorScheme.onSurfaceVariant
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Stop,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Stop", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // Full-width Connection Strip (LAN IP, Tunnel, UPnP, Configure)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                NetworkAddressChip(
                    address = lanAddress,
                    isPublicTunnel = false,
                    onCopied = { addr ->
                        viewModel.copyToClipboard(addr, "Copied LAN address: $addr")
                    }
                )

                when (val ts = tunnelState) {
                    is DesktopTunnelState.Connected -> {
                        NetworkAddressChip(
                            address = ts.fullAddress,
                            isPublicTunnel = true,
                            onCopied = { addr ->
                                viewModel.copyToClipboard(addr, "Copied tunnel address: $addr")
                            }
                        )
                        val pUrl = ts.panelUrl
                        if (!pUrl.isNullOrBlank()) {
                            Surface(
                                onClick = { viewModel.copyToClipboard(pUrl, "Copied Cloud Panel URL: $pUrl") },
                                shape = ShapeDefaults.Small,
                                color = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer,
                                border = null
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Public,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Panel: ${pUrl.removePrefix("https://")}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = LocalMineServeMonoFontFamily.current
                                    )
                                }
                            }
                        }
                        FilledTonalButton(
                            onClick = { viewModel.networkManager.stopTunnel(server.id) },
                            shape = ShapeDefaults.Small,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.errorContainer,
                                contentColor = colorScheme.onErrorContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(
                                text = "Stop Tunnel",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    is DesktopTunnelState.Connecting -> {
                        Surface(
                            onClick = { ts.claimUrl?.let { viewModel.openUrlInBrowser(it) } },
                            shape = ShapeDefaults.Small,
                            color = if (ts.claimUrl != null) colorScheme.tertiaryContainer else extended.warningContainer,
                            contentColor = if (ts.claimUrl != null) colorScheme.onTertiaryContainer else extended.onWarningContainer,
                            border = null
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (ts.claimUrl != null) "Claim Tunnel" else "Connecting Tunnel...",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                    is DesktopTunnelState.Error -> {
                        Surface(
                            onClick = { viewModel.networkManager.startTunnel(server) },
                            shape = ShapeDefaults.Small,
                            color = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer,
                            border = null
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Tunnel Error - Retry",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                    is DesktopTunnelState.Disconnected -> {
                        Surface(
                            onClick = { viewModel.networkManager.startTunnel(server) },
                            shape = ShapeDefaults.Small,
                            color = colorScheme.surfaceContainerHigh,
                            contentColor = colorScheme.onSurfaceVariant,
                            border = null
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Start Tunnel",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }

                if (portForwardState is DesktopPortForwardState.Mapped) {
                    val mapped = portForwardState as DesktopPortForwardState.Mapped
                    NetworkAddressChip(
                        address = mapped.directAddress,
                        isPublicTunnel = true,
                        onCopied = { addr ->
                            viewModel.copyToClipboard(addr, "Copied UPnP address: $addr")
                        }
                    )
                }

                FilledTonalButton(
                    onClick = { showShareDialog = true },
                    shape = ShapeDefaults.Small,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colorScheme.secondaryContainer,
                        contentColor = colorScheme.onSecondaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QrCode2,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Share",
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                FilledTonalButton(
                    onClick = { viewModel.openServerSettings() },
                    shape = ShapeDefaults.Small,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurface
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Configure",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            if (showShareDialog) {
                val localBedrockPort = remember(server.id, server.port, server.type) {
                    CloudTunnelProtocolHelper.resolveLocalBedrockPort(
                        server,
                        viewModel.serverRepository.getServerDirectory(server.id)
                    )
                }
                DesktopServerShareDialog(
                    server = server,
                    localIp = localIp,
                    tunnelState = tunnelState,
                    portForwardState = portForwardState,
                    onCopy = { text, message -> viewModel.copyToClipboard(text, message) },
                    onOpenUrl = { url -> viewModel.openUrlInBrowser(url) },
                    onEnableTunnel = { viewModel.networkManager.startTunnel(server) },
                    onDismiss = { showShareDialog = false },
                    localBedrockPort = localBedrockPort
                )
            }

            val errTunnelState = tunnelState as? DesktopTunnelState.Error
            if (errTunnelState != null) {
                Surface(
                    shape = ShapeDefaults.Medium,
                    color = colorScheme.errorContainer,
                    contentColor = colorScheme.onErrorContainer,
                    border = null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = colorScheme.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Tunnel Error: ${errTunnelState.errorMessage}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { viewModel.copyToClipboard(errTunnelState.errorMessage, "Copied tunnel error") },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                tint = colorScheme.onErrorContainer,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copy", style = MaterialTheme.typography.labelSmall, color = colorScheme.onErrorContainer)
                        }
                        FilledTonalButton(
                            onClick = { viewModel.networkManager.startTunnel(server) },
                            shape = ShapeDefaults.Small,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("Retry", style = MaterialTheme.typography.labelSmall)
                        }
                        TextButton(
                            onClick = { viewModel.networkManager.stopTunnel(server.id) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("Dismiss", style = MaterialTheme.typography.labelSmall, color = colorScheme.onErrorContainer)
                        }
                    }
                }
            }

            // Firewall Warning Banner if active and no tunnel is connected
            if (fwStatus.isActive && !fwStatus.isPortConfirmedOpen && tunnelState !is DesktopTunnelState.Connected) {
                Surface(
                    shape = ShapeDefaults.Medium,
                    color = extended.warningContainer,
                    contentColor = extended.onWarningContainer,
                    border = null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Warning,
                                contentDescription = null,
                                tint = extended.warning,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "${fwStatus.firewallName} firewall detected: LAN players may be blocked on port ${server.port} unless opened (${fwStatus.fixCommand ?: ""}) or using a tunnel.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        fwStatus.fixCommand?.let { cmd ->
                            TextButton(
                                onClick = { viewModel.copyToClipboard(cmd, "Copied firewall command: $cmd") }
                            ) {
                                Text(
                                    text = "Copy Command",
                                    color = colorScheme.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Telemetry Strip: 4 equal-width borderless MetricTelemetryTile cards
            val cpuPct = if (isRunning) (metrics?.cpuPercentage ?: 0f) else 0f
            val ramUsedMb = if (isRunning) (metrics?.ramUsedMb ?: 0L) else 0L
            val ramProgress = if (server.allocatedRamMb > 0) {
                ramUsedMb.toFloat() / server.allocatedRamMb.toFloat()
            } else {
                0f
            }
            val tpsValue = if (isRunning && metrics != null) {
                "${String.format(Locale.US, "%.1f", metrics.tps)} / ${String.format(Locale.US, "%.1f", metrics.mspt)}ms"
            } else {
                "-- / --"
            }
            val msptProgress = if (isRunning && metrics != null) {
                (metrics.mspt / 50.0).toFloat()
            } else {
                0f
            }
            val onlinePlayers = metrics?.onlinePlayerCount ?: 0

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricTelemetryTile(
                    title = "CPU",
                    value = "${String.format(Locale.US, "%.1f", cpuPct)}%",
                    progress = cpuPct / 100f,
                    icon = Icons.Rounded.Speed,
                    modifier = Modifier.weight(1f)
                )
                MetricTelemetryTile(
                    title = "Memory",
                    value = "$ramUsedMb / ${server.allocatedRamMb} MB",
                    progress = ramProgress,
                    icon = Icons.Rounded.Memory,
                    modifier = Modifier.weight(1f)
                )
                MetricTelemetryTile(
                    title = "TPS / MSPT",
                    value = tpsValue,
                    progress = msptProgress,
                    icon = Icons.Rounded.Timer,
                    modifier = Modifier.weight(1f)
                )
                MetricTelemetryTile(
                    title = "Players",
                    value = "$onlinePlayers Online",
                    progress = (onlinePlayers / 20f).coerceIn(0f, 1f),
                    icon = Icons.Rounded.People,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 6-Tab Workspace Bar
        val tabs = DesktopTab.entries
        val selectedIndex = tabs.indexOf(activeTab).coerceAtLeast(0)
        SecondaryTabRow(
            selectedTabIndex = selectedIndex,
            containerColor = colorScheme.surface,
            contentColor = colorScheme.primary,
            indicator = {
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(selectedIndex),
                    color = colorScheme.primary
                )
            },
            divider = {
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
            }
        ) {
            tabs.forEach { tab ->
                val selected = tab == activeTab
                Tab(
                    selected = selected,
                    onClick = { viewModel.selectTab(tab) },
                    selectedContentColor = colorScheme.primary,
                    unselectedContentColor = colorScheme.onSurfaceVariant,
                    text = {
                        Text(
                            text = tab.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
            }
        }
    }

    pendingPortConflict?.takeIf { it.serverId == server.id }?.let { conflict ->
        MineServePortConflictDialog(
            serverName = conflict.serverName,
            currentPort = conflict.port,
            protocolLabel = conflict.protocolLabel,
            conflictMessage = conflict.message,
            suggestedPort = conflict.suggestedPort,
            onDismiss = { viewModel.dismissPortConflict() },
            onChangePortAndStart = { newPort -> viewModel.changePortAndStart(conflict.serverId, newPort) },
            onStartAnyway = { viewModel.forceStartFromPortConflict(conflict.serverId) }
        )
    }
}
