package com.heyjb.assistant.ui.dashboard

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.RoseError
import com.heyjb.assistant.database.entity.MessageSender
import com.heyjb.assistant.domain.model.AssistantOperatingMode
import com.heyjb.assistant.domain.model.AssistantVisualState
import com.heyjb.assistant.domain.model.ContactSearchResult
import com.heyjb.assistant.domain.model.MessagingPlatform
import com.heyjb.assistant.domain.model.PendingMessageDraft
import com.heyjb.assistant.service.AssistantRuntimeState
import com.heyjb.assistant.service.AssistantUiEvent
import com.heyjb.assistant.ui.components.AiOrb
import com.heyjb.assistant.ui.components.ChatComposerBar
import com.heyjb.assistant.ui.components.ChatMessageBubble
import com.heyjb.assistant.ui.components.ContactPickerDialog
import com.heyjb.assistant.ui.components.MessageConfirmationDialog
import com.heyjb.assistant.ui.components.QuickProviderDialog
import com.heyjb.assistant.ui.components.TypingIndicatorBubble
import com.heyjb.assistant.utils.PermissionUtils
import kotlinx.coroutines.launch
import java.util.Calendar

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    capturedImageUri: Uri?,
    onConsumeCapturedImage: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToSettings: (initialTab: Int) -> Unit,
    onNavigateToCamera: (startFront: Boolean, videoMode: Boolean) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val runtimeState by viewModel.runtimeState.collectAsStateWithLifecycle()
    val speechState by viewModel.speechState.collectAsStateWithLifecycle()
    val config by viewModel.config.collectAsStateWithLifecycle()
    val providerStatuses by viewModel.providerStatuses.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val inputText by viewModel.inputText.collectAsStateWithLifecycle()
    val attachedImageUri by viewModel.attachedImageUri.collectAsStateWithLifecycle()

    var showProviderDialog by remember { mutableStateOf(false) }
    var pendingContactsDialog by remember { mutableStateOf<Triple<List<ContactSearchResult>, MessagingPlatform?, String>?>(null) }
    var pendingMessageDraft by remember { mutableStateOf<PendingMessageDraft?>(null) }

    // Consume photo captured from CameraScreen
    LaunchedEffect(capturedImageUri) {
        if (capturedImageUri != null) {
            viewModel.attachImage(capturedImageUri)
            onConsumeCapturedImage()
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImage(uri)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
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
                is AssistantUiEvent.ShowSnackbar -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val activeStatus = providerStatuses.firstOrNull { it.provider == config.activeProvider }
    val hasActiveKey = activeStatus?.hasApiKey == true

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
            // Subtle atmospheric backdrop art
            Image(
                painter = painterResource(id = R.drawable.img_orb_backdrop_1796320989973),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .alpha(0.22f),
                contentScale = ContentScale.Crop
            )

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                val isWide = maxWidth >= 720.dp

                if (isWide) {
                    // Expanded tablet/foldable two-pane layout
                    Row(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .weight(0.42f)
                                .fillMaxHeight()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            DashboardHeaderBar(
                                assistantName = config.assistantName,
                                runtimeState = runtimeState,
                                onToggleActive = { viewModel.toggleAssistantMode() },
                                onNavigateToHistory = onNavigateToHistory,
                                onNavigateToSettings = { onNavigateToSettings(0) }
                            )
                            OrbStatusSection(
                                runtimeState = runtimeState,
                                partialSpeech = speechState.partialText,
                                rmsLevel = speechState.rmsLevel,
                                activeProviderName = config.activeProvider.displayName,
                                hasApiKey = hasActiveKey,
                                onOpenProviderPicker = { showProviderDialog = true },
                                onQuickSettings = { onNavigateToSettings(1) }
                            )
                            QuickActionsStrip(
                                isServiceRunning = runtimeState.isServiceRunning,
                                hasOverlayPermission = PermissionUtils.hasOverlay(context),
                                onNewChat = { viewModel.startNewConversation() },
                                onToggleService = {
                                    if (!runtimeState.isServiceRunning &&
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !PermissionUtils.hasNotifications(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.toggleForegroundService()
                                    }
                                },
                                onSearchContacts = {
                                    if (PermissionUtils.hasContacts(context)) {
                                        viewModel.searchContacts("")
                                    } else {
                                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                    }
                                },
                                onOpenOverlaySettings = {
                                    context.startActivity(PermissionUtils.buildOverlaySettingsIntent(context))
                                }
                            )
                        }

                        ChatPane(
                            modifier = Modifier
                                .weight(0.58f)
                                .fillMaxHeight(),
                            messages = messages,
                            runtimeState = runtimeState,
                            config = config,
                            inputText = inputText,
                            attachedImageUri = attachedImageUri,
                            listState = listState,
                            onCopy = {
                                clipboard.setText(AnnotatedString(it))
                                scope.launch { snackbarHostState.showSnackbar("Copied to clipboard") }
                            },
                            onRetry = { idx ->
                                val prevUser = messages.take(idx).lastOrNull { it.sender == MessageSender.USER }
                                if (prevUser != null) viewModel.retryPrompt(prevUser.content)
                            },
                            onInputChange = viewModel::updateInputText,
                            onClearAttachment = { viewModel.attachImage(null) },
                            onPickImage = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onOpenCamera = { onNavigateToCamera(false, false) },
                            onToggleMic = {
                                if (PermissionUtils.hasMicrophone(context)) {
                                    viewModel.toggleMicrophone()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onSend = viewModel::sendCurrentInput,
                            onStopGeneration = viewModel::stopGenerationOrSpeech
                        )
                    }
                } else {
                    // Phone portrait responsive vertical layout
                    Column(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            DashboardHeaderBar(
                                assistantName = config.assistantName,
                                runtimeState = runtimeState,
                                onToggleActive = { viewModel.toggleAssistantMode() },
                                onNavigateToHistory = onNavigateToHistory,
                                onNavigateToSettings = { onNavigateToSettings(0) }
                            )

                            OrbCompactRow(
                                runtimeState = runtimeState,
                                partialSpeech = speechState.partialText,
                                rmsLevel = speechState.rmsLevel,
                                activeProviderName = config.activeProvider.displayName,
                                hasApiKey = hasActiveKey,
                                onOpenProviderPicker = { showProviderDialog = true },
                                onOpenProviderSettings = { onNavigateToSettings(3) }
                            )

                            QuickActionsStrip(
                                isServiceRunning = runtimeState.isServiceRunning,
                                hasOverlayPermission = PermissionUtils.hasOverlay(context),
                                onNewChat = { viewModel.startNewConversation() },
                                onToggleService = {
                                    if (!runtimeState.isServiceRunning &&
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        !PermissionUtils.hasNotifications(context)
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        viewModel.toggleForegroundService()
                                    }
                                },
                                onSearchContacts = {
                                    if (PermissionUtils.hasContacts(context)) {
                                        viewModel.searchContacts("")
                                    } else {
                                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                    }
                                },
                                onOpenOverlaySettings = {
                                    context.startActivity(PermissionUtils.buildOverlaySettingsIntent(context))
                                }
                            )
                        }

                        ChatPane(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            messages = messages,
                            runtimeState = runtimeState,
                            config = config,
                            inputText = inputText,
                            attachedImageUri = attachedImageUri,
                            listState = listState,
                            onCopy = {
                                clipboard.setText(AnnotatedString(it))
                                scope.launch { snackbarHostState.showSnackbar("Copied to clipboard") }
                            },
                            onRetry = { idx ->
                                val prevUser = messages.take(idx).lastOrNull { it.sender == MessageSender.USER }
                                if (prevUser != null) viewModel.retryPrompt(prevUser.content)
                            },
                            onInputChange = viewModel::updateInputText,
                            onClearAttachment = { viewModel.attachImage(null) },
                            onPickImage = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onOpenCamera = { onNavigateToCamera(false, false) },
                            onToggleMic = {
                                if (PermissionUtils.hasMicrophone(context)) {
                                    viewModel.toggleMicrophone()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            onSend = viewModel::sendCurrentInput,
                            onStopGeneration = viewModel::stopGenerationOrSpeech
                        )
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
            onOpenProviderSettings = { onNavigateToSettings(3) },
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
    onNavigateToHistory: () -> Unit,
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
                    .size(42.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, NeonCyan.copy(alpha = 0.7f), CircleShape),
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

        Row(verticalAlignment = Alignment.CenterVertically) {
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
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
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
                onClick = onNavigateToHistory,
                modifier = Modifier.testTag("history_nav_button")
            ) {
                Icon(Icons.Default.History, contentDescription = "Conversation History")
            }

            IconButton(
                onClick = onNavigateToSettings,
                modifier = Modifier.testTag("settings_nav_button")
            ) {
                Icon(Icons.Default.Settings, contentDescription = "Settings")
            }
        }
    }
}

@Composable
private fun OrbCompactRow(
    runtimeState: AssistantRuntimeState,
    partialSpeech: String,
    rmsLevel: Float,
    activeProviderName: String,
    hasApiKey: Boolean,
    onOpenProviderPicker: () -> Unit,
    onOpenProviderSettings: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AiOrb(
                visualState = runtimeState.visualState,
                rmsLevel = rmsLevel,
                size = 86.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (partialSpeech.isNotBlank()) "\"$partialSpeech\"" else runtimeState.statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (runtimeState.visualState == AssistantVisualState.ERROR) RoseError
                    else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ElectricBlue.copy(alpha = 0.16f),
                        modifier = Modifier
                            .clickable(onClick = onOpenProviderPicker)
                            .testTag("provider_indicator_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = activeProviderName,
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan
                            )
                        }
                    }

                    if (!runtimeState.isOnline) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AmberWarn.copy(alpha = 0.2f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.WifiOff,
                                    contentDescription = "Offline",
                                    tint = AmberWarn,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text("Offline", style = MaterialTheme.typography.labelSmall, color = AmberWarn)
                            }
                        }
                    } else if (!hasApiKey) {
                        Text(
                            text = "Add API Key",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberWarn,
                            modifier = Modifier.clickable(onClick = onOpenProviderSettings)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrbStatusSection(
    runtimeState: AssistantRuntimeState,
    partialSpeech: String,
    rmsLevel: Float,
    activeProviderName: String,
    hasApiKey: Boolean,
    onOpenProviderPicker: () -> Unit,
    onQuickSettings: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AiOrb(
            visualState = runtimeState.visualState,
            rmsLevel = rmsLevel,
            size = 152.dp
        )
        Text(
            text = if (partialSpeech.isNotBlank()) "\"$partialSpeech\"" else runtimeState.statusMessage,
            style = MaterialTheme.typography.bodyLarge,
            color = if (runtimeState.visualState == AssistantVisualState.ERROR) RoseError
            else MaterialTheme.colorScheme.onSurface
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AssistChip(
                onClick = onOpenProviderPicker,
                label = { Text(activeProviderName) },
                leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
            if (!hasApiKey) {
                AssistChip(
                    onClick = onQuickSettings,
                    label = { Text("Setup API Key") },
                    colors = AssistChipDefaults.assistChipColors(labelColor = AmberWarn)
                )
            }
        }
    }
}

@Composable
private fun QuickActionsStrip(
    isServiceRunning: Boolean,
    hasOverlayPermission: Boolean,
    onNewChat: () -> Unit,
    onToggleService: () -> Unit,
    onSearchContacts: () -> Unit,
    onOpenOverlaySettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AssistChip(
            onClick = onNewChat,
            label = { Text("New Chat") },
            leadingIcon = { Icon(Icons.Default.AddComment, contentDescription = null, modifier = Modifier.size(16.dp)) },
            modifier = Modifier.testTag("new_chat_chip")
        )
        AssistChip(
            onClick = onToggleService,
            label = { Text(if (isServiceRunning) "Wake Standby On" else "Start Wake Service") },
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
private fun ChatPane(
    modifier: Modifier,
    messages: List<com.heyjb.assistant.database.entity.MessageEntity>,
    runtimeState: AssistantRuntimeState,
    config: com.heyjb.assistant.domain.model.AssistantConfigSnapshot,
    inputText: String,
    attachedImageUri: Uri?,
    listState: androidx.compose.foundation.lazy.LazyListState,
    onCopy: (String) -> Unit,
    onRetry: (Int) -> Unit,
    onInputChange: (String) -> Unit,
    onClearAttachment: () -> Unit,
    onPickImage: () -> Unit,
    onOpenCamera: () -> Unit,
    onToggleMic: () -> Unit,
    onSend: () -> Unit,
    onStopGeneration: () -> Unit
) {
    Column(modifier = modifier) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "হ্যালো! আমি ${config.assistantName}",
                                style = MaterialTheme.typography.titleLarge,
                                color = NeonCyan
                            )
                            Text(
                                text = "Speak in বাংলা, English, or Banglish—say \"Hey JB\", \"আত্তা\", \"Besty\", or tap Activate / type below. You can also open apps, search contacts, prepare WhatsApp/Messenger messages, use CameraX, or analyze photos.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(messages, key = { _, msg -> msg.id }) { index, message ->
                    ChatMessageBubble(
                        message = message,
                        onCopy = onCopy,
                        onRetry = if (message.isError) {
                            { onRetry(index) }
                        } else null
                    )
                }
            }

            if (runtimeState.visualState == AssistantVisualState.PROCESSING) {
                item {
                    TypingIndicatorBubble(config.activeProvider.displayName)
                }
            }
        }

        ChatComposerBar(
            inputText = inputText,
            onInputChange = onInputChange,
            attachedImageUri = attachedImageUri,
            activeProvider = config.activeProvider,
            visualState = runtimeState.visualState,
            onClearAttachment = onClearAttachment,
            onPickImage = onPickImage,
            onOpenCamera = onOpenCamera,
            onToggleMic = onToggleMic,
            onSend = onSend,
            onStopGeneration = onStopGeneration
        )
    }
}
