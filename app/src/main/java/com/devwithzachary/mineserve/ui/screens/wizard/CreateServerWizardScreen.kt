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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateServerWizardScreen(
    onServerCreated: (MinecraftServer) -> Unit,
    onCancel: () -> Unit,
    existingServers: List<MinecraftServer> = emptyList(),
    onDownloadAndCreateServer: suspend (
        name: String,
        type: ServerType,
        version: String,
        port: Int,
        ramMb: Int,
        motd: String,
        eulaAccepted: Boolean,
        localJarUri: Uri?,
        onProgress: (String, Int) -> Unit
    ) -> MinecraftServer?,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var step by remember { mutableIntStateOf(1) }

    BackHandler {
        if (step > 1 && !/* guard handled below */false) {
            step--
        } else {
            onCancel()
        }
    }

    val defaultUnusedPort = remember(existingServers) {
        findNextAvailablePort(existingServers)
    }

    var serverName by remember { mutableStateOf("My Minecraft Server") }
    var motd by remember { mutableStateOf("Welcome to my MineServe Server!") }
    var selectedType by remember { mutableStateOf(ServerType.PAPER) }
    var selectedVersion by remember { mutableStateOf("26.2") }
    var allocatedRamMb by remember { mutableIntStateOf(getDefaultAllocatedRamMb(context)) }
    var userModifiedPort by remember { mutableStateOf(false) }
    var port by remember { mutableIntStateOf(defaultUnusedPort) }
    var eulaAccepted by remember { mutableStateOf(false) }
    var localJarUri by remember { mutableStateOf<Uri?>(null) }

    val localJarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            localJarUri = uri
        }
    }

    LaunchedEffect(defaultUnusedPort) {
        if (!userModifiedPort) {
            port = defaultUnusedPort
        }
    }

    val conflictingServerName = remember(port, existingServers) {
        if (port in 1..65535) {
            existingServers.firstOrNull { it.port == port }?.name
        } else {
            null
        }
    }

    var availableVersions by remember {
        mutableStateOf(listOf("26.2", "26.1.2", "1.21.11", "1.21.4", "1.21.3", "1.21.1", "1.20.6", "1.20.4", "1.20.1", "1.19.4", "1.18.2", "1.16.5"))
    }
    var isLoadingVersions by remember { mutableStateOf(false) }

    var isCreating by remember { mutableStateOf(false) }
    var creationStatus by remember { mutableStateOf("") }
    @Suppress("UNUSED_VARIABLE")
    var creationProgress by remember { mutableIntStateOf(0) }
    var creationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedType) {
        if (!userModifiedPort) {
            port = if (selectedType.isBedrockNative) {
                findNextAvailablePort(existingServers, 19132)
            } else {
                defaultUnusedPort
            }
        }
        isLoadingVersions = true
        try {
            val vList = when (selectedType) {
                ServerType.PAPER, ServerType.BEDROCK_GEYSER -> {
                    PaperApiClient().getProjectVersions("paper")
                }
                ServerType.PURPUR -> {
                    com.devwithzachary.mineserve.api.PurpurApiClient().getVersions()
                }
                ServerType.FOLIA -> {
                    PaperApiClient().getProjectVersions("folia")
                }
                ServerType.VELOCITY -> {
                    PaperApiClient().getProjectVersions("velocity")
                }
                ServerType.BUNGEECORD -> {
                    com.devwithzachary.mineserve.api.BungeeCordApiClient().getVersions()
                }
                ServerType.BEDROCK_BDS -> {
                    com.devwithzachary.mineserve.api.BedrockApiClient().getBdsVersions()
                }
                ServerType.VANILLA -> {
                    MojangApiClient().getReleaseVersions()
                }
                ServerType.FABRIC -> {
                    FabricApiClient().getGameVersions()
                }
                ServerType.FORGE -> {
                    com.devwithzachary.mineserve.api.ForgeApiClient().getVersions()
                }
                ServerType.NEOFORGE -> {
                    com.devwithzachary.mineserve.api.NeoForgeApiClient().getVersions()
                }
                else -> {
                    listOf("26.2", "26.1.2", "1.21.11", "1.21.4", "1.21.1", "1.20.4", "1.20.1")
                }
            }
            val sorted = vList.sortedMinecraftVersionsDescending()
            if (sorted.isNotEmpty()) {
                availableVersions = sorted
                selectedVersion = sorted.first()
            }
        } catch (e: Exception) { Log.w("CreateServerWizard", "Failed to load software versions", e) }
        isLoadingVersions = false
    }

    val stepSubtitle = if (step == 1) {
        "Step 1 of 2 - Software & Version"
    } else {
        "Step 2 of 2 - Configuration & EULA"
    }

    Scaffold(
        modifier = modifier,
        containerColor = colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.wizard_title),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = stepSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (step > 1 && !isCreating) step-- else if (!isCreating) onCancel()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colorScheme.surface,
                    titleContentColor = colorScheme.onSurface,
                    navigationIconContentColor = colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            Surface(
                color = colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (step > 1 && !isCreating) {
                        FilledTonalButton(
                            onClick = { step-- },
                            shape = ShapeDefaults.Medium,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.wizard_btn_back))
                        }
                    }

                    Button(
                        onClick = {
                            if (step < 2) {
                                step = 2
                            } else {
                                isCreating = true
                                creationError = null
                                creationStatus = "Downloading ${selectedType.displayName} $selectedVersion..."
                                scope.launch {
                                    val created = onDownloadAndCreateServer(
                                        serverName.trim().ifEmpty { "Minecraft Server" },
                                        selectedType,
                                        selectedVersion,
                                        port,
                                        allocatedRamMb,
                                        motd,
                                        eulaAccepted,
                                        localJarUri
                                    ) { status, progress ->
                                        creationStatus = status
                                        creationProgress = progress
                                    }
                                    isCreating = false
                                    if (created != null) {
                                        onServerCreated(created)
                                    } else {
                                        creationError = "Failed to download or create ${selectedType.displayName}. Please check your internet connection and try again."
                                    }
                                }
                            }
                        },
                        enabled = !isCreating && if (step == 1) selectedVersion.isNotBlank() else (serverName.isNotBlank() && port in 1..65535 && eulaAccepted),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary
                        ),
                        shape = ShapeDefaults.Medium,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (step < 2) {
                            Text(text = stringResource(R.string.wizard_btn_next))
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Rounded.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "Create & Launch")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = LayoutManager.screenHorizontalPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 2-Step M3 Progress Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (i in 1..2) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(if (i <= step) colorScheme.primary else colorScheme.surfaceContainerHighest)
                    )
                }
            }

            AnimatedContent(
                targetState = step,
                label = "wizardTwoStep",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { currentStep ->
                if (currentStep == 1) {
                    WizardStepSoftwareAndVersion(
                        selectedType = selectedType,
                        onTypeSelected = { selectedType = it },
                        selectedVersion = selectedVersion,
                        onVersionSelected = { selectedVersion = it },
                        availableVersions = availableVersions,
                        isLoadingVersions = isLoadingVersions
                    )
                } else {
                    WizardStepConfigurationAndEula(
                        serverName = serverName,
                        onServerNameChange = { serverName = it },
                        motd = motd,
                        onMotdChange = { motd = it },
                        selectedType = selectedType,
                        selectedVersion = selectedVersion,
                        allocatedRamMb = allocatedRamMb,
                        onAllocatedRamMbChange = { allocatedRamMb = it },
                        port = port,
                        onPortChange = { newPort ->
                            userModifiedPort = true
                            port = newPort
                        },
                        conflictingServerName = conflictingServerName,
                        localJarUri = localJarUri,
                        onPickLocalJar = {
                            localJarPicker.launch(arrayOf("application/java-archive", "application/zip", "*/*"))
                        },
                        onClearLocalJar = { localJarUri = null },
                        eulaAccepted = eulaAccepted,
                        onEulaAcceptedChange = { eulaAccepted = it },
                        isCreating = isCreating,
                        creationStatus = creationStatus,
                        creationError = creationError
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun PreviewMonoChip(text: String) {
    val colorScheme = MaterialTheme.colorScheme
    val monoFont = LocalMineServeMonoFontFamily.current
    Surface(
        shape = ShapeDefaults.Small,
        color = colorScheme.surfaceContainerHigh,
        contentColor = colorScheme.onSurfaceVariant,
        border = null
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = monoFont,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum"
            ),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@com.devwithzachary.mineserve.ui.preview.MineServeScreenPreviews
@Composable
private fun CreateServerWizardScreenPreview() {
    com.devwithzachary.mineserve.ui.preview.MineServePreviewContainer {
        CreateServerWizardScreen(
            onServerCreated = {},
            onCancel = {},
            existingServers = com.devwithzachary.mineserve.ui.preview.MineServePreviewFixtures.sampleServers,
            onDownloadAndCreateServer = { _, _, _, _, _, _, _, _, _ -> null }
        )
    }
}
