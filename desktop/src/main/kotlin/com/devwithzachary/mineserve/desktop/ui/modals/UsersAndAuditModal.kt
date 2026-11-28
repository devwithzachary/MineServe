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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UsersAndAuditModal(viewModel: DesktopViewModel) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }

    val allServers by viewModel.serverRepository.servers.collectAsState()
    var activeTab by remember { mutableIntStateOf(0) } // 0: Users & Roles, 1: Audit Log
    var users by remember { mutableStateOf(viewModel.userRepository.listUsers()) }
    val auditEntries = remember(users) { viewModel.userRepository.getAuditLog(150) }
    var newUsername by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var newRole by remember { mutableStateOf(UserRole.ADMIN) }
    var restrictServers by remember { mutableStateOf(false) }
    var selectedServerIds by remember { mutableStateOf(setOf<String>()) }
    var auditQuery by remember { mutableStateOf("") }
    var pendingDeleteUserId by remember { mutableStateOf<Pair<String, String>?>(null) }

    pendingDeleteUserId?.let { (id, uname) ->
        MineServeDialog(
            onDismissRequest = { pendingDeleteUserId = null },
            title = "Remove User $uname?",
            confirmLabel = "Remove",
            isDestructive = true,
            icon = Icons.Rounded.Delete,
            onConfirm = {
                viewModel.userRepository.deleteUser(id)
                users = viewModel.userRepository.listUsers()
                pendingDeleteUserId = null
                viewModel.showToast("Removed user $uname")
            }
        ) {
            Text(
                text = "Revokes Web Remote Admin access and active sessions for $uname.",
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant
            )
        }
    }

    DesktopM3ModalSurface(width = 840.dp, height = 620.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Users & Audit",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = { viewModel.openModal(DesktopModal.NONE) }) {
                Icon(Icons.Rounded.Close, contentDescription = "Close")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            listOf(
                0 to "Users & Roles (${users.size})",
                1 to "Audit Log (${auditEntries.size})"
            ).forEachIndexed { index, (idx, label) ->
                SegmentedButton(
                    selected = activeTab == idx,
                    onClick = { activeTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = colorScheme.secondaryContainer,
                        activeContentColor = colorScheme.onSecondaryContainer,
                        inactiveContainerColor = colorScheme.surfaceContainer,
                        inactiveContentColor = colorScheme.onSurfaceVariant,
                        activeBorderColor = colorScheme.outlineVariant,
                        inactiveBorderColor = colorScheme.outlineVariant
                    )
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (activeTab == 0) {
            MineServeCard(
                containerColor = colorScheme.surfaceContainer,
                shape = ShapeDefaults.Large,
                contentPadding = PaddingValues(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newUsername,
                            onValueChange = { newUsername = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.width(170.dp)
                        )
                        OutlinedTextField(
                            value = newPassword,
                            onValueChange = { newPassword = it },
                            label = { Text("Password", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text("Min 6 chars", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.width(200.dp)
                        )
                        listOf(UserRole.ADMIN, UserRole.MODERATOR, UserRole.VIEWER).forEach { r ->
                            FilterChip(
                                selected = newRole == r,
                                onClick = { newRole = r },
                                label = { Text(r.displayName) },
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

                    if (newRole != UserRole.OWNER) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { restrictServers = !restrictServers }
                        ) {
                            Checkbox(
                                checked = restrictServers,
                                onCheckedChange = { restrictServers = it }
                            )
                            Text(
                                text = "Restrict access to specific servers only",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurface
                            )
                        }
                        if (restrictServers) {
                            if (allServers.isEmpty()) {
                                Text(
                                    text = "No servers created yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            } else {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    allServers.forEach { srv ->
                                        val selected = selectedServerIds.contains(srv.id)
                                        FilterChip(
                                            selected = selected,
                                            onClick = {
                                                selectedServerIds = if (selected) {
                                                    selectedServerIds - srv.id
                                                } else {
                                                    selectedServerIds + srv.id
                                                }
                                            },
                                            label = { Text(srv.name, style = MaterialTheme.typography.labelSmall) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = colorScheme.primaryContainer,
                                                selectedLabelColor = colorScheme.onPrimaryContainer,
                                                containerColor = colorScheme.surfaceContainerHigh,
                                                labelColor = colorScheme.onSurfaceVariant
                                            ),
                                            border = null
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Button(
                            onClick = {
                                val effectiveRestrict = newRole != UserRole.OWNER && restrictServers
                                val allowedIds = if (effectiveRestrict) selectedServerIds.toList() else emptyList()
                                viewModel.userRepository.createUser(
                                    username = newUsername.trim(),
                                    password = newPassword,
                                    role = newRole,
                                    restrictServers = effectiveRestrict,
                                    allowedServerIds = allowedIds
                                ).fold(
                                    onSuccess = {
                                        users = viewModel.userRepository.listUsers()
                                        newUsername = ""
                                        newPassword = ""
                                        restrictServers = false
                                        selectedServerIds = emptySet()
                                        viewModel.showToast("Created user")
                                    },
                                    onFailure = { err -> viewModel.showToast(err.message ?: "Failed to create user") }
                                )
                            },
                            shape = ShapeDefaults.Medium
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Create User")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            MineServeTableContainer(modifier = Modifier.fillMaxSize()) {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(users, key = { it.id }) { u ->
                        val scopeText = if (u.role == UserRole.OWNER || !u.restrictServers) {
                            "All servers"
                        } else {
                            val names = allServers.filter { u.allowedServerIds.contains(it.id) }.map { it.name }
                            if (names.isEmpty()) "Restricted (0 servers)" else "Restricted: ${names.joinToString(", ")}"
                        }
                        MineServeTableRow(
                            showDivider = u != users.last(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = u.username,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colorScheme.onSurface
                                )
                                Text(
                                    text = scopeText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = ShapeDefaults.Small,
                                color = if (u.role == UserRole.OWNER) colorScheme.primaryContainer else colorScheme.secondaryContainer,
                                contentColor = if (u.role == UserRole.OWNER) colorScheme.onPrimaryContainer else colorScheme.onSecondaryContainer,
                                border = null
                            ) {
                                Text(
                                    text = u.role.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            if (u.role != UserRole.OWNER) {
                                Spacer(modifier = Modifier.width(8.dp))
                                IconButton(
                                    onClick = { pendingDeleteUserId = u.id to u.username },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = "Remove user",
                                        tint = colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val filteredAudit = remember(auditEntries, auditQuery) {
                val q = auditQuery.trim()
                if (q.isEmpty()) auditEntries else auditEntries.filter {
                    it.username.contains(q, ignoreCase = true) ||
                        it.action.contains(q, ignoreCase = true) ||
                        it.target.contains(q, ignoreCase = true) ||
                        it.clientIp.contains(q, ignoreCase = true)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = auditQuery,
                    onValueChange = { auditQuery = it },
                    placeholder = { Text("Filter audit events by user, action, target, or IP...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        val dialog = FileDialog(null as Frame?, "Export Audit Log CSV", FileDialog.SAVE)
                        dialog.file = "mineserve-audit-log-${System.currentTimeMillis()}.csv"
                        dialog.isVisible = true
                        val dir = dialog.directory
                        val fileName = dialog.file
                        if (dir != null && fileName != null) {
                            runCatching {
                                val targetFile = File(dir, fileName)
                                targetFile.writeText(AuditLogCsvExporter.toCsv(filteredAudit))
                                viewModel.showToast("Exported ${filteredAudit.size} audit entries to ${targetFile.name}")
                            }.onFailure { err ->
                                viewModel.showToast("CSV export failed: ${err.message}")
                            }
                        }
                    },
                    enabled = filteredAudit.isNotEmpty(),
                    shape = ShapeDefaults.Medium
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export CSV")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

            if (filteredAudit.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    MineServeEmptyState(
                        icon = Icons.Rounded.LinearScale,
                        title = "No Audit Entries",
                        supportingText = "Panel login and action events will appear here."
                    )
                }
            } else {
                MineServeTableContainer(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(filteredAudit) { idx, entry ->
                            MineServeTableRow(
                                showDivider = idx < filteredAudit.lastIndex,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${entry.username} (${entry.role})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorScheme.onSurface
                                        )
                                        Text(
                                            text = entry.action,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = monoFont),
                                            color = colorScheme.primary
                                        )
                                        if (entry.target.isNotBlank()) {
                                            MineServeTableMonoText(
                                                text = entry.target,
                                                color = colorScheme.tertiary
                                            )
                                        }
                                    }
                                    if (entry.details.isNotBlank()) {
                                        Text(
                                            text = entry.details,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    MineServeTableMonoText(
                                        text = dateFormat.format(Date(entry.timestamp)),
                                        color = colorScheme.onSurfaceVariant
                                    )
                                    if (entry.clientIp.isNotBlank()) {
                                        MineServeTableMonoText(
                                            text = entry.clientIp,
                                            color = colorScheme.onSurfaceVariant
                                        )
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
