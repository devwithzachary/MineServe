package com.devwithzachary.mineserve.desktop.ui.modals

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.auth.AuditLogCsvExporter
import com.devwithzachary.mineserve.auth.UserRole
import com.devwithzachary.mineserve.designsystem.components.MineServeCard
import com.devwithzachary.mineserve.designsystem.components.MineServeCompactTextField
import com.devwithzachary.mineserve.designsystem.components.MineServeDialog
import com.devwithzachary.mineserve.designsystem.components.MineServeEmptyState
import com.devwithzachary.mineserve.designsystem.components.MineServeTableContainer
import com.devwithzachary.mineserve.designsystem.components.MineServeTableMonoText
import com.devwithzachary.mineserve.designsystem.components.MineServeTableRow
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.desktop.ui.DesktopModal
import com.devwithzachary.mineserve.desktop.ui.DesktopViewModel
import com.devwithzachary.mineserve.desktop.ui.tabs.pickDesktopSaveFileAsync
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UsersAndAuditModal(viewModel: DesktopViewModel) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }
    val scope = rememberCoroutineScope()

    val allServers by viewModel.serverRepository.servers.collectAsState()
    var activeTab by remember { mutableIntStateOf(0) } // 0: Users & Roles, 1: Audit Log
    var users by remember { mutableStateOf(viewModel.userRepository.listUsers()) }
    val auditEntries = remember(users) { viewModel.userRepository.getAuditLog(150) }
    var newUsername by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var newPasswordVisible by remember { mutableStateOf(false) }
    var newRole by remember { mutableStateOf(UserRole.ADMIN) }
    var restrictServers by remember { mutableStateOf(false) }
    var selectedServerIds by remember { mutableStateOf(setOf<String>()) }
    var auditQuery by remember { mutableStateOf("") }
    var pendingDeleteUserId by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingPasswordUser by remember { mutableStateOf<Pair<String, String>?>(null) }
    var resetPasswordInput by remember { mutableStateOf("") }
    var resetPasswordVisible by remember { mutableStateOf(false) }

    pendingPasswordUser?.let { (id, uname) ->
        MineServeDialog(
            onDismissRequest = {
                pendingPasswordUser = null
                resetPasswordInput = ""
                resetPasswordVisible = false
            },
            title = "Set Password for $uname",
            confirmLabel = "Save Password",
            icon = Icons.Rounded.Key,
            onConfirm = {
                val clean = resetPasswordInput.trim()
                if (clean.length < 6) {
                    viewModel.showToast("Password must be at least 6 characters")
                } else {
                    viewModel.userRepository.updateUser(
                        userId = id,
                        newPassword = clean
                    ).fold(
                        onSuccess = {
                            users = viewModel.userRepository.listUsers()
                            pendingPasswordUser = null
                            resetPasswordInput = ""
                            resetPasswordVisible = false
                            viewModel.showToast("Updated password for $uname")
                        },
                        onFailure = { err ->
                            viewModel.showToast(err.message ?: "Failed to update password")
                        }
                    )
                }
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter a new Web Remote Admin password (minimum 6 characters).",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
                MineServeCompactTextField(
                    value = resetPasswordInput,
                    onValueChange = { resetPasswordInput = it },
                    placeholder = "New password (min 6 chars)",
                    visualTransformation = if (resetPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = { resetPasswordVisible = !resetPasswordVisible },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = if (resetPasswordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (resetPasswordVisible) "Hide password" else "Show password",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MineServeCompactTextField(
                            value = newUsername,
                            onValueChange = { newUsername = it },
                            placeholder = "Username",
                            modifier = Modifier.weight(1f)
                        )
                        MineServeCompactTextField(
                            value = newPassword,
                            onValueChange = { newPassword = it },
                            placeholder = "Password (min 6 chars)",
                            visualTransformation = if (newPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(
                                    onClick = { newPasswordVisible = !newPasswordVisible },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = if (newPasswordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (newPasswordVisible) "Hide password" else "Show password",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Role",
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.onSurfaceVariant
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
                                        newPasswordVisible = false
                                        restrictServers = false
                                        selectedServerIds = emptySet()
                                        viewModel.showToast("Created user")
                                    },
                                    onFailure = { err -> viewModel.showToast(err.message ?: "Failed to create user") }
                                )
                            },
                            shape = ShapeDefaults.Medium,
                            modifier = Modifier.height(40.dp)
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
                            Spacer(modifier = Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = {
                                    resetPasswordInput = ""
                                    resetPasswordVisible = false
                                    pendingPasswordUser = u.id to u.username
                                },
                                shape = ShapeDefaults.Small,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Set Password", style = MaterialTheme.typography.labelSmall)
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
                MineServeCompactTextField(
                    value = auditQuery,
                    onValueChange = { auditQuery = it },
                    placeholder = "Filter audit events by user, action, target, or IP...",
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            val targetFile = pickDesktopSaveFileAsync(
                                title = "Export Audit Log CSV",
                                defaultFileName = "mineserve-audit-log-${System.currentTimeMillis()}.csv",
                                extensionSuffix = ".csv"
                            )
                            if (targetFile != null) {
                                runCatching {
                                    targetFile.writeText(AuditLogCsvExporter.toCsv(filteredAudit))
                                    viewModel.showToast("Exported ${filteredAudit.size} audit entries to ${targetFile.name}")
                                }.onFailure { err ->
                                    viewModel.showToast("CSV export failed: ${err.message}")
                                }
                            }
                        }
                    },
                    enabled = filteredAudit.isNotEmpty(),
                    shape = ShapeDefaults.Medium,
                    modifier = Modifier.height(40.dp)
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
