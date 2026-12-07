package com.devwithzachary.mineserve.desktop.ui.tabs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.designsystem.components.MineServeCard
import com.devwithzachary.mineserve.designsystem.components.MineServeDialog
import com.devwithzachary.mineserve.designsystem.components.MineServePreferenceRow
import com.devwithzachary.mineserve.model.ServerBuildInfo
import com.devwithzachary.mineserve.designsystem.components.MineServeSettingsGroup
import com.devwithzachary.mineserve.designsystem.components.MineServeTableMonoText
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeColors
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.desktop.DesktopHostTelemetry
import com.devwithzachary.mineserve.desktop.DesktopPortForwardState
import com.devwithzachary.mineserve.desktop.DesktopTunnelState
import com.devwithzachary.mineserve.desktop.ui.DesktopModal
import com.devwithzachary.mineserve.desktop.ui.DesktopViewModel
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ProxyRoute
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.model.TunnelProvider
import com.devwithzachary.mineserve.model.determineJavaVersion
import com.devwithzachary.mineserve.net.portforward.PortForwardProtocol
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopSettingsTab(
    viewModel: DesktopViewModel,
    server: MinecraftServer
) {
    val colorScheme = MaterialTheme.colorScheme
    val extended = LocalMineServeColors.current
    val monoFont = LocalMineServeMonoFontFamily.current

    val props = remember(server.id) { viewModel.serverRepository.loadServerProperties(server.id) }
    val hostMem = remember { DesktopHostTelemetry.getMemoryInfo() }
    val maxRamMb = (hostMem.totalMb.toInt() - 1024).coerceAtLeast(2048)

    var name by remember(server.id) { mutableStateOf(server.name) }
    var ramMb by remember(server.id) { mutableStateOf(server.allocatedRamMb) }
    var javaVer by remember(server.id) { mutableStateOf(server.javaVersion) }
    var autoStart by remember(server.id) { mutableStateOf(server.autoStart) }
    var jvmArgs by remember(server.id) { mutableStateOf(server.jvmArgs) }

    var motd by remember(server.id) { mutableStateOf(props.motd) }
    var portText by remember(server.id) { mutableStateOf(props.serverPort.toString()) }
    var maxPlayersText by remember(server.id) { mutableStateOf(props.maxPlayers.toString()) }
    var viewDistText by remember(server.id) { mutableStateOf(props.viewDistance.toString()) }
    var simDistText by remember(server.id) { mutableStateOf(props.simulationDistance.toString()) }
    var gamemode by remember(server.id) { mutableStateOf(props.gamemode) }
    var difficulty by remember(server.id) { mutableStateOf(props.difficulty) }
    var seed by remember(server.id) { mutableStateOf(props.levelSeed) }
    var onlineMode by remember(server.id) { mutableStateOf(props.onlineMode) }
    var whitelist by remember(server.id) { mutableStateOf(props.whiteList) }
    var pvp by remember(server.id) { mutableStateOf(props.pvp) }
    var allowFlight by remember(server.id) { mutableStateOf(props.allowFlight) }
    var commandBlocks by remember(server.id) { mutableStateOf(props.enableCommandBlock) }

    val tunnelState by viewModel.tunnelState.collectAsState()
    val pfState by viewModel.portForwardState.collectAsState()
    val cloudStatusVersion by viewModel.cloudManager.statusVersion.collectAsState()
    val isCloudLinked = remember(cloudStatusVersion) { viewModel.cloudManager.isLinked }
    val claimedSubdomains = remember(cloudStatusVersion) { viewModel.cloudManager.getClaimedSubdomains() }
    var didAutoFillClaimed by remember(server.id) { mutableStateOf(false) }
    var provider by remember(server.id) { mutableStateOf(server.tunnelConfig.provider) }
    var tunnelAutoStart by remember(server.id) { mutableStateOf(server.tunnelConfig.autoStart) }
    var customRelayHost by remember(server.id) { mutableStateOf(server.tunnelConfig.customRelayHost) }
    var customRelayPort by remember(server.id) { mutableStateOf(server.tunnelConfig.customRelayPort.toString()) }
    var cloudSubdomain by remember(server.id) { mutableStateOf(server.tunnelConfig.cloudSubdomain) }
    var cloudRegion by remember(server.id) { mutableStateOf(server.tunnelConfig.cloudRegion.ifBlank { "us-east" }) }
    var cloudDomain by remember(server.id) { mutableStateOf(server.tunnelConfig.cloudDomain.ifBlank { "play.mineserve.app" }) }
    var playitSecret by remember(server.id) { mutableStateOf(server.tunnelConfig.playitSecret) }
    var pfAutoForward by remember(server.id) { mutableStateOf(server.portForwardConfig.autoForward) }
    var pfProtocol by remember(server.id, server.portForwardConfig.protocol) { mutableStateOf(server.portForwardConfig.protocol) }

    var availableVersions by remember(server.type) { mutableStateOf<List<String>>(emptyList()) }
    var targetVersion by remember(server.id) { mutableStateOf(server.version) }
    var upgrading by remember { mutableStateOf(false) }

    var showDeleteDialog by remember(server.id) { mutableStateOf(false) }

    LaunchedEffect(server.type) {
        availableVersions = viewModel.softwareManager.fetchAvailableVersions(server.type)
    }
    LaunchedEffect(server.javaVersion) {
        javaVer = server.javaVersion
    }
    LaunchedEffect(server.version) {
        targetVersion = server.version
    }
    LaunchedEffect(provider, isCloudLinked) {
        if (provider == TunnelProvider.MINESERVE_CLOUD && isCloudLinked) {
            viewModel.cloudManager.refreshProfile()
        }
    }
    LaunchedEffect(provider, claimedSubdomains) {
        if (provider == TunnelProvider.MINESERVE_CLOUD &&
            !didAutoFillClaimed &&
            cloudSubdomain.isBlank() &&
            claimedSubdomains.isNotEmpty()
        ) {
            val first = claimedSubdomains.first()
            cloudSubdomain = first.subdomain
            cloudRegion = first.region
            cloudDomain = first.domain
            didAutoFillClaimed = true
        }
    }

    if (showDeleteDialog) {
        MineServeDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = "Delete ${server.name}?",
            confirmLabel = "Delete Server",
            isDestructive = true,
            icon = Icons.Rounded.DeleteForever,
            onConfirm = {
                showDeleteDialog = false
                viewModel.scope.launch {
                    viewModel.networkManager.stopTunnel(server.id)
                    viewModel.networkManager.releasePortForward(server.id)
                    if (viewModel.processManager.isServerRunning(server.id)) {
                        viewModel.processManager.stopServerAndWait(server.id)
                    }
                    viewModel.serverRepository.deleteServer(server.id)
                    viewModel.showToast("Deleted server ${server.name}")
                }
            }
        ) {
            Text(
                text = "This permanently deletes ${server.name} and all world files on disk.",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }
    }

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = colorScheme.secondaryContainer,
        selectedLabelColor = colorScheme.onSecondaryContainer,
        containerColor = colorScheme.surfaceContainerHigh,
        labelColor = colorScheme.onSurfaceVariant
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // JVM & Runtime Allocation
        MineServeSettingsGroup(title = "JVM & Runtime Allocation") {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Allocated Memory", style = MaterialTheme.typography.bodyLarge, color = colorScheme.onSurface)
                            MineServeTableMonoText(
                                text = "$ramMb MB / $maxRamMb MB max",
                                color = colorScheme.primary
                            )
                        }
                        Slider(
                            value = ramMb.toFloat(),
                            onValueChange = { ramMb = ((it.toInt() / 256) * 256).coerceIn(512, maxRamMb) },
                            valueRange = 512f..maxRamMb.toFloat()
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Java Runtime", style = MaterialTheme.typography.labelLarge, color = colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(8, 17, 21, 25).forEach { v ->
                                FilterChip(
                                    selected = javaVer == v,
                                    onClick = { javaVer = v },
                                    label = { Text("Java $v") },
                                    colors = chipColors,
                                    border = null
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = jvmArgs,
                    onValueChange = { jvmArgs = it },
                    label = { Text("Custom JVM Flags") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
            MineServePreferenceRow(
                title = "Auto-Start on Host Boot",
                subtitle = "Automatically launch this server when MineServe starts",
                checked = autoStart,
                onCheckedChange = { autoStart = it },
                icon = Icons.Rounded.PowerSettingsNew
            )
        }

        // Public Tunneling & UPnP Port Forwarding (Diamond tertiary accents)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
            MineServeSettingsGroup(
                title = "Public Multiplayer Tunneling",
                modifier = Modifier.weight(1.25f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (val ts = tunnelState) {
                        is DesktopTunnelState.Error -> {
                            Surface(
                                shape = ShapeDefaults.Small,
                                color = colorScheme.errorContainer,
                                contentColor = colorScheme.onErrorContainer,
                                border = null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Tunnel failed: ${ts.errorMessage}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { viewModel.copyToClipboard(ts.errorMessage, "Copied tunnel error") },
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
                                }
                            }
                        }
                        is DesktopTunnelState.Connected -> {
                            val endpointLabel = ts.bedrockPort?.takeIf { it > 0 && server.type == ServerType.BEDROCK_GEYSER }
                                ?.let { "${ts.fullAddress} (Bedrock UDP: $it)" } ?: ts.fullAddress
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = colorScheme.tertiary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Connected: $endpointLabel",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                                    color = colorScheme.tertiary
                                )
                            }
                        }
                        is DesktopTunnelState.Connecting -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = extended.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = ts.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extended.warning
                                )
                            }
                        }
                        DesktopTunnelState.Disconnected -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Disconnected",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TunnelProvider.entries.forEach { p ->
                            FilterChip(
                                selected = provider == p,
                                onClick = { provider = p },
                                label = { Text(p.displayName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colorScheme.tertiaryContainer,
                                    selectedLabelColor = colorScheme.onTertiaryContainer,
                                    containerColor = colorScheme.surfaceContainerHigh,
                                    labelColor = colorScheme.onSurfaceVariant
                                ),
                                border = null
                            )
                        }
                    }

                    if (provider == TunnelProvider.CUSTOM_BORE) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = customRelayHost,
                                onValueChange = { customRelayHost = it },
                                label = { Text("Custom Bore Host") },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customRelayPort,
                                onValueChange = { customRelayPort = it },
                                label = { Text("Control Port") },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                                modifier = Modifier.width(130.dp)
                            )
                        }
                    } else if (provider == TunnelProvider.MINESERVE_CLOUD) {
                        if (!isCloudLinked) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Sign in to MineServe Cloud to reserve custom .play.mineserve.app subdomains.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extended.warning,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                FilledTonalButton(
                                    onClick = { viewModel.openModal(DesktopModal.CLOUD) },
                                    shape = ShapeDefaults.Small,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = colorScheme.tertiaryContainer,
                                        contentColor = colorScheme.onTertiaryContainer
                                    )
                                ) {
                                    Text("Sign In / Plans")
                                }
                            }
                        } else {
                            if (claimedSubdomains.isNotEmpty()) {
                                Text(
                                    text = "Your Claimed Addresses",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    claimedSubdomains.forEach { info ->
                                        val regionLabel = when (info.region) {
                                            "us-east" -> "US East"
                                            "eu-west" -> "EU West"
                                            "eu-central" -> "EU Central"
                                            "ap-southeast" -> "Asia Pacific"
                                            else -> info.region
                                        }
                                        FilterChip(
                                            selected = cloudSubdomain.equals(info.subdomain, ignoreCase = true) &&
                                                cloudDomain.equals(info.domain, ignoreCase = true),
                                            onClick = {
                                                cloudSubdomain = info.subdomain
                                                cloudRegion = info.region
                                                cloudDomain = info.domain
                                                didAutoFillClaimed = true
                                            },
                                            label = {
                                                Text(
                                                    text = "${info.hostname} ($regionLabel)",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = colorScheme.tertiaryContainer,
                                                selectedLabelColor = colorScheme.onTertiaryContainer,
                                                containerColor = colorScheme.surfaceContainerHigh,
                                                labelColor = colorScheme.onSurfaceVariant
                                            ),
                                            border = null
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = cloudSubdomain,
                                onValueChange = { raw ->
                                    cloudSubdomain = raw.lowercase(Locale.US)
                                        .filter { ch -> ch.isLetterOrDigit() || ch == '-' }
                                        .take(32)
                                },
                                label = { Text("Preferred Subdomain (.$cloudDomain)") },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Relay Region",
                                style = MaterialTheme.typography.labelMedium,
                                color = colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "us-east" to "US East",
                                    "eu-west" to "EU West",
                                    "eu-central" to "EU Central",
                                    "ap-southeast" to "Asia Pacific"
                                ).forEach { (id, label) ->
                                    FilterChip(
                                        selected = cloudRegion == id,
                                        onClick = { cloudRegion = id },
                                        label = { Text(label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = colorScheme.tertiaryContainer,
                                            selectedLabelColor = colorScheme.onTertiaryContainer,
                                            containerColor = colorScheme.surfaceContainerHigh,
                                            labelColor = colorScheme.onSurfaceVariant
                                        ),
                                        border = null
                                    )
                                }
                            }
                            Text(
                                text = "Domain",
                                style = MaterialTheme.typography.labelMedium,
                                color = colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "play.mineserve.app" to "play.mineserve.app",
                                    "playms.uk" to "playms.uk (Pro)"
                                ).forEach { (id, label) ->
                                    FilterChip(
                                        selected = cloudDomain == id,
                                        onClick = { cloudDomain = id },
                                        label = { Text(label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = colorScheme.tertiaryContainer,
                                            selectedLabelColor = colorScheme.onTertiaryContainer,
                                            containerColor = colorScheme.surfaceContainerHigh,
                                            labelColor = colorScheme.onSurfaceVariant
                                        ),
                                        border = null
                                    )
                                }
                            }
                            val activePanelUrl = (tunnelState as? DesktopTunnelState.Connected)?.panelUrl
                            if (!activePanelUrl.isNullOrBlank()) {
                                Surface(
                                    onClick = { viewModel.openUrlInBrowser(activePanelUrl) },
                                    shape = ShapeDefaults.Small,
                                    color = colorScheme.secondaryContainer,
                                    contentColor = colorScheme.onSecondaryContainer,
                                    border = null,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Cloud Web Panel: $activePanelUrl",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = monoFont,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    } else if (provider == TunnelProvider.PLAYIT) {
                        OutlinedTextField(
                            value = playitSecret,
                            onValueChange = { playitSecret = it },
                            label = { Text("Playit Secret (optional)") },
                            placeholder = { Text("Leave blank to claim interactively") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
                MineServePreferenceRow(
                    title = "Auto-Start Tunnel with Server",
                    checked = tunnelAutoStart,
                    onCheckedChange = { tunnelAutoStart = it },
                    icon = Icons.Rounded.Public
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    if (tunnelState is DesktopTunnelState.Connected ||
                        tunnelState is DesktopTunnelState.Connecting ||
                        tunnelState is DesktopTunnelState.Error
                    ) {
                        FilledTonalButton(
                            onClick = { viewModel.networkManager.stopTunnel(server.id) },
                            shape = ShapeDefaults.Medium,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = colorScheme.errorContainer,
                                contentColor = colorScheme.onErrorContainer
                            )
                        ) {
                            Text(if (tunnelState is DesktopTunnelState.Error) "Dismiss" else "Stop Tunnel")
                        }
                    }
                    Button(
                        onClick = {
                            val updatedCfg = server.tunnelConfig.copy(
                                provider = provider,
                                autoStart = tunnelAutoStart,
                                customRelayHost = customRelayHost.trim().ifBlank { "bore.pub" },
                                customRelayPort = customRelayPort.toIntOrNull() ?: 7835,
                                playitSecret = playitSecret.trim(),
                                cloudSubdomain = cloudSubdomain.trim().lowercase(Locale.US),
                                cloudRegion = cloudRegion,
                                cloudDomain = cloudDomain
                            )
                            val updated = server.copy(tunnelConfig = updatedCfg)
                            viewModel.serverRepository.updateServer(updated)
                            viewModel.networkManager.startTunnel(updated)
                            viewModel.showToast("Starting ${provider.displayName} tunnel...")
                        },
                        shape = ShapeDefaults.Medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.tertiary,
                            contentColor = colorScheme.onTertiary
                        )
                    ) {
                        Text("Save & Start Tunnel")
                    }
                }
            }

            MineServeSettingsGroup(
                title = "Router Port Forwarding (UPnP)",
                modifier = Modifier.weight(0.85f)
            ) {
                val pfStatusText = when (val s = pfState) {
                    is DesktopPortForwardState.Mapped -> "Mapped: ${s.directAddress} (${s.gatewayName})"
                    is DesktopPortForwardState.Discovering -> s.message
                    is DesktopPortForwardState.Failed -> "Failed: ${s.reason}"
                    is DesktopPortForwardState.Idle -> "Idle (not mapped)"
                }
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Router,
                            contentDescription = null,
                            tint = colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = pfStatusText,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            color = colorScheme.tertiary
                        )
                    }
                }
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Forwarding Protocol",
                        style = MaterialTheme.typography.labelLarge,
                        color = colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PortForwardProtocol.entries.forEach { proto ->
                            FilterChip(
                                selected = pfProtocol == proto,
                                onClick = { pfProtocol = proto },
                                label = { Text(proto.name) },
                                colors = chipColors,
                                border = null
                            )
                        }
                    }
                }
                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
                MineServePreferenceRow(
                    title = "Auto-Forward Port on Start",
                    checked = pfAutoForward,
                    onCheckedChange = { pfAutoForward = it }
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)
                ) {
                    FilledTonalButton(
                        onClick = { viewModel.networkManager.releasePortForward(server.id) },
                        shape = ShapeDefaults.Medium
                    ) {
                        Text("Release")
                    }
                    Button(
                        onClick = {
                            val updated = server.copy(
                                portForwardConfig = server.portForwardConfig.copy(
                                    autoForward = pfAutoForward,
                                    protocol = pfProtocol
                                )
                            )
                            viewModel.serverRepository.updateServer(updated)
                            viewModel.networkManager.startPortForward(updated)
                        },
                        shape = ShapeDefaults.Medium
                    ) {
                        Text("Map Port")
                    }
                }
            }
        }

        // Visual server.properties
        MineServeSettingsGroup(title = "server.properties & Gameplay") {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Server Display Name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = motd,
                        onValueChange = { motd = it },
                        label = { Text("MOTD") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it },
                        label = { Text("Port") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                        modifier = Modifier.width(120.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = maxPlayersText,
                        onValueChange = { maxPlayersText = it },
                        label = { Text("Max Players") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = viewDistText,
                        onValueChange = { viewDistText = it },
                        label = { Text("View Distance") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = simDistText,
                        onValueChange = { simDistText = it },
                        label = { Text("Sim Distance") },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = gamemode,
                        onValueChange = { gamemode = it },
                        label = { Text("Gamemode") },
                        singleLine = true,
                        modifier = Modifier.weight(1.1f)
                    )
                    OutlinedTextField(
                        value = difficulty,
                        onValueChange = { difficulty = it },
                        label = { Text("Difficulty") },
                        singleLine = true,
                        modifier = Modifier.weight(1.1f)
                    )
                }

                OutlinedTextField(
                    value = seed,
                    onValueChange = { seed = it },
                    label = { Text("Level Seed (optional)") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
            MineServePreferenceRow(title = "Online Mode (Mojang Auth)", checked = onlineMode, onCheckedChange = { onlineMode = it })
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
            MineServePreferenceRow(title = "Enforce Whitelist", checked = whitelist, onCheckedChange = { whitelist = it })
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
            MineServePreferenceRow(title = "PvP Enabled", checked = pvp, onCheckedChange = { pvp = it })
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
            MineServePreferenceRow(title = "Allow Flight", checked = allowFlight, onCheckedChange = { allowFlight = it })
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
            MineServePreferenceRow(title = "Enable Command Blocks", checked = commandBlocks, onCheckedChange = { commandBlocks = it })

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.End
            ) {
                Button(
                    onClick = {
                        val freshProps = viewModel.serverRepository.loadServerProperties(server.id)
                        val newPort = portText.toIntOrNull()?.coerceIn(1024, 65535) ?: server.port
                        val updatedSrv = server.copy(
                            name = name.trim().ifBlank { server.name },
                            port = newPort,
                            allocatedRamMb = ramMb,
                            javaVersion = javaVer,
                            autoStart = autoStart,
                            jvmArgs = jvmArgs.trim()
                        )
                        viewModel.serverRepository.updateServer(updatedSrv)
                        val updatedProps = freshProps.copy(
                            motd = motd,
                            serverPort = newPort,
                            maxPlayers = maxPlayersText.toIntOrNull() ?: freshProps.maxPlayers,
                            viewDistance = viewDistText.toIntOrNull() ?: freshProps.viewDistance,
                            simulationDistance = simDistText.toIntOrNull() ?: freshProps.simulationDistance,
                            gamemode = gamemode,
                            difficulty = difficulty,
                            levelSeed = seed,
                            onlineMode = onlineMode,
                            whiteList = whitelist,
                            pvp = pvp,
                            allowFlight = allowFlight,
                            enableCommandBlock = commandBlocks
                        )
                        viewModel.serverRepository.saveServerProperties(server.id, updatedProps)
                        viewModel.showToast("Saved settings and server.properties")
                    },
                    shape = ShapeDefaults.Medium
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save Configuration")
                }
            }
        }

        // Version Upgrader & Proxy Loopback Binding
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
            MineServeSettingsGroup(
                title = "In-Place Version & Build Upgrader",
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    var checkingBuild by remember(server.id, server.version, server.serverBuild) { mutableStateOf(false) }
                    var updatingBuild by remember(server.id, server.version, server.serverBuild) { mutableStateOf(false) }
                    var latestBuildInfo by remember(server.id, server.version, server.serverBuild) { mutableStateOf<ServerBuildInfo?>(null) }
                    var backupBeforeBuildUpdate by remember(server.id) { mutableStateOf(true) }

                    Text(
                        text = "Current: ${server.type.displayName} ${server.version} (Build: ${server.serverBuild ?: "standard"}). Automatically creates a backup before upgrading.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )

                    if (viewModel.softwareManager.supportsBuildUpdates(server.type)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    checkingBuild = true
                                    viewModel.scope.launch {
                                        try {
                                            val info = viewModel.softwareManager.checkForBuildUpdate(server)
                                            latestBuildInfo = info
                                            if (info == null) {
                                                viewModel.showToast("Could not resolve latest build for ${server.type.displayName} ${server.version}")
                                            } else if (info.isUpdateAvailable) {
                                                viewModel.showToast("New build available: ${info.latestBuild}")
                                            } else {
                                                viewModel.showToast("Already on latest build (${info.latestBuild})")
                                            }
                                        } finally {
                                            checkingBuild = false
                                        }
                                    }
                                },
                                enabled = !checkingBuild && !updatingBuild && !upgrading,
                                shape = ShapeDefaults.Small
                            ) {
                                Text(if (checkingBuild) "Checking..." else "Check Latest Build")
                            }

                            latestBuildInfo?.let { info ->
                                if (info.isUpdateAvailable) {
                                    Text(
                                        text = "Build ${info.latestBuild} available (current: ${info.currentBuild ?: "unknown"})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.primary
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Checkbox(
                                            checked = backupBeforeBuildUpdate,
                                            onCheckedChange = { backupBeforeBuildUpdate = it }
                                        )
                                        Text("Create backup first", style = MaterialTheme.typography.bodySmall)
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            if (viewModel.processManager.isServerRunning(server.id)) {
                                                viewModel.showToast("Stop the server before updating builds.")
                                                return@FilledTonalButton
                                            }
                                            updatingBuild = true
                                            viewModel.scope.launch {
                                                try {
                                                    val ok = viewModel.softwareManager.updateServerBuild(
                                                        server = server,
                                                        buildInfo = info,
                                                        createBackup = backupBeforeBuildUpdate,
                                                        processManager = viewModel.processManager
                                                    ) { msg, _ ->
                                                        viewModel.showToast(msg)
                                                    }
                                                    if (ok) {
                                                        latestBuildInfo = info.copy(
                                                            currentBuild = info.latestBuild,
                                                            isUpdateAvailable = false
                                                        )
                                                        viewModel.showToast("Updated to build ${info.latestBuild}")
                                                    } else {
                                                        viewModel.showToast("Build update failed")
                                                    }
                                                } finally {
                                                    updatingBuild = false
                                                }
                                            }
                                        },
                                        enabled = !updatingBuild && !checkingBuild && !upgrading,
                                        shape = ShapeDefaults.Small
                                    ) {
                                        Text(if (updatingBuild) "Updating..." else "Update Build")
                                    }
                                } else {
                                    Text(
                                        text = "Up to date on build ${info.latestBuild}.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = targetVersion,
                            onValueChange = { targetVersion = it },
                            label = { Text("Target Version (e.g. ${availableVersions.firstOrNull() ?: server.version})") },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (viewModel.processManager.isServerRunning(server.id)) {
                                    viewModel.showToast("Stop the server before upgrading.")
                                    return@Button
                                }
                                upgrading = true
                                viewModel.scope.launch {
                                    try {
                                        val ok = viewModel.softwareManager.upgradeServerVersion(
                                            server = server,
                                            newVersion = targetVersion.trim(),
                                            createBackup = true,
                                            processManager = viewModel.processManager
                                        ) { msg, _ ->
                                            viewModel.showToast(msg)
                                        }
                                        if (ok) {
                                            val newJava = determineJavaVersion(targetVersion.trim(), server.type)
                                            viewModel.showToast("Upgraded to ${server.type.displayName} $targetVersion (Java $newJava)")
                                        } else {
                                            viewModel.showToast("Upgrade failed for ${server.type.displayName} $targetVersion")
                                        }
                                    } finally {
                                        upgrading = false
                                    }
                                }
                            },
                            enabled = !upgrading,
                            shape = ShapeDefaults.Medium
                        ) {
                            Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (upgrading) "Upgrading..." else "Backup & Upgrade")
                        }
                    }
                }
            }

            MineServeSettingsGroup(
                title = if (server.type.isProxy) "Proxy Routing" else "Proxy Backend Loopback",
                modifier = Modifier.weight(1f)
            ) {
                var loopbackOnly by remember(server.id) {
                    mutableStateOf(viewModel.serverRepository.loadServerProperties(server.id).serverIp.trim() == "127.0.0.1")
                }
                if (server.type.isProxy) {
                    val allServers by viewModel.serverRepository.servers.collectAsState()
                    val candidates = remember(allServers, server.id) {
                        allServers.filter { it.id != server.id && !it.type.isProxy }
                    }
                    var proxyOnlineMode by remember(server.id, server.proxyConfig) { mutableStateOf(server.proxyConfig.onlineMode) }
                    var routes by remember(server.id, server.proxyConfig) { mutableStateOf(server.proxyConfig.routes) }
                    var selectedBackendId by remember(candidates) { mutableStateOf(candidates.firstOrNull()?.id.orEmpty()) }
                    var aliasInput by remember(server.id) { mutableStateOf("") }
                    var backendMenuOpen by remember { mutableStateOf(false) }

                    MineServePreferenceRow(
                        title = "Proxy Online Mode",
                        subtitle = "Authenticate connecting players with Mojang on the proxy",
                        checked = proxyOnlineMode,
                        onCheckedChange = { proxyOnlineMode = it }
                    )
                    HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (routes.isEmpty()) {
                            Text(
                                text = "No backend servers linked yet. Add a backend server below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        } else {
                            routes.forEachIndexed { idx, r ->
                                val target = candidates.firstOrNull { it.id == r.targetServerId }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = r.alias,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = monoFont),
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${target?.name ?: r.targetServerId} -> ${r.host}:${target?.port ?: r.port}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { routes = routes.toMutableList().also { it.removeAt(idx) } }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove route", tint = colorScheme.error)
                                    }
                                }
                            }
                        }

                        if (candidates.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    val chosen = candidates.firstOrNull { it.id == selectedBackendId } ?: candidates.first()
                                    OutlinedButton(
                                        onClick = { backendMenuOpen = true },
                                        shape = ShapeDefaults.Small,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("${chosen.name} (:${chosen.port})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    DropdownMenu(expanded = backendMenuOpen, onDismissRequest = { backendMenuOpen = false }) {
                                        candidates.forEach { b ->
                                            DropdownMenuItem(
                                                text = { Text("${b.name} (${b.type.displayName} :${b.port})") },
                                                onClick = {
                                                    selectedBackendId = b.id
                                                    if (aliasInput.isBlank()) {
                                                        aliasInput = com.devwithzachary.mineserve.desktop.DesktopProxyConfigWriter.sanitizeProxyAlias(b.name)
                                                    }
                                                    backendMenuOpen = false
                                                }
                                            )
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = aliasInput,
                                    onValueChange = { aliasInput = it },
                                    label = { Text("Alias") },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = monoFont),
                                    modifier = Modifier.width(120.dp)
                                )
                                FilledTonalButton(
                                    onClick = {
                                        val chosen = candidates.firstOrNull { it.id == selectedBackendId } ?: return@FilledTonalButton
                                        val cleanAlias = com.devwithzachary.mineserve.desktop.DesktopProxyConfigWriter.sanitizeProxyAlias(
                                            aliasInput.ifBlank { chosen.name }
                                        )
                                        routes = routes.filterNot { it.targetServerId == chosen.id || it.alias == cleanAlias } +
                                            ProxyRoute(
                                                alias = cleanAlias,
                                                targetServerId = chosen.id,
                                                host = "127.0.0.1",
                                                port = chosen.port
                                            )
                                        aliasInput = ""
                                    },
                                    shape = ShapeDefaults.Small
                                ) {
                                    Text("+ Add")
                                }
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Button(
                                onClick = {
                                    val nextCfg = server.proxyConfig.copy(
                                        onlineMode = proxyOnlineMode,
                                        routes = routes,
                                        tryOrder = routes.map { it.alias }
                                    )
                                    com.devwithzachary.mineserve.desktop.DesktopProxyConfigWriter.saveAndApplyProxyConfig(
                                        proxyServer = server,
                                        cfg = nextCfg,
                                        serverRepository = viewModel.serverRepository
                                    )
                                    viewModel.showToast("Generated ${if (server.type == ServerType.VELOCITY) "velocity.toml" else "config.yml"} & bound backends to 127.0.0.1")
                                },
                                shape = ShapeDefaults.Medium
                            ) {
                                Text("Save & Generate Config")
                            }
                        }
                    }
                } else {
                    MineServePreferenceRow(
                        title = "Bind strictly to 127.0.0.1",
                        subtitle = "Allows only local Velocity/BungeeCord proxies on this host to connect (sets online-mode=false)",
                        checked = loopbackOnly,
                        onCheckedChange = { checked ->
                            loopbackOnly = checked
                            if (checked) onlineMode = false
                            val currentProps = viewModel.serverRepository.loadServerProperties(server.id)
                            viewModel.serverRepository.saveServerProperties(
                                server.id,
                                currentProps.copy(
                                    serverIp = if (checked) "127.0.0.1" else "",
                                    onlineMode = if (checked) false else currentProps.onlineMode
                                )
                            )
                            viewModel.showToast(
                                if (checked) "Bound backend to 127.0.0.1 (online-mode=false)" else "Cleared 127.0.0.1 loopback binding"
                            )
                        },
                        icon = Icons.Rounded.Lan
                    )
                }
            }
        }

        // Danger Zone
        MineServeCard(
            containerColor = colorScheme.errorContainer.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = colorScheme.error,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Danger Zone: Delete Server",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colorScheme.error
                        )
                        Text(
                            text = "Permanently deletes ${server.name} and all world files on disk.",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }
                Button(
                    onClick = { showDeleteDialog = true },
                    shape = ShapeDefaults.Medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.error,
                        contentColor = colorScheme.onError
                    )
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete Server")
                }
            }
        }
    }
}

