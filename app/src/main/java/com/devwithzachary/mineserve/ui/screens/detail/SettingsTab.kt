package com.devwithzachary.mineserve.ui.screens.detail

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.devwithzachary.mineserve.BuildConfig
import com.devwithzachary.mineserve.R
import com.devwithzachary.mineserve.cloud.CloudAccountState
import com.devwithzachary.mineserve.cloud.CloudPricing
import com.devwithzachary.mineserve.cloud.MineServeCloudManager
import com.devwithzachary.mineserve.designsystem.components.MineServePreferenceRow
import com.devwithzachary.mineserve.designsystem.components.MineServeSettingsGroup
import com.devwithzachary.mineserve.designsystem.components.MineServeTableMonoText
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeColors
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.engine.PRootEngine
import com.devwithzachary.mineserve.engine.ProxyNetworkManager
import com.devwithzachary.mineserve.model.DiscordWebhookConfig
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ProxyRoute
import com.devwithzachary.mineserve.model.ServerBuildInfo
import com.devwithzachary.mineserve.model.ServerProperties
import com.devwithzachary.mineserve.model.ServerStatus
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.model.TunnelProvider
import com.devwithzachary.mineserve.net.discord.DiscordWebhookClient
import com.devwithzachary.mineserve.net.portforward.PortForwardManager
import com.devwithzachary.mineserve.net.portforward.PortForwardState
import com.devwithzachary.mineserve.repository.ServerRepository
import com.devwithzachary.mineserve.ui.components.RamSlider
import com.devwithzachary.mineserve.ui.components.ServerSoftwareCard
import com.devwithzachary.mineserve.ui.theme.LayoutManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsTab(
    server: MinecraftServer,
    allServers: List<MinecraftServer> = emptyList(),
    status: ServerStatus = ServerStatus.STOPPED,
    initialProperties: ServerProperties,
    onSaveProperties: (ServerProperties) -> Unit,
    onSaveServer: (MinecraftServer) -> Unit = {},
    onCheckForUpdate: suspend (MinecraftServer) -> ServerBuildInfo? = { null },
    onFetchVersions: suspend (ServerType) -> List<String> = { emptyList() },
    onUpdateBuild: (createBackup: Boolean, onProgress: (String, Int) -> Unit, onComplete: (Boolean) -> Unit) -> Unit = { _, _, _ -> },
    onUpgradeVersion: (newVersion: String, createBackup: Boolean, onProgress: (String, Int) -> Unit, onComplete: (Boolean) -> Unit) -> Unit = { _, _, _, _ -> },
    cloudAccountState: CloudAccountState = CloudAccountState(),
    onOpenCloudPortal: () -> Unit = {},
    onRefreshCloudAccount: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isInspection = LocalInspectionMode.current
    val scope = rememberCoroutineScope()
    val extColors = LocalMineServeColors.current
    val monoFont = LocalMineServeMonoFontFamily.current

    // Visual editor state
    var props by remember(initialProperties) { mutableStateOf(initialProperties) }
    var motd by remember(props.motd) { mutableStateOf(props.motd) }
    var gamemode by remember(props.gamemode) { mutableStateOf(props.gamemode) }
    var difficulty by remember(props.difficulty) { mutableStateOf(props.difficulty) }
    var pvp by remember(props.pvp) { mutableStateOf(props.pvp) }
    var hardcore by remember(props.hardcore) { mutableStateOf(props.hardcore) }
    var onlineMode by remember(props.onlineMode) { mutableStateOf(props.onlineMode) }
    var whitelist by remember(props.whiteList) { mutableStateOf(props.whiteList) }
    var allowFlight by remember(props.allowFlight) { mutableStateOf(props.allowFlight) }
    var allowNether by remember(props.allowNether) { mutableStateOf(props.allowNether) }
    var maxPlayers by remember(props.maxPlayers) { mutableIntStateOf(props.maxPlayers) }
    var viewDistance by remember(props.viewDistance) { mutableIntStateOf(props.viewDistance) }
    var simulationDistance by remember(props.simulationDistance) { mutableIntStateOf(props.simulationDistance) }
    var levelSeed by remember(props.levelSeed) { mutableStateOf(props.levelSeed) }
    var visualSavedMessage by remember { mutableStateOf<String?>(null) }
    var currentRamMb by remember(server.allocatedRamMb) { mutableIntStateOf(server.allocatedRamMb) }

    var ramSavedMessage by remember { mutableStateOf<String?>(null) }

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        labelColor = MaterialTheme.colorScheme.onSurface
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = LayoutManager.screenHorizontalPadding, vertical = LayoutManager.screenVerticalPadding)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Section: Server Software & Version Management
        ServerSoftwareCard(
            server = server,
            status = status,
            onCheckForUpdate = onCheckForUpdate,
            onFetchVersions = onFetchVersions,
            onUpdateBuild = onUpdateBuild,
            onUpgradeVersion = onUpgradeVersion,
            onUpdateJavaVersion = { newJava ->
                onSaveServer(server.copy(javaVersion = newJava))
            }
        )

        // Section: Server Memory & RAM Allocation (JVM heap only)
        if (!server.type.isBedrockNative) {
            MineServeSettingsGroup(title = stringResource(R.string.settings_ram_section_title)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Memory,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "${currentRamMb} MB",
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = monoFont,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                val updated = server.copy(allocatedRamMb = currentRamMb)
                                onSaveServer(updated)
                                ramSavedMessage = context.getString(R.string.settings_ram_saved)
                                scope.launch {
                                    delay(2000)
                                    ramSavedMessage = null
                                }
                            },
                            enabled = currentRamMb != server.allocatedRamMb || ramSavedMessage != null,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            shape = ShapeDefaults.Small
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.settings_ram_save_button), fontWeight = FontWeight.SemiBold)
                        }
                    }

                    AnimatedVisibility(visible = ramSavedMessage != null) {
                        SavedBanner(message = ramSavedMessage ?: "")
                    }

                    if (status == ServerStatus.RUNNING || status == ServerStatus.STARTING) {
                        Surface(
                            shape = ShapeDefaults.Small,
                            color = extColors.warningContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Info,
                                    contentDescription = null,
                                    tint = extColors.onWarningContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.settings_ram_running_restart_notice),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = extColors.onWarningContainer
                                )
                            }
                        }
                    }

                    RamSlider(
                        allocatedMb = currentRamMb,
                        onValueChange = { currentRamMb = it },
                        showTitle = false
                    )
                }
            }
        }

        // Section: Server Properties (Visual Editor)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.settings_tab_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Button(
                onClick = {
                    val updated = props.copy(
                        motd = motd,
                        gamemode = gamemode,
                        difficulty = difficulty,
                        pvp = pvp,
                        hardcore = hardcore,
                        onlineMode = onlineMode,
                        whiteList = whitelist,
                        allowFlight = allowFlight,
                        allowNether = allowNether,
                        maxPlayers = maxPlayers,
                        viewDistance = viewDistance,
                        simulationDistance = simulationDistance,
                        levelSeed = levelSeed
                    )
                    props = updated
                    onSaveProperties(updated)
                    visualSavedMessage = context.getString(R.string.settings_saved_visual)
                    scope.launch {
                        delay(2000)
                        visualSavedMessage = null
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = ShapeDefaults.Small
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.settings_tab_save), fontWeight = FontWeight.SemiBold)
            }
        }

        AnimatedVisibility(visible = visualSavedMessage != null) {
            SavedBanner(message = visualSavedMessage ?: "")
        }

        // MOTD Card
        MineServeSettingsGroup(title = stringResource(R.string.settings_motd_label)) {
            Column(modifier = Modifier.padding(16.dp)) {
                OutlinedTextField(
                    value = motd,
                    onValueChange = { motd = it },
                    placeholder = { Text(stringResource(R.string.settings_motd_placeholder)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Gameplay Settings Group
        MineServeSettingsGroup(title = stringResource(R.string.settings_section_gameplay)) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.settings_gamemode),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("survival", "creative", "adventure", "spectator").forEach { mode ->
                            FilterChip(
                                selected = gamemode == mode,
                                onClick = { gamemode = mode },
                                label = { Text(mode.replaceFirstChar { it.uppercase() }) },
                                border = null,
                                colors = chipColors
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.settings_difficulty),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("peaceful", "easy", "normal", "hard").forEach { diff ->
                            FilterChip(
                                selected = difficulty == diff,
                                onClick = { difficulty = diff },
                                label = { Text(diff.replaceFirstChar { it.uppercase() }) },
                                border = null,
                                colors = chipColors
                            )
                        }
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            MineServePreferenceRow(
                title = stringResource(R.string.settings_pvp),
                checked = pvp,
                onCheckedChange = { pvp = it },
                icon = Icons.Rounded.SportsEsports
            )
            if (!server.type.isBedrockNative) {
                MineServePreferenceRow(
                    title = stringResource(R.string.settings_hardcore),
                    checked = hardcore,
                    onCheckedChange = { hardcore = it }
                )
                MineServePreferenceRow(
                    title = stringResource(R.string.settings_allow_flight),
                    checked = allowFlight,
                    onCheckedChange = { allowFlight = it }
                )
                MineServePreferenceRow(
                    title = stringResource(R.string.settings_allow_nether),
                    checked = allowNether,
                    onCheckedChange = { allowNether = it }
                )
            }
        }

        // Security & Networking Group
        MineServeSettingsGroup(title = stringResource(R.string.settings_section_security)) {
            MineServePreferenceRow(
                title = stringResource(R.string.settings_online_mode),
                checked = onlineMode,
                onCheckedChange = { onlineMode = it },
                icon = Icons.Rounded.Security
            )
            MineServePreferenceRow(
                title = stringResource(R.string.settings_whitelist_only),
                checked = whitelist,
                onCheckedChange = { whitelist = it }
            )
        }

        // World & Sizing Group
        MineServeSettingsGroup(title = stringResource(R.string.settings_section_world)) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = maxPlayers.toString(),
                        onValueChange = { maxPlayers = it.toIntOrNull() ?: maxPlayers },
                        label = { Text(stringResource(R.string.settings_max_players)) },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = monoFont),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = viewDistance.toString(),
                        onValueChange = { viewDistance = it.toIntOrNull() ?: viewDistance },
                        label = { Text(stringResource(R.string.settings_view_distance)) },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = monoFont),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = simulationDistance.toString(),
                        onValueChange = { simulationDistance = it.toIntOrNull() ?: simulationDistance },
                        label = { Text(stringResource(R.string.settings_sim_distance)) },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = monoFont),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = levelSeed,
                        onValueChange = { levelSeed = it },
                        label = { Text(stringResource(R.string.settings_level_seed_label)) },
                        placeholder = { Text(stringResource(R.string.settings_level_seed_placeholder)) },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = monoFont),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        SettingsPortForwardingSection(server = server, onSaveServer = onSaveServer)
        SettingsTunnelingSection(
            server = server,
            cloudAccountState = cloudAccountState,
            onOpenCloudPortal = onOpenCloudPortal,
            onRefreshCloudAccount = onRefreshCloudAccount,
            onSaveServer = onSaveServer
        )
        SettingsProxyNetworkSection(
            server = server,
            allServers = allServers,
            props = props,
            onPropsChange = { props = it },
            onSaveProperties = onSaveProperties,
            onSaveServer = onSaveServer
        )
        SettingsDiscordWebhookSection(server = server, onSaveServer = onSaveServer)

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun SavedBanner(message: String) {
    Surface(
        shape = ShapeDefaults.Small,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun SettingSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@com.devwithzachary.mineserve.ui.preview.MineServeTabPreviews
@Composable
private fun SettingsTabPreview() {
    com.devwithzachary.mineserve.ui.preview.MineServePreviewContainer {
        SettingsTab(
            server = com.devwithzachary.mineserve.ui.preview.MineServePreviewFixtures.runningPaperServer,
            allServers = com.devwithzachary.mineserve.ui.preview.MineServePreviewFixtures.sampleServers,
            status = ServerStatus.RUNNING,
            initialProperties = com.devwithzachary.mineserve.ui.preview.MineServePreviewFixtures.sampleProperties,
            onSaveProperties = {},
            cloudAccountState = com.devwithzachary.mineserve.ui.preview.MineServePreviewFixtures.sampleCloudLinkedState
        )
    }
}
