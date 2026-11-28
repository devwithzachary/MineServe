package com.devwithzachary.mineserve.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.devwithzachary.mineserve.designsystem.components.NetworkAddressChip
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeColors
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.desktop.DesktopPortForwardState
import com.devwithzachary.mineserve.desktop.DesktopTunnelState
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.TunnelProvider
import com.devwithzachary.mineserve.util.QrCodeUtils

@Composable
fun DesktopQrCodeCanvas(
    content: String,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 184.dp
) {
    val colorScheme = MaterialTheme.colorScheme
    val matrix = remember(content) { QrCodeUtils.encodeMatrix(content) }
    val qrColor = colorScheme.primary

    Surface(
        modifier = modifier.size(sizeDp),
        shape = ShapeDefaults.Large,
        color = colorScheme.surfaceContainerLowest,
        border = null
    ) {
        Box(
            modifier = Modifier.padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            if (matrix != null) {
                Canvas(modifier = Modifier.size(sizeDp - 24.dp)) {
                    val cellW = size.width / matrix.width.toFloat()
                    val cellH = size.height / matrix.height.toFloat()
                    for (y in 0 until matrix.height) {
                        for (x in 0 until matrix.width) {
                            if (matrix.get(x, y)) {
                                drawRect(
                                    color = qrColor,
                                    topLeft = Offset(x * cellW, y * cellH),
                                    size = Size(cellW + 0.5f, cellH + 0.5f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesktopServerShareDialog(
    server: MinecraftServer,
    localIp: String,
    tunnelState: DesktopTunnelState,
    portForwardState: DesktopPortForwardState,
    onCopy: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onEnableTunnel: () -> Unit,
    onDismiss: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val extended = LocalMineServeColors.current
    val hasPublic = tunnelState is DesktopTunnelState.Connected || portForwardState is DesktopPortForwardState.Mapped
    var selectedTab by remember(server.id) { mutableIntStateOf(if (hasPublic) 0 else 1) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .widthIn(min = 360.dp, max = 480.dp)
                .fillMaxWidth()
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(28.dp),
            color = colorScheme.surfaceContainerHigh,
            border = null
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = ShapeDefaults.Medium,
                        color = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer,
                        border = null,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.QrCode2,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Share Server",
                            style = MaterialTheme.typography.titleLarge,
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = "${server.name} - ${server.type.displayName} ${server.version}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.primary,
                    indicator = {
                        TabRowDefaults.PrimaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(selectedTab, matchContentSize = false),
                            width = 48.dp,
                            color = colorScheme.primary
                        )
                    },
                    divider = {
                        HorizontalDivider(color = colorScheme.outlineVariant)
                    }
                ) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        selectedContentColor = colorScheme.primary,
                        unselectedContentColor = colorScheme.onSurfaceVariant,
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Public Online", maxLines = 1)
                            }
                        }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        selectedContentColor = colorScheme.primary,
                        unselectedContentColor = colorScheme.onSurfaceVariant,
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Local LAN", maxLines = 1)
                            }
                        }
                    )
                }

                when (selectedTab) {
                    0 -> PublicShareTab(
                        server = server,
                        tunnelState = tunnelState,
                        portForwardState = portForwardState,
                        onCopy = onCopy,
                        onOpenUrl = onOpenUrl,
                        onEnableTunnel = onEnableTunnel,
                        warningContainer = extended.warningContainer,
                        onWarningContainer = extended.onWarningContainer,
                        warningColor = extended.warning
                    )
                    1 -> ShareConnectionContent(
                        server = server,
                        host = localIp,
                        port = server.port,
                        displayAddress = "$localIp:${server.port}",
                        methodLabel = "Local Network (LAN)",
                        isPublic = false,
                        onCopy = onCopy
                    )
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Close", color = colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun PublicShareTab(
    server: MinecraftServer,
    tunnelState: DesktopTunnelState,
    portForwardState: DesktopPortForwardState,
    onCopy: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onEnableTunnel: () -> Unit,
    warningContainer: androidx.compose.ui.graphics.Color,
    onWarningContainer: androidx.compose.ui.graphics.Color,
    warningColor: androidx.compose.ui.graphics.Color
) {
    val colorScheme = MaterialTheme.colorScheme
    when {
        tunnelState is DesktopTunnelState.Connected -> {
            val providerLabel = when (server.tunnelConfig.provider) {
                TunnelProvider.MINESERVE_CLOUD -> "MineServe Cloud"
                TunnelProvider.BORE -> "Bore"
                TunnelProvider.CUSTOM_BORE -> "Custom Bore"
                TunnelProvider.PLAYIT -> "Playit.gg"
            }
            ShareConnectionContent(
                server = server,
                host = tunnelState.publicHost,
                port = tunnelState.publicPort,
                displayAddress = tunnelState.fullAddress,
                methodLabel = providerLabel,
                isPublic = true,
                onCopy = onCopy,
                warningBanner = {
                    ShareSecurityWarning(warningContainer = warningContainer, onWarningContainer = onWarningContainer)
                }
            )
        }
        portForwardState is DesktopPortForwardState.Mapped -> {
            ShareConnectionContent(
                server = server,
                host = portForwardState.externalIp,
                port = portForwardState.externalPort,
                displayAddress = portForwardState.directAddress,
                methodLabel = "UPnP / NAT-PMP",
                isPublic = true,
                onCopy = onCopy,
                warningBanner = {
                    ShareSecurityWarning(warningContainer = warningContainer, onWarningContainer = onWarningContainer)
                }
            )
        }
        tunnelState is DesktopTunnelState.Connecting -> {
            val claimUrl = tunnelState.claimUrl
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (claimUrl != null) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = colorScheme.tertiary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Playit.gg Account Setup Required",
                        style = MaterialTheme.typography.titleMedium,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = "Open the link below to claim your tunnel in your browser.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { onOpenUrl(claimUrl) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.tertiary,
                            contentColor = colorScheme.onTertiary
                        ),
                        shape = ShapeDefaults.Medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Claim Tunnel on Playit.gg")
                    }
                } else {
                    CircularProgressIndicator(color = colorScheme.primary, modifier = Modifier.size(36.dp))
                    Text(
                        text = tunnelState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = warningColor
                    )
                }
            }
        }
        else -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Public Online Link is currently offline.",
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface
                )
                Text(
                    text = "Start a tunnel so friends outside your home network can join without router port forwarding.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onEnableTunnel,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary
                    ),
                    shape = ShapeDefaults.Medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Enable Public Tunnel")
                }
            }
        }
    }
}

@Composable
private fun ShareSecurityWarning(
    warningContainer: androidx.compose.ui.graphics.Color,
    onWarningContainer: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = ShapeDefaults.Medium,
        color = warningContainer,
        contentColor = onWarningContainer,
        border = null,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Warning, contentDescription = null, modifier = Modifier.size(16.dp))
            Text(
                text = "Anyone with this public address can connect. Keep whitelist or online-mode enabled.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun ShareConnectionContent(
    server: MinecraftServer,
    host: String,
    port: Int,
    displayAddress: String,
    methodLabel: String,
    isPublic: Boolean,
    onCopy: (String, String) -> Unit,
    warningBanner: (@Composable () -> Unit)? = null
) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current
    val bedrockDeepLink = remember(server.name, host, port) {
        QrCodeUtils.buildBedrockDeepLink(server.name, host, port)
    }
    val inviteText = remember(server.name, server.type, server.version, host, port, isPublic, methodLabel, displayAddress) {
        QrCodeUtils.buildInviteText(
            serverName = server.name,
            serverType = server.type.displayName,
            version = server.version,
            host = host,
            port = port,
            isPublic = isPublic,
            methodLabel = methodLabel,
            displayAddress = displayAddress
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        DesktopQrCodeCanvas(content = bedrockDeepLink)
        Text(
            text = "Scan to add server in Minecraft Bedrock",
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant
        )

        NetworkAddressChip(
            address = displayAddress,
            isPublicTunnel = isPublic,
            onCopied = { onCopy(it, "Copied address: $it") }
        )

        warningBanner?.invoke()

        Surface(
            shape = ShapeDefaults.Medium,
            color = colorScheme.surfaceContainer,
            border = null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ShareInfoRow(label = "Java Edition", value = displayAddress, monoFont = monoFont)
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
                ShareInfoRow(label = "Bedrock Host / Port", value = "$host / $port", monoFont = monoFont)
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
                ShareInfoRow(label = "Bedrock 1-Tap Link", value = bedrockDeepLink, monoFont = monoFont)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onCopy(inviteText, "Copied server invite") },
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary
                ),
                shape = ShapeDefaults.Medium,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copy Invite", fontWeight = FontWeight.SemiBold)
            }

            FilledTonalButton(
                onClick = { onCopy(bedrockDeepLink, "Copied Bedrock deep link") },
                shape = ShapeDefaults.Medium,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Bedrock Link")
            }
        }
    }
}

@Composable
private fun ShareInfoRow(
    label: String,
    value: String,
    monoFont: androidx.compose.ui.text.font.FontFamily
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontFamily = monoFont,
            color = colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
