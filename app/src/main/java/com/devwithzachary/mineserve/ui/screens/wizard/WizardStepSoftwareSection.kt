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

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun WizardStepSoftwareAndVersion(
    selectedType: ServerType,
    onTypeSelected: (ServerType) -> Unit,
    selectedVersion: String,
    onVersionSelected: (String) -> Unit,
    availableVersions: List<String>,
    isLoadingVersions: Boolean
) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current
    var isVersionDropdownExpanded by remember { mutableStateOf(false) }

    val serverTypes = remember {
        listOf(
            ServerType.PAPER,
            ServerType.PURPUR,
            ServerType.BEDROCK_GEYSER,
            ServerType.VANILLA,
            ServerType.FABRIC,
            ServerType.FORGE,
            ServerType.NEOFORGE,
            ServerType.FOLIA,
            ServerType.VELOCITY,
            ServerType.BUNGEECORD,
            ServerType.BEDROCK_BDS
        )
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.wizard_step2_version_label),
            style = MaterialTheme.typography.labelLarge,
            color = colorScheme.primary
        )

        if (availableVersions.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                availableVersions.take(5).forEach { v ->
                    FilterChip(
                        selected = selectedVersion == v,
                        onClick = { onVersionSelected(v) },
                        label = {
                            Text(
                                text = v,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = monoFont)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colorScheme.secondaryContainer,
                            selectedLabelColor = colorScheme.onSecondaryContainer,
                            containerColor = colorScheme.surfaceContainer,
                            labelColor = colorScheme.onSurfaceVariant
                        ),
                        border = null
                    )
                }
            }
        }

        // Version Selector Dropdown
        ExposedDropdownMenuBox(
            expanded = isVersionDropdownExpanded,
            onExpandedChange = { isVersionDropdownExpanded = !isVersionDropdownExpanded }
        ) {
            OutlinedTextField(
                value = if (isLoadingVersions) stringResource(R.string.wizard_step2_loading_versions) else selectedVersion,
                onValueChange = {},
                readOnly = true,
                label = { Text("All Versions") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = isVersionDropdownExpanded) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = monoFont),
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
                modifier = Modifier
                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, true)
                    .fillMaxWidth()
            )

            ExposedDropdownMenu(
                expanded = isVersionDropdownExpanded,
                onDismissRequest = { isVersionDropdownExpanded = false },
                containerColor = colorScheme.surfaceContainerHighest
            ) {
                for (v in availableVersions) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = v,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = monoFont),
                                color = colorScheme.onSurface
                            )
                        },
                        onClick = {
                            onVersionSelected(v)
                            isVersionDropdownExpanded = false
                        }
                    )
                }
            }
        }

        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.4f))

        Text(
            text = "Server Software",
            style = MaterialTheme.typography.labelLarge,
            color = colorScheme.primary
        )

        // Software Platform Cards (responsive 1-column Compact / 2-column Medium, independently scrollable)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp)
        ) {
            val isMedium = maxWidth >= 600.dp
            if (isMedium) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (pair in serverTypes.chunked(2)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            for (st in pair) {
                                SoftwareChoiceCard(
                                    serverType = st,
                                    isSelected = selectedType == st,
                                    onClick = { onTypeSelected(st) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (st in serverTypes) {
                        SoftwareChoiceCard(
                            serverType = st,
                            isSelected = selectedType == st,
                            onClick = { onTypeSelected(st) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SoftwareChoiceCard(
    serverType: ServerType,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val extended = LocalMineServeColors.current

    MineServeCard(
        onClick = onClick,
        modifier = modifier,
        shape = ShapeDefaults.Medium,
        containerColor = if (isSelected) colorScheme.primaryContainer else colorScheme.surfaceContainer,
        contentColor = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurface,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = serverType.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isSelected) colorScheme.onPrimaryContainer else colorScheme.onSurface
                    )
                    if (serverType.isBedrockNative) {
                        Surface(
                            shape = ShapeDefaults.ExtraSmall,
                            color = extended.warningContainer,
                            contentColor = extended.onWarningContainer,
                            border = null
                        ) {
                            Text(
                                text = "BETA",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = serverType.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isSelected) colorScheme.onPrimaryContainer.copy(alpha = 0.85f) else colorScheme.onSurfaceVariant
                )
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
