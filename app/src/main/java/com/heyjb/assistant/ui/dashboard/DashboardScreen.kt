package com.heyjb.assistant.ui.dashboard

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.RoseError
import com.heyjb.assistant.domain.model.AssistantOperatingMode
import com.heyjb.assistant.domain.model.AssistantVisualState
import com.heyjb.assistant.domain.model.ContactSearchResult
import com.heyjb.assistant.domain.model.MessagingPlatform
import com.heyjb.assistant.domain.model.PendingMessageDraft
import com.heyjb.assistant.service.AssistantRuntimeState
import com.heyjb.assistant.service.AssistantUiEvent
import com.heyjb.assistant.ui.components.AiOrb
import com.heyjb.assistant.ui.components.ContactPickerDialog
import com.heyjb.assistant.ui.components.MessageConfirmationDialog
import com.heyjb.assistant.ui.components.QuickProviderDialog
import com.heyjb.assistant.utils.PermissionUtils
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    capturedImageUri: Uri?,
    onConsumeCapturedImage: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToCamera: (startFront: Boolean, videoMode: Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val runtimeState by viewModel.runtimeState.collectAsStateWithLifecycle()
    val speechState by viewModel.speechState.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val providerStatuses by viewModel.providerStatuses.collectAsStateWithLifecycle()
    val selectedImageUri by viewModel.selectedImageUri.collectAsStateWithLifecycle()

    var permSnapshot by remember { mutableStateOf(PermissionUtils.snapshot(context)) }
    var hasMicPermission by remember { mutableStateOf(permSnapshot.hasMicrophone) }
    var showProviderDialog by remember { mutableStateOf(false) }
    var pendingContactsDialog by remember { mutableStateOf<Triple<List<ContactSearchResult>, MessagingPlatform?, String>?>(null) }
    var pendingMessageDraft by remember { mutableStateOf<PendingMessageDraft?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val updated = PermissionUtils.snapshot(context)
                permSnapshot = updated
                hasMicPermission = updated.hasMicrophone
                if (updated.hasMicrophone) {
                    viewModel.onMicrophonePermissionGranted()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        val initial = PermissionUtils.snapshot(context)
        permSnapshot = initial
        hasMicPermission = initial.hasMicrophone
        if (hasMicPermission) {
            viewModel.onMicrophonePermissionGranted()
        }
    }

    LaunchedEffect(capturedImageUri) {
        if (capturedImageUri != null) {
            viewModel.attachImageForVoiceAnalysis(capturedImageUri)
            onConsumeCapturedImage()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImageForVoiceAnalysis(uri)
        }
    }

    val allRuntimePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val updated = PermissionUtils.snapshot(context)
        permSnapshot = updated
        hasMicPermission = updated.hasMicrophone
        if (updated.hasMicrophone) {
            viewModel.onMicrophonePermissionGranted()
        }
        scope.launch {
            snackbarHostState.showSnackbar(
                "Permissions: ${updated.grantedCount}/${updated.totalCount} granted. Open Settings -> Device Control & Permissions for Accessibility & Device Admin."
            )
        }
    }

    val micOnlyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permSnapshot = PermissionUtils.snapshot(context)
        hasMicPermission = granted
        if (granted) {
            viewModel.onMicrophonePermissionGranted()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Microphone permission is needed for wake-up and voice commands.")
            }
        }
    }

    val micAndSpeakPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permSnapshot = PermissionUtils.snapshot(context)
        hasMicPermission = granted
        if (granted) {
            viewModel.onMicrophonePermissionGranted()
            viewModel.toggleMicrophone()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Microphone permission is needed for voice input.")
            }
        }
    }

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permSnapshot = PermissionUtils.snapshot(context)
        if (granted) {
            viewModel.searchContacts("")
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Contacts permission was denied.")
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        permSnapshot = PermissionUtils.snapshot(context)
        viewModel.toggleForegroundService()
    }

    LaunchedEffect(Unit) {
        viewModel.uiEvents.collect { event ->
            when (event) {
                is AssistantUiEvent.OpenCamera -> onNavigateToCamera(event.startFront, event.videoMode)
                AssistantUiEvent.OpenGalleryPicker -> {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
                AssistantUiEvent.RequestContactsPermission -> {
                    contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                }
                is AssistantUiEvent.ShowContactPicker -> {
                    pendingContactsDialog = Triple(event.contacts, event.targetPlatform, event.prefilledMessage)
                }
                is AssistantUiEvent.ShowMessageConfirmation -> {
                    pendingMessageDraft = event.draft
                }
                is AssistantUiEvent.OpenPermissionIntent -> {
                    snackbarHostState.showSnackbar(event.message)
                    PermissionUtils.safeLaunchSettingsIntent(context, event.intent)
                }
                is AssistantUiEvent.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    val activeStatus = providerStatuses.firstOrNull { it.provider == config.activeProvider }
    val hasActiveKey = activeStatus?.hasApiKey == true

    val onMicTap: () -> Unit = {
        if (PermissionUtils.hasMicrophone(context)) {
            hasMicPermission = true
            viewModel.toggleMicrophone()
        } else {
            micAndSpeakPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val onServiceTap: () -> Unit = {
        if (!PermissionUtils.hasMicrophone(context)) {
            micOnlyPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else if (!runtimeState.isServiceRunning &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !PermissionUtils.hasNotifications(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.toggleForegroundService()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.background,
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_orb_backdrop_1796320989973),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .alpha(0.24f),
                contentScale = ContentScale.Crop
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                val isWide = maxWidth >= 720.dp

                if (isWide) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(0.45f)
                                .fillMaxHeight(),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            DashboardHeaderBar(
                                assistantName = config.assistantName,
                                runtimeState = runtimeState,
                                onToggleActive = { viewModel.toggleAssistantMode() },
                                onNavigateToSettings = onNavigateToSettings
                            )

                            OrbHeroStage(
                                runtimeState = runtimeState,
                                partialSpeech = speechState.partialText,
                                rmsLevel = speechState.rmsLevel,
                                hasMicPermission = hasMicPermission,
                                orbSize = 164.dp,
                                onRequestMicForWake = {
                                    allRuntimePermissionsLauncher.launch(PermissionUtils.allRuntimePermissions())
                                }
                            )

                            VoiceDeckControls(
                                runtimeState = runtimeState,
                                isListening = speechState.isListening,
                                activeProviderName = config.activeProvider.displayName,
                                hasApiKey = hasActiveKey,
                                onMicTap = onMicTap,
                                onStopTap = viewModel::stopGenerationOrSpeech,
                                onToggleActive = viewModel::toggleAssistantMode,
                                onOpenProviderPicker = { showProviderDialog = true },
                                onOpenSettings = onNavigateToSettings
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(0.55f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            VoiceCommandGuideCard(assistantName = config.assistantName)

                            selectedImageUri?.let { imgUri ->
                                SelectedPhotoAnalysisCard(
                                    imageUri = imgUri,
                                    providerName = config.activeProvider.displayName,
                                    onAnalyze = viewModel::analyzeSelectedImage,
                                    onClear = { viewModel.attachImageForVoiceAnalysis(null) }
                                )
                            }

                            VoiceResponseCard(
                                runtimeState = runtimeState,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(it))
                                    scope.launch { snackbarHostState.showSnackbar("Copied response") }
                                }
                            )

                            QuickActionsStrip(
                                isServiceRunning = runtimeState.isServiceRunning,
                                hasOverlayPermission = permSnapshot.hasOverlay,
                                grantedPermissionsCount = permSnapshot.grantedCount,
                                totalPermissionsCount = permSnapshot.totalCount,
                                onRequestOrOpenPermissions = {
                                    val missing = PermissionUtils.missingRuntimePermissions(context)
                                    if (missing.isNotEmpty()) {
                                        allRuntimePermissionsLauncher.launch(missing)
                                    } else {
                                        onNavigateToSettings()
                                    }
                                },
                                onToggleService = onServiceTap,
                                onOpenCamera = { onNavigateToCamera(false, false) },
                                onPickPhoto = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onSearchContacts = {
                                    if (PermissionUtils.hasContacts(context)) {
                                        viewModel.searchContacts("")
                                    } else {
                                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                    }
                                },
                                onOpenOverlaySettings = {
                                    PermissionUtils.safeLaunchSettingsIntent(
                                        context,
                                        PermissionUtils.buildOverlaySettingsIntent(context)
                                    )
                                }
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 600.dp)
                            .align(Alignment.Center)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        DashboardHeaderBar(
                            assistantName = config.assistantName,
                            runtimeState = runtimeState,
                            onToggleActive = { viewModel.toggleAssistantMode() },
                            onNavigateToSettings = onNavigateToSettings
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OrbHeroStage(
                                runtimeState = runtimeState,
                                partialSpeech = speechState.partialText,
                                rmsLevel = speechState.rmsLevel,
                                hasMicPermission = hasMicPermission,
                                orbSize = 148.dp,
                                onRequestMicForWake = {
                                    allRuntimePermissionsLauncher.launch(PermissionUtils.allRuntimePermissions())
                                }
                            )

                            selectedImageUri?.let { imgUri ->
                                SelectedPhotoAnalysisCard(
                                    imageUri = imgUri,
                                    providerName = config.activeProvider.displayName,
                                    onAnalyze = viewModel::analyzeSelectedImage,
                                    onClear = { viewModel.attachImageForVoiceAnalysis(null) }
                                )
                            }

                            VoiceResponseCard(
                                runtimeState = runtimeState,
                                onCopy = {
                                    clipboard.setText(AnnotatedString(it))
                                    scope.launch { snackbarHostState.showSnackbar("Copied response") }
                                }
                            )

                            if (runtimeState.lastReplyText.isBlank()) {
                                VoiceCommandGuideCard(assistantName = config.assistantName)
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            QuickActionsStrip(
                                isServiceRunning = runtimeState.isServiceRunning,
                                hasOverlayPermission = permSnapshot.hasOverlay,
                                grantedPermissionsCount = permSnapshot.grantedCount,
                                totalPermissionsCount = permSnapshot.totalCount,
                                onRequestOrOpenPermissions = {
                                    val missing = PermissionUtils.missingRuntimePermissions(context)
                                    if (missing.isNotEmpty()) {
                                        allRuntimePermissionsLauncher.launch(missing)
                                    } else {
                                        onNavigateToSettings()
                                    }
                                },
                                onToggleService = onServiceTap,
                                onOpenCamera = { onNavigateToCamera(false, false) },
                                onPickPhoto = {
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onSearchContacts = {
                                    if (PermissionUtils.hasContacts(context)) {
                                        viewModel.searchContacts("")
                                    } else {
                                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                    }
                                },
                                onOpenOverlaySettings = {
                                    PermissionUtils.safeLaunchSettingsIntent(
                                        context,
                                        PermissionUtils.buildOverlaySettingsIntent(context)
                                    )
                                }
                            )

                            VoiceDeckControls(
                                runtimeState = runtimeState,
                                isListening = speechState.isListening,
                                activeProviderName = config.activeProvider.displayName,
                                hasApiKey = hasActiveKey,
                                onMicTap = onMicTap,
                                onStopTap = viewModel::stopGenerationOrSpeech,
                                onToggleActive = viewModel::toggleAssistantMode,
                                onOpenProviderPicker = { showProviderDialog = true },
                                onOpenSettings = onNavigateToSettings
                            )
                        }
                    }
                }
            }
        }
    }

    if (showProviderDialog) {
        QuickProviderDialog(
            activeProvider = config.activeProvider,
            statuses = providerStatuses,
            onSelectProvider = viewModel::selectProvider,
            onOpenProviderSettings = onNavigateToSettings,
            onDismiss = { showProviderDialog = false }
        )
    }

    pendingContactsDialog?.let { (contacts, platform, prefill) ->
        ContactPickerDialog(
            contacts = contacts,
            targetPlatform = platform,
            prefilledMessage = prefill,
            onSelectForMessaging = { contact, chosenPlatform, msg ->
                pendingContactsDialog = null
                pendingMessageDraft = PendingMessageDraft(
                    platform = chosenPlatform,
                    recipientName = contact.displayName,
                    phoneNumber = contact.phoneNumber,
                    messageBody = msg
                )
            },
            onDismiss = { pendingContactsDialog = null }
        )
    }

    pendingMessageDraft?.let { draft ->
        MessageConfirmationDialog(
            initialDraft = draft,
            onConfirmSend = { confirmed ->
                pendingMessageDraft = null
                viewModel.confirmSendExternalMessage(confirmed)
            },
            onCancel = { pendingMessageDraft = null }
        )
    }
}

@Composable
private fun DashboardHeaderBar(
    assistantName: String,
    runtimeState: AssistantRuntimeState,
    onToggleActive: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "শুভ সকাল • Good Morning"
            in 12..16 -> "শুভ দুপুর • Good Afternoon"
            in 17..20 -> "শুভ সন্ধ্যা • Good Evening"
            else -> "শুভ রাত্রি • Good Night"
        }
    }
    val isActive = runtimeState.operatingMode == AssistantOperatingMode.ACTIVE

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            Image(
                painter = painterResource(id = R.drawable.heyjb_icon_art_1796320987998),
                contentDescription = "Hey JB logo",
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, NeonCyan.copy(alpha = 0.75f), CircleShape),
                contentScale = ContentScale.Crop
            )
            Column {
                Text(
                    text = assistantName,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (isActive) EmeraldActive.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .border(
                        1.dp,
                        if (isActive) EmeraldActive else MaterialTheme.colorScheme.outline,
                        RoundedCornerShape(20.dp)
                    )
                    .clickable(onClick = onToggleActive)
                    .testTag("activation_toggle_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = if (isActive) "Deactivate assistant" else "Activate assistant",
                        tint = if (isActive) EmeraldActive else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isActive) "ACTIVE" else "INACTIVE",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isActive) EmeraldActive else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = onNavigateToSettings,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_nav_button")
            ) {
                Icon(Icons.Default.Settings, contentDescription = "Settings")
            }
        }
    }
}

@Composable
private fun OrbHeroStage(
    runtimeState: AssistantRuntimeState,
    partialSpeech: String,
    rmsLevel: Float,
    hasMicPermission: Boolean,
    orbSize: androidx.compose.ui.unit.Dp,
    onRequestMicForWake: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        AiOrb(
            visualState = runtimeState.visualState,
            rmsLevel = rmsLevel,
            size = orbSize
        )

        Text(
            text = when {
                partialSpeech.isNotBlank() -> "\"$partialSpeech\""
                else -> runtimeState.statusMessage
            },
            style = MaterialTheme.typography.titleMedium,
            color = if (runtimeState.visualState == AssistantVisualState.ERROR) RoseError
            else MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp)
        )

        if (runtimeState.lastHeardText.isNotBlank() && partialSpeech.isBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ElectricBlue.copy(alpha = 0.14f),
                modifier = Modifier.border(1.dp, ElectricBlue.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = NeonCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Heard: \"${runtimeState.lastHeardText}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeonCyan,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (runtimeState.operatingMode == AssistantOperatingMode.INACTIVE) {
            if (!hasMicPermission) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = AmberWarn.copy(alpha = 0.16f),
                    modifier = Modifier
                        .border(1.dp, AmberWarn.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onRequestMicForWake)
                        .testTag("grant_mic_wake_banner")
                ) {
                    Text(
                        text = "Tap to allow Microphone for automatic Wake-Up commands",
                        style = MaterialTheme.typography.labelMedium,
                        color = AmberWarn,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            } else {
                Text(
                    text = runtimeState.wakeStatusNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan.copy(alpha = 0.9f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun VoiceResponseCard(
    runtimeState: AssistantRuntimeState,
    onCopy: (String) -> Unit
) {
    AnimatedVisibility(visible = runtimeState.lastReplyText.isNotBlank()) {
        val borderColor = if (runtimeState.lastReplyIsError) RoseError else NeonCyan.copy(alpha = 0.55f)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, borderColor, RoundedCornerShape(20.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = runtimeState.lastReplyProvider ?: "Assistant",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (runtimeState.lastReplyIsError) RoseError else NeonCyan
                    )
                    IconButton(
                        onClick = { onCopy(runtimeState.lastReplyText) },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy response",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = runtimeState.lastReplyText,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun VoiceCommandGuideCard(assistantName: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "হ্যালো! আমি $assistantName (Voice Only)",
                style = MaterialTheme.typography.titleMedium,
                color = NeonCyan
            )
            Text(
                text = "Wake Phrases: \"Hey JB\", \"Hello JB\", \"আত্তা\", \"Besty\", \"নাইমা\", \"assistant\", \"বউ\", \"জান\"",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Voice Commands: \"YouTube খোলো\", \"Open Wi-Fi settings\", \"রাহিমের নাম্বার বের করো\", \"Open camera\", \"এখন কয়টা বাজে\", বা যেকোনো প্রশ্ন বাংলা বা ইংরেজিতে বলুন।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SelectedPhotoAnalysisCard(
    imageUri: Uri,
    providerName: String,
    onAnalyze: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, CyberPurple.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AsyncImage(
                    model = imageUri,
                    contentDescription = "Selected photo for voice analysis",
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Photo Ready for AI Analysis",
                        style = MaterialTheme.typography.titleSmall,
                        color = NeonCyan
                    )
                    Text(
                        text = "Tapping Analyze sends this photo to $providerName.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onClear) {
                    Icon(Icons.Default.Close, contentDescription = "Remove photo")
                }
            }
            Button(
                onClick = onAnalyze,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("analyze_photo_button")
            ) {
                Text("Analyze Photo with Voice Reply")
            }
        }
    }
}

@Composable
private fun QuickActionsStrip(
    isServiceRunning: Boolean,
    hasOverlayPermission: Boolean,
    grantedPermissionsCount: Int,
    totalPermissionsCount: Int,
    onRequestOrOpenPermissions: () -> Unit,
    onToggleService: () -> Unit,
    onOpenCamera: () -> Unit,
    onPickPhoto: () -> Unit,
    onSearchContacts: () -> Unit,
    onOpenOverlaySettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (grantedPermissionsCount < totalPermissionsCount) {
            AssistChip(
                onClick = onRequestOrOpenPermissions,
                label = { Text("Permissions ($grantedPermissionsCount/$totalPermissionsCount)") },
                leadingIcon = {
                    Icon(
                        Icons.Default.AdminPanelSettings,
                        contentDescription = null,
                        tint = AmberWarn,
                        modifier = Modifier.size(16.dp)
                    )
                },
                colors = AssistChipDefaults.assistChipColors(labelColor = AmberWarn),
                modifier = Modifier.testTag("grant_permissions_chip")
            )
        }
        AssistChip(
            onClick = onToggleService,
            label = { Text(if (isServiceRunning) "Wake Service On" else "Wake Service") },
            leadingIcon = {
                Icon(
                    Icons.Default.Bolt,
                    contentDescription = null,
                    tint = if (isServiceRunning) EmeraldActive else NeonCyan,
                    modifier = Modifier.size(16.dp)
                )
            },
            modifier = Modifier.testTag("wake_service_chip")
        )
        AssistChip(
            onClick = onOpenCamera,
            label = { Text("Camera") },
            leadingIcon = { Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.testTag("camera_chip")
        )
        AssistChip(
            onClick = onPickPhoto,
            label = { Text("Photo AI") },
            leadingIcon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.testTag("gallery_chip")
        )
        AssistChip(
            onClick = onSearchContacts,
            label = { Text("Contacts") },
            leadingIcon = { Icon(Icons.Default.Contacts, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.testTag("contacts_chip")
        )
        if (!hasOverlayPermission) {
            AssistChip(
                onClick = onOpenOverlaySettings,
                label = { Text("Enable Bubble") },
                leadingIcon = {
                    Icon(
                        Icons.Default.Layers,
                        contentDescription = null,
                        tint = CyberPurple,
                        modifier = Modifier.size(16.dp)
                    )
                },
                modifier = Modifier.testTag("enable_bubble_chip")
            )
        }
    }
}

@Composable
private fun VoiceDeckControls(
    runtimeState: AssistantRuntimeState,
    isListening: Boolean,
    activeProviderName: String,
    hasApiKey: Boolean,
    onMicTap: () -> Unit,
    onStopTap: () -> Unit,
    onToggleActive: () -> Unit,
    onOpenProviderPicker: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val isBusy = runtimeState.visualState == AssistantVisualState.PROCESSING ||
        runtimeState.visualState == AssistantVisualState.SPEAKING

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ElectricBlue.copy(alpha = 0.16f),
                modifier = Modifier
                    .clickable(onClick = onOpenProviderPicker)
                    .testTag("provider_indicator_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(14.dp))
                    Text(activeProviderName, style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                }
            }

            if (!runtimeState.isOnline) {
                Surface(shape = RoundedCornerShape(12.dp), color = AmberWarn.copy(alpha = 0.2f)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.WifiOff, contentDescription = "Offline", tint = AmberWarn, modifier = Modifier.size(14.dp))
                        Text("Offline Mode", style = MaterialTheme.typography.labelSmall, color = AmberWarn)
                    }
                }
            } else if (!hasApiKey) {
                Text(
                    text = "Add API Key",
                    style = MaterialTheme.typography.labelMedium,
                    color = AmberWarn,
                    modifier = Modifier.clickable(onClick = onOpenSettings)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onToggleActive,
                modifier = Modifier.testTag("activate_deactivate_button")
            ) {
                Text(
                    if (runtimeState.operatingMode == AssistantOperatingMode.ACTIVE) "Sleep" else "Activate"
                )
            }

            Spacer(Modifier.width(18.dp))

            Surface(
                shape = CircleShape,
                color = if (isListening) RoseError else NeonCyan,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onMicTap)
                    .testTag("voice_mic_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (isListening) "Stop listening" else "Speak command",
                        tint = Color.Black,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }

            Spacer(Modifier.width(18.dp))

            if (isBusy) {
                Button(
                    onClick = onStopTap,
                    colors = ButtonDefaults.buttonColors(containerColor = RoseError),
                    modifier = Modifier.testTag("stop_voice_button")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stop")
                }
            } else {
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("quick_settings_button")
                ) {
                    Text("Settings")
                }
            }
        }
    }
}
