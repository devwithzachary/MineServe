package com.devwithzachary.mineserve.ui.screens.detail

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.devwithzachary.mineserve.designsystem.components.MineServePreferenceRow
import com.devwithzachary.mineserve.designsystem.components.MineServeSettingsGroup
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.model.DiscordWebhookConfig
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.net.discord.DiscordWebhookClient
import kotlinx.coroutines.launch

@Composable
internal fun SettingsDiscordWebhookSection(
    server: MinecraftServer,
    onSaveServer: (MinecraftServer) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val monoFont = LocalMineServeMonoFontFamily.current

    // Discord Webhook & Event Bridge
    var webhookEnabled by remember(server.id, server.discordWebhookConfig) {
        mutableStateOf(server.discordWebhookConfig.enabled)
    }
    var webhookUrl by remember(server.id, server.discordWebhookConfig) {
        mutableStateOf(server.discordWebhookConfig.webhookUrl)
    }
    var notifyStart by remember(server.id, server.discordWebhookConfig) {
        mutableStateOf(server.discordWebhookConfig.notifyServerStart)
    }
    var notifyStop by remember(server.id, server.discordWebhookConfig) {
        mutableStateOf(server.discordWebhookConfig.notifyServerStop)
    }
    var notifyCrash by remember(server.id, server.discordWebhookConfig) {
        mutableStateOf(server.discordWebhookConfig.notifyServerCrash)
    }
    var notifyJoin by remember(server.id, server.discordWebhookConfig) {
        mutableStateOf(server.discordWebhookConfig.notifyPlayerJoin)
    }
    var notifyLeave by remember(server.id, server.discordWebhookConfig) {
        mutableStateOf(server.discordWebhookConfig.notifyPlayerLeave)
    }
    var notifyBackup by remember(server.id, server.discordWebhookConfig) {
        mutableStateOf(server.discordWebhookConfig.notifyBackupComplete)
    }
    var includeSkins by remember(server.id, server.discordWebhookConfig) {
        mutableStateOf(server.discordWebhookConfig.includePlayerSkins)
    }
    var isTestingWebhook by remember { mutableStateOf(false) }

    fun buildDiscordConfig() = DiscordWebhookConfig(
        enabled = webhookEnabled,
        webhookUrl = webhookUrl.trim(),
        notifyServerStart = notifyStart,
        notifyServerStop = notifyStop,
        notifyServerCrash = notifyCrash,
        notifyPlayerJoin = notifyJoin,
        notifyPlayerLeave = notifyLeave,
        notifyBackupComplete = notifyBackup,
        includePlayerSkins = includeSkins
    )

    MineServeSettingsGroup(title = "Discord Webhook Bridge") {
        MineServePreferenceRow(
            title = "Enable Discord Bridge",
            subtitle = "Broadcast server lifecycle, player join/leave, and backup events to a Discord channel.",
            checked = webhookEnabled,
            onCheckedChange = {
                webhookEnabled = it
                onSaveServer(server.copy(discordWebhookConfig = buildDiscordConfig()))
            },
            icon = Icons.Rounded.NotificationsActive
        )

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = webhookUrl,
                onValueChange = { webhookUrl = it },
                label = { Text("Discord Webhook URL") },
                placeholder = { Text("https://discord.com/api/webhooks/...", fontFamily = monoFont) },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = monoFont),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        AnimatedVisibility(visible = webhookEnabled) {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                MineServePreferenceRow("Server Online", checked = notifyStart, onCheckedChange = {
                    notifyStart = it
                    onSaveServer(server.copy(discordWebhookConfig = buildDiscordConfig()))
                })
                MineServePreferenceRow("Server Offline", checked = notifyStop, onCheckedChange = {
                    notifyStop = it
                    onSaveServer(server.copy(discordWebhookConfig = buildDiscordConfig()))
                })
                MineServePreferenceRow("Crash / Unexpected Exit", checked = notifyCrash, onCheckedChange = {
                    notifyCrash = it
                    onSaveServer(server.copy(discordWebhookConfig = buildDiscordConfig()))
                })
                MineServePreferenceRow("Player Join", checked = notifyJoin, onCheckedChange = {
                    notifyJoin = it
                    onSaveServer(server.copy(discordWebhookConfig = buildDiscordConfig()))
                })
                MineServePreferenceRow("Player Leave", checked = notifyLeave, onCheckedChange = {
                    notifyLeave = it
                    onSaveServer(server.copy(discordWebhookConfig = buildDiscordConfig()))
                })
                MineServePreferenceRow("Backup Completed", checked = notifyBackup, onCheckedChange = {
                    notifyBackup = it
                    onSaveServer(server.copy(discordWebhookConfig = buildDiscordConfig()))
                })
                MineServePreferenceRow("Include Player Avatar Skins", checked = includeSkins, onCheckedChange = {
                    includeSkins = it
                    onSaveServer(server.copy(discordWebhookConfig = buildDiscordConfig()))
                })
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    onSaveServer(server.copy(discordWebhookConfig = buildDiscordConfig()))
                    Toast.makeText(context, "Discord webhook settings saved", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = ShapeDefaults.Small,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save", fontWeight = FontWeight.SemiBold)
            }

            FilledTonalButton(
                enabled = !isTestingWebhook && webhookUrl.isNotBlank(),
                onClick = {
                    isTestingWebhook = true
                    scope.launch {
                        val res = DiscordWebhookClient.sendTestMessage(webhookUrl, server.name)
                        isTestingWebhook = false
                        val msg = res.fold(
                            onSuccess = { "Test message sent to Discord!" },
                            onFailure = { err -> err.message ?: "Failed to send test message" }
                        )
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                },
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                ),
                shape = ShapeDefaults.Small,
                modifier = Modifier.weight(1f)
            ) {
                if (isTestingWebhook) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("Test Webhook")
                }
            }
        }
    }
}
