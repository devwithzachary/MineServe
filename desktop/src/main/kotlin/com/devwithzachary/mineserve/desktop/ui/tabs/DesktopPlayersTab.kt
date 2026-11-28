package com.devwithzachary.mineserve.desktop.ui.tabs

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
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
import com.devwithzachary.mineserve.desktop.DesktopPortForwardState
import com.devwithzachary.mineserve.desktop.DesktopTunnelState
import com.devwithzachary.mineserve.desktop.ui.DesktopModal
import com.devwithzachary.mineserve.desktop.ui.DesktopViewModel
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ProxyRoute
import com.devwithzachary.mineserve.model.ScheduleFrequency
import com.devwithzachary.mineserve.model.ScheduledTask
import com.devwithzachary.mineserve.model.ScheduledTaskType
import com.devwithzachary.mineserve.model.ServerMetrics
import com.devwithzachary.mineserve.model.ServerPlayerLists
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.model.TunnelProvider
import com.devwithzachary.mineserve.model.determineJavaVersion
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

private enum class DesktopPlayerFilter(val label: String) {
    ONLINE("Online"),
    OPERATORS("Operators"),
    WHITELISTED("Whitelisted"),
    BANNED("Banned")
}

private data class DesktopPlayerRowItem(
    val title: String,
    val subtitle: String,
    val isOp: Boolean = false,
    val isOnline: Boolean = false,
    val isBanned: Boolean = false,
    val isIpBan: Boolean = false
)

private data class PendingPlayerAction(
    val username: String,
    val actionTitle: String,
    val commandPrefix: String,
    val message: String,
    val isDestructive: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopPlayersTab(
    viewModel: DesktopViewModel,
    server: MinecraftServer,
    metrics: ServerMetrics?
) {
    val colorScheme = MaterialTheme.colorScheme
    val extended = LocalMineServeColors.current
    val monoFont = LocalMineServeMonoFontFamily.current

    var searchQuery by remember { mutableStateOf("") }
    var targetPlayer by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(DesktopPlayerFilter.ONLINE) }
    var playerLists by remember(server.id) { mutableStateOf(ServerPlayerLists()) }
    var pendingAction by remember { mutableStateOf<PendingPlayerAction?>(null) }

    val onlinePlayers = metrics?.onlinePlayers ?: emptyList()

    LaunchedEffect(server.id, onlinePlayers.size) {
        playerLists = viewModel.loadPlayerLists(server.id)
    }

    pendingAction?.let { action ->
        MineServeDialog(
            onDismissRequest = { pendingAction = null },
            title = action.actionTitle,
            confirmLabel = "Confirm",
            isDestructive = action.isDestructive,
            icon = if (action.isDestructive) Icons.Rounded.Block else Icons.Rounded.Shield,
            onConfirm = {
                viewModel.processManager.sendCommand(server.id, "${action.commandPrefix} ${action.username}")
                viewModel.showToast("Sent: ${action.commandPrefix} ${action.username}")
                playerLists = viewModel.loadPlayerLists(server.id)
                pendingAction = null
            }
        ) {
            Text(
                text = action.message,
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }
    }

    val opNames = remember(playerLists) { playerLists.ops.map { it.name.lowercase(Locale.US) }.toSet() }
    val rows: List<DesktopPlayerRowItem> = remember(activeFilter, onlinePlayers, playerLists, searchQuery) {
        val base = when (activeFilter) {
            DesktopPlayerFilter.ONLINE -> onlinePlayers.map { player ->
                DesktopPlayerRowItem(
                    title = player,
                    subtitle = "Connected now",
                    isOp = player.lowercase(Locale.US) in opNames,
                    isOnline = true
                )
            }
            DesktopPlayerFilter.OPERATORS -> playerLists.ops.map { op ->
                DesktopPlayerRowItem(
                    title = op.name,
                    subtitle = "Level ${op.level} - ${op.uuid.ifBlank { "Offline UUID" }}",
                    isOp = true
                )
            }
            DesktopPlayerFilter.WHITELISTED -> playerLists.whitelist.map { w ->
                DesktopPlayerRowItem(
                    title = w.name,
                    subtitle = w.uuid.ifBlank { "Whitelisted player" },
                    isOp = w.name.lowercase(Locale.US) in opNames
                )
            }
            DesktopPlayerFilter.BANNED -> playerLists.bannedPlayers.map { b ->
                DesktopPlayerRowItem(
                    title = b.name,
                    subtitle = "${b.uuid.ifBlank { "Banned" }} - ${b.reason}",
                    isBanned = true
                )
            } + playerLists.bannedIps.map { ip ->
                DesktopPlayerRowItem(
                    title = ip.ip,
                    subtitle = "IP Ban - ${ip.reason}",
                    isBanned = true,
                    isIpBan = true
                )
            }
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) base else base.filter {
            it.title.contains(q, ignoreCase = true) || it.subtitle.contains(q, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Quick Player Command Bar
        MineServeCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Player Administration & Access Control",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = targetPlayer,
                    onValueChange = { targetPlayer = it },
                    placeholder = { Text("Username or IP...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.width(280.dp)
                )
                listOf(
                    Triple("OP", "op", false),
                    Triple("De-OP", "deop", false),
                    Triple("Whitelist", "whitelist add", false),
                    Triple("Kick", "kick", true),
                    Triple("Ban", "ban", true),
                    Triple("Pardon", "pardon", false)
                ).forEach { (label, cmdPrefix, destructive) ->
                    FilledTonalButton(
                        onClick = {
                            val p = targetPlayer.trim()
                            if (p.isNotEmpty()) {
                                if (destructive) {
                                    pendingAction = PendingPlayerAction(
                                        username = p,
                                        actionTitle = "$label $p?",
                                        commandPrefix = cmdPrefix,
                                        message = "Run '$cmdPrefix $p' on ${server.name}?",
                                        isDestructive = true
                                    )
                                } else {
                                    viewModel.processManager.sendCommand(server.id, "$cmdPrefix $p")
                                    viewModel.showToast("Sent: $cmdPrefix $p")
                                }
                            }
                        },
                        shape = ShapeDefaults.Small,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = if (destructive) colorScheme.errorContainer else colorScheme.surfaceContainerHigh,
                            contentColor = if (destructive) colorScheme.onErrorContainer else colorScheme.onSurface
                        )
                    ) {
                        Text(label, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Search + Filter Chips + Roster Table
        MineServeCard(modifier = Modifier.fillMaxWidth().weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopPlayerFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = activeFilter == filter,
                            onClick = { activeFilter = filter },
                            label = { Text(filter.label) },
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
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search roster...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier.width(260.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (rows.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    MineServeEmptyState(
                        icon = Icons.Rounded.People,
                        title = "No ${activeFilter.label} Players",
                        supportingText = if (searchQuery.isNotBlank()) {
                            "No players match \"$searchQuery\"."
                        } else {
                            "Players in this category will appear here."
                        }
                    )
                }
            } else {
                MineServeTableContainer(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        rows.forEachIndexed { idx, row ->
                            MineServeTableRow(
                                showDivider = idx < rows.lastIndex,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                // Player Avatar Squircle
                                Surface(
                                    shape = ShapeDefaults.Small,
                                    color = if (row.isOp) extended.warningContainer else colorScheme.secondaryContainer,
                                    contentColor = if (row.isOp) extended.onWarningContainer else colorScheme.onSecondaryContainer,
                                    border = null,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = row.title.take(1).uppercase(Locale.US),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = row.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorScheme.onSurface
                                        )
                                        if (row.isOp) {
                                            Surface(
                                                shape = ShapeDefaults.Small,
                                                color = extended.warningContainer,
                                                contentColor = extended.onWarningContainer,
                                                border = null
                                            ) {
                                                Text(
                                                    text = "OP",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    MineServeTableMonoText(
                                        text = row.subtitle,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (row.isBanned) {
                                        FilledTonalButton(
                                            onClick = {
                                                val cmd = if (row.isIpBan) "pardon-ip" else "pardon"
                                                pendingAction = PendingPlayerAction(
                                                    username = row.title,
                                                    actionTitle = "Pardon ${row.title}?",
                                                    commandPrefix = cmd,
                                                    message = "Remove ban for ${row.title}?",
                                                    isDestructive = false
                                                )
                                            },
                                            shape = ShapeDefaults.Small
                                        ) {
                                            Text("Pardon")
                                        }
                                    } else {
                                        FilledTonalButton(
                                            onClick = {
                                                val cmd = if (row.isOp) "deop" else "op"
                                                viewModel.processManager.sendCommand(server.id, "$cmd ${row.title}")
                                                viewModel.showToast("Sent: $cmd ${row.title}")
                                            },
                                            shape = ShapeDefaults.Small
                                        ) {
                                            Text(if (row.isOp) "De-OP" else "OP")
                                        }
                                        if (activeFilter == DesktopPlayerFilter.WHITELISTED) {
                                            FilledTonalButton(
                                                onClick = {
                                                    viewModel.processManager.sendCommand(server.id, "whitelist remove ${row.title}")
                                                    viewModel.showToast("Removed ${row.title} from whitelist")
                                                },
                                                shape = ShapeDefaults.Small
                                            ) {
                                                Text("Unwhitelist")
                                            }
                                        } else {
                                            FilledTonalButton(
                                                onClick = {
                                                    viewModel.processManager.sendCommand(server.id, "whitelist add ${row.title}")
                                                    viewModel.showToast("Whitelisted ${row.title}")
                                                },
                                                shape = ShapeDefaults.Small
                                            ) {
                                                Text("Whitelist")
                                            }
                                        }
                                        if (row.isOnline) {
                                            FilledTonalButton(
                                                onClick = {
                                                    pendingAction = PendingPlayerAction(
                                                        username = row.title,
                                                        actionTitle = "Kick ${row.title}?",
                                                        commandPrefix = "kick",
                                                        message = "Disconnect ${row.title} from ${server.name}?",
                                                        isDestructive = true
                                                    )
                                                },
                                                shape = ShapeDefaults.Small,
                                                colors = ButtonDefaults.filledTonalButtonColors(
                                                    containerColor = extended.warningContainer,
                                                    contentColor = extended.onWarningContainer
                                                )
                                            ) {
                                                Text("Kick")
                                            }
                                        }
                                        FilledTonalButton(
                                            onClick = {
                                                pendingAction = PendingPlayerAction(
                                                    username = row.title,
                                                    actionTitle = "Ban ${row.title}?",
                                                    commandPrefix = "ban",
                                                    message = "Permanently ban ${row.title} from ${server.name}?",
                                                    isDestructive = true
                                                )
                                            },
                                            shape = ShapeDefaults.Small,
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = colorScheme.errorContainer,
                                                contentColor = colorScheme.onErrorContainer
                                            )
                                        ) {
                                            Text("Ban")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

