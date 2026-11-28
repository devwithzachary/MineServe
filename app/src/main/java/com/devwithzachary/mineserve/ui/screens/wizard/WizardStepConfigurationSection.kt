package com.devwithzachary.mineserve.ui.screens.wizard

import android.util.Log

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.devwithzachary.mineserve.R
import com.devwithzachary.mineserve.api.FabricApiClient
import com.devwithzachary.mineserve.api.MojangApiClient
import com.devwithzachary.mineserve.api.PaperApiClient
import com.devwithzachary.mineserve.designsystem.components.MineServeCard
import com.devwithzachary.mineserve.designsystem.components.ServerBadgeState
import com.devwithzachary.mineserve.designsystem.components.ServerStatusBadge
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeColors
import com.devwithzachary.mineserve.designsystem.theme.LocalMineServeMonoFontFamily
import com.devwithzachary.mineserve.model.MinecraftServer
import com.devwithzachary.mineserve.model.ServerType
import com.devwithzachary.mineserve.model.determineJavaVersion
import com.devwithzachary.mineserve.model.findNextAvailablePort
import com.devwithzachary.mineserve.model.sortedMinecraftVersionsDescending
import com.devwithzachary.mineserve.ui.components.RamSlider
import com.devwithzachary.mineserve.ui.components.getDefaultAllocatedRamMb
import com.devwithzachary.mineserve.ui.theme.LayoutManager
import kotlinx.coroutines.launch

@Composable
internal fun WizardStepConfigurationAndEula(
    serverName: String,
    onServerNameChange: (String) -> Unit,
    motd: String,
    onMotdChange: (String) -> Unit,
    selectedType: ServerType,
    selectedVersion: String,
    allocatedRamMb: Int,
    onAllocatedRamMbChange: (Int) -> Unit,
    port: Int,
    onPortChange: (Int) -> Unit,
    conflictingServerName: String?,
    localJarUri: Uri?,
    onPickLocalJar: () -> Unit,
    onClearLocalJar: () -> Unit,
    eulaAccepted: Boolean,
    onEulaAcceptedChange: (Boolean) -> Unit,
    isCreating: Boolean,
    creationStatus: String,
    creationError: String?
) {
    val colorScheme = MaterialTheme.colorScheme
    val extended = LocalMineServeColors.current
    val monoFont = LocalMineServeMonoFontFamily.current
    val uriHandler = LocalUriHandler.current
    val eulaUrl = stringResource(R.string.minecraft_eula_url)

    var portText by remember { mutableStateOf(if (port in 1..65535) port.toString() else "") }
    LaunchedEffect(port) {
        if (port in 1..65535 && portText.toIntOrNull() != port) {
            portText = port.toString()
        }
    }
    val isPortValid = portText.isNotEmpty() && portText.toIntOrNull()?.let { it in 1..65535 } == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Live-updating MineServeCard preview at the top
        MineServeCard(
            modifier = Modifier.fillMaxWidth(),
            shape = ShapeDefaults.Large,
            containerColor = colorScheme.surfaceContainer,
            contentPadding = PaddingValues(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = serverName.trim().ifEmpty { "My Minecraft Server" },
                        style = MaterialTheme.typography.titleLarge,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${selectedType.displayName} $selectedVersion - Port $port",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ServerStatusBadge(
                    state = ServerBadgeState.Offline,
                    label = "Preview"
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val requiredJava = determineJavaVersion(selectedVersion, selectedType)
                PreviewMonoChip(text = "$allocatedRamMb MB")
                PreviewMonoChip(text = if (selectedType.isBedrockNative) "Bedrock" else "Java $requiredJava")
            }
        }

        OutlinedTextField(
            value = serverName,
            onValueChange = onServerNameChange,
            label = { Text(stringResource(R.string.wizard_step1_name_label)) },
            singleLine = true,
            shape = ShapeDefaults.Medium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colorScheme.primary,
                unfocusedBorderColor = colorScheme.outlineVariant,
                focusedLabelColor = colorScheme.primary,
                unfocusedLabelColor = colorScheme.onSurfaceVariant,
                focusedContainerColor = colorScheme.surfaceContainerLow,
                unfocusedContainerColor = colorScheme.surfaceContainerLow,
                focusedTextColor = colorScheme.onSurface,
                unfocusedTextColor = colorScheme.onSurface
            ),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = portText,
            onValueChange = { input ->
                val digitsOnly = input.filter { it.isDigit() }.take(5)
                portText = digitsOnly
                val parsed = digitsOnly.toIntOrNull()
                if (parsed != null && parsed in 1..65535) {
                    onPortChange(parsed)
                } else {
                    onPortChange(0)
                }
            },
            label = { Text(stringResource(R.string.wizard_step3_port_label)) },
            singleLine = true,
            isError = !isPortValid,
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = monoFont),
            supportingText = {
                if (!isPortValid) {
                    Text(
                        text = if (portText.isEmpty()) {
                            stringResource(R.string.wizard_step3_port_empty_error)
                        } else {
                            stringResource(R.string.wizard_step3_port_range_error)
                        },
                        color = colorScheme.error
                    )
                }
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = ImeAction.Done
            ),
            shape = ShapeDefaults.Medium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = if (conflictingServerName != null) extended.warning else colorScheme.primary,
                unfocusedBorderColor = if (conflictingServerName != null) extended.warning else colorScheme.outlineVariant,
                focusedLabelColor = if (conflictingServerName != null) extended.warning else colorScheme.primary,
                unfocusedLabelColor = colorScheme.onSurfaceVariant,
                focusedContainerColor = colorScheme.surfaceContainerLow,
                unfocusedContainerColor = colorScheme.surfaceContainerLow,
                focusedTextColor = colorScheme.onSurface,
                unfocusedTextColor = colorScheme.onSurface
            ),
            modifier = Modifier.fillMaxWidth()
        )

        AnimatedVisibility(visible = conflictingServerName != null) {
            Surface(
                shape = ShapeDefaults.Medium,
                color = extended.warningContainer,
                contentColor = extended.onWarningContainer,
                border = null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = extended.warning,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.wizard_port_conflict_title, conflictingServerName ?: ""),
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                            text = stringResource(R.string.wizard_port_conflict_desc, port, conflictingServerName ?: ""),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = motd,
            onValueChange = onMotdChange,
            label = { Text(stringResource(R.string.wizard_step1_motd_label)) },
            singleLine = true,
            shape = ShapeDefaults.Medium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colorScheme.primary,
                unfocusedBorderColor = colorScheme.outlineVariant,
                focusedLabelColor = colorScheme.primary,
                unfocusedLabelColor = colorScheme.onSurfaceVariant,
                focusedContainerColor = colorScheme.surfaceContainerLow,
                unfocusedContainerColor = colorScheme.surfaceContainerLow,
                focusedTextColor = colorScheme.onSurface,
                unfocusedTextColor = colorScheme.onSurface
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (!selectedType.isBedrockNative) {
            MineServeCard(
                modifier = Modifier.fillMaxWidth(),
                shape = ShapeDefaults.Large,
                containerColor = colorScheme.surfaceContainer,
                contentPadding = PaddingValues(16.dp)
            ) {
                RamSlider(
                    allocatedMb = allocatedRamMb,
                    onValueChange = onAllocatedRamMbChange
                )
            }
        } else {
            MineServeCard(
                modifier = Modifier.fillMaxWidth(),
                shape = ShapeDefaults.Large,
                containerColor = colorScheme.surfaceContainer,
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = "Bedrock Dedicated Server is a native C++ binary and manages memory dynamically without JVM heap (-Xmx) limits.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }

        // Optional Local Server JAR / Zip Import
        MineServeCard(
            modifier = Modifier.fillMaxWidth(),
            shape = ShapeDefaults.Large,
            containerColor = colorScheme.surfaceContainer,
            contentPadding = PaddingValues(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Server Binary Source",
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface
                )
                if (localJarUri == null) {
                    Text(
                        text = "Downloads automatically in the background, or import a local .jar / .zip file.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onPickLocalJar,
                        shape = ShapeDefaults.Medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Import Local Server File (.jar / .zip)")
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Using local file: ${localJarUri.lastPathSegment ?: "selected"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onClearLocalJar, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear local file",
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(visible = selectedType.isBedrockNative) {
            Surface(
                shape = ShapeDefaults.Medium,
                color = extended.warningContainer,
                contentColor = extended.onWarningContainer,
                border = null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = extended.warning,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Experimental Bedrock Support (Beta)",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text(
                            text = "Mojang Bedrock Dedicated Server is in early beta and uses qemu-x86_64 emulation on ARM64 devices.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        // Top-aligned Checkbox wrapping cleanly on narrow screens
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth()
        ) {
            Checkbox(
                checked = eulaAccepted,
                onCheckedChange = onEulaAcceptedChange,
                colors = CheckboxDefaults.colors(
                    checkedColor = colorScheme.primary,
                    checkmarkColor = colorScheme.onPrimary,
                    uncheckedColor = colorScheme.outline
                ),
                modifier = Modifier.padding(top = 2.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))

            val prefixText = stringResource(R.string.wizard_step4_eula_prefix)
            val linkText = stringResource(R.string.wizard_step4_eula_link)
            val annotatedString = buildAnnotatedString {
                append(prefixText.trim())
                append("\n")
                pushStringAnnotation(tag = "URL", annotation = eulaUrl)
                withStyle(
                    style = SpanStyle(
                        color = colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        textDecoration = TextDecoration.Underline
                    )
                ) {
                    append(linkText)
                }
                pop()
            }

            @Suppress("DEPRECATION")
            ClickableText(
                text = annotatedString,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = colorScheme.onSurface,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                ),
                softWrap = true,
                onClick = { offset ->
                    val annotation = annotatedString.getStringAnnotations(tag = "URL", start = offset, end = offset).firstOrNull()
                    if (annotation != null) {
                        uriHandler.openUri(annotation.item)
                    } else {
                        onEulaAcceptedChange(!eulaAccepted)
                    }
                },
                modifier = Modifier.weight(1f)
            )
        }

        if (isCreating) {
            WizardProgressCard(creationStatus = creationStatus)
        }

        creationError?.let { err ->
            Surface(
                shape = ShapeDefaults.Medium,
                color = colorScheme.errorContainer,
                contentColor = colorScheme.onErrorContainer,
                border = null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }
    }
}
