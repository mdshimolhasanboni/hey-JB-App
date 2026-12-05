package com.heyjb.assistant.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.NeonCyan
import com.heyjb.assistant.utils.PermissionUtils

enum class SettingsCategory(
    val title: String,
    val icon: ImageVector,
    val accent: Color
) {
    GENERAL("General Settings", Icons.Default.Tune, ElectricBlue),
    AI_API("AI API", Icons.Default.AutoAwesome, NeonCyan),
    PERMISSIONS("Device Control & Permissions", Icons.Default.AdminPanelSettings, EmeraldActive),
    WAKE_COMMANDS("Wake-Up Commands", Icons.Default.GraphicEq, EmeraldActive),
    VOICE_TTS("Voice Settings (TTS)", Icons.Default.RecordVoiceOver, CyberPurple),
    PERSONALITY("Assistant Personality", Icons.Default.Face, NeonCyan),
    BUBBLE_PRIVACY("Bubble, Service & Privacy", Icons.Default.Security, ElectricBlue)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel()
) {
    var selectedCategory by rememberSaveable { mutableStateOf<SettingsCategory?>(null) }

    BackHandler(enabled = selectedCategory != null) {
        selectedCategory = null
    }

    val config by viewModel.config.collectAsStateWithLifecycle()
    val providerStatuses by viewModel.providerStatuses.collectAsStateWithLifecycle()
    val wakePhrases by viewModel.wakePhrases.collectAsStateWithLifecycle()
    val runtimeState by viewModel.runtimeState.collectAsStateWithLifecycle()
    val providerTests by viewModel.providerTests.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
    val isPaused by viewModel.isPaused.collectAsStateWithLifecycle()
    val bengaliFemaleAvailable by viewModel.bengaliFemaleAvailable.collectAsStateWithLifecycle()
    val bengaliAnyAvailable by viewModel.bengaliAnyAvailable.collectAsStateWithLifecycle()
    val ttsAvailable by viewModel.ttsAvailable.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = selectedCategory?.title ?: "Hey JB Settings",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (selectedCategory != null) {
                                selectedCategory = null
                            } else {
                                onBack()
                            }
                        },
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        AnimatedContent(
            targetState = selectedCategory,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding(),
            label = "settings_category_transition"
        ) { activeCategory ->
            if (activeCategory == null) {
                // Main vertical list of separate clickable settings tabs
                val context = LocalContext.current
                val permSnap = PermissionUtils.snapshot(context)
                val configuredKeysCount = providerStatuses.count { it.hasApiKey }
                val enabledWakeCount = wakePhrases.count { it.isEnabled }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsTabRowItem(
                            category = SettingsCategory.GENERAL,
                            subtitle = "${config.assistantName} • ${config.language.label} • ${config.themeMode.label}",
                            onClick = { selectedCategory = SettingsCategory.GENERAL }
                        )

                        SettingsTabRowItem(
                            category = SettingsCategory.AI_API,
                            subtitle = "Default: ${config.activeProvider.displayName} • $configuredKeysCount key(s) configured",
                            onClick = { selectedCategory = SettingsCategory.AI_API }
                        )

                        SettingsTabRowItem(
                            category = SettingsCategory.PERMISSIONS,
                            subtitle = "${permSnap.grantedCount}/${permSnap.totalCount} granted • Accessibility, Device Admin & System Control",
                            onClick = { selectedCategory = SettingsCategory.PERMISSIONS }
                        )

                        SettingsTabRowItem(
                            category = SettingsCategory.WAKE_COMMANDS,
                            subtitle = "$enabledWakeCount / ${wakePhrases.size} wake phrases enabled",
                            onClick = { selectedCategory = SettingsCategory.WAKE_COMMANDS }
                        )

                        SettingsTabRowItem(
                            category = SettingsCategory.VOICE_TTS,
                            subtitle = if (config.voiceSettings.spokenRepliesEnabled) {
                                "Spoken replies On • Speed ${"%.1f".format(config.voiceSettings.speechRate)}x"
                            } else {
                                "Spoken replies Muted"
                            },
                            onClick = { selectedCategory = SettingsCategory.VOICE_TTS }
                        )

                        SettingsTabRowItem(
                            category = SettingsCategory.PERSONALITY,
                            subtitle = "Preset: ${config.personalityPreset.label}",
                            onClick = { selectedCategory = SettingsCategory.PERSONALITY }
                        )

                        SettingsTabRowItem(
                            category = SettingsCategory.BUBBLE_PRIVACY,
                            subtitle = "Wake Service: ${if (runtimeState.isServiceRunning) "Running" else "Stopped"} • Bubble: ${if (config.bubbleSettings.enabled) "On" else "Off"}",
                            onClick = { selectedCategory = SettingsCategory.BUBBLE_PRIVACY }
                        )

                        Spacer(Modifier.height(24.dp))
                    }
                }
            } else {
                // Dedicated detail view for the selected settings tab
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                    ) {
                        when (activeCategory) {
                            SettingsCategory.GENERAL -> GeneralSettingsSection(
                                config = config,
                                onSetName = viewModel::setAssistantName,
                                onSetTheme = viewModel::setThemeMode,
                                onSetLanguage = viewModel::setLanguage,
                                onSetStyle = viewModel::setResponseStyle,
                                onSetStartActive = viewModel::setStartActiveOnLaunch
                            )
                            SettingsCategory.AI_API -> AiProviderSettingsSection(
                                config = config,
                                statuses = providerStatuses,
                                testStates = providerTests,
                                onSetActive = viewModel::setActiveProvider,
                                onSaveKey = viewModel::saveApiKey,
                                onDeleteKey = viewModel::deleteApiKey,
                                onSetModel = viewModel::setProviderModel,
                                onSetBaseUrl = viewModel::setProviderBaseUrl,
                                onTestConnection = viewModel::testProviderConnection
                            )
                            SettingsCategory.PERMISSIONS -> DevicePermissionsSection(
                                onRuntimePermissionsUpdated = viewModel::onPermissionsUpdated
                            )
                            SettingsCategory.WAKE_COMMANDS -> WakeCommandsSettingsSection(
                                config = config,
                                wakePhrases = wakePhrases,
                                onSetWakeMode = viewModel::setWakeEngineMode,
                                onAddPhrase = viewModel::addWakePhrase,
                                onUpdatePhrase = viewModel::updateWakePhrase,
                                onTogglePhrase = viewModel::toggleWakePhrase,
                                onDeletePhrase = viewModel::deleteCustomWakePhrase,
                                onTestReply = viewModel::testWakePhraseReply
                            )
                            SettingsCategory.VOICE_TTS -> VoiceSettingsSection(
                                config = config,
                                voices = availableVoices,
                                isSpeaking = isSpeaking,
                                isPaused = isPaused,
                                bengaliFemaleAvailable = bengaliFemaleAvailable,
                                bengaliAnyAvailable = bengaliAnyAvailable,
                                ttsAvailable = ttsAvailable,
                                onUpdateVoice = viewModel::updateVoiceSettings,
                                onTestVoice = { viewModel.testTtsVoice(config.voiceSettings, config.language) },
                                onPause = viewModel::pauseTts,
                                onResume = viewModel::resumeTts,
                                onStop = viewModel::stopTts,
                                onRefreshVoices = viewModel::refreshVoices
                            )
                            SettingsCategory.PERSONALITY -> PersonalitySettingsSection(
                                config = config,
                                onSetPersonality = viewModel::setPersonality
                            )
                            SettingsCategory.BUBBLE_PRIVACY -> BubbleServiceAndPrivacySection(
                                config = config,
                                runtimeState = runtimeState,
                                onUpdateBubble = viewModel::updateBubbleSettings,
                                onStartService = viewModel::startForegroundService,
                                onStopService = viewModel::stopForegroundService,
                                onDeleteAllKeys = viewModel::deleteAllApiKeys
                            )
                        }
                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTabRowItem(
    category: SettingsCategory,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("settings_tab_${category.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(category.accent.copy(alpha = 0.16f))
                    .border(1.dp, category.accent.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = category.icon,
                    contentDescription = null,
                    tint = category.accent,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = category.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open ${category.title}",
                tint = NeonCyan,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}
