package com.heyjb.assistant.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    initialTab: Int = 0,
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel()
) {
    val tabs = listOf(
        "General & AI Persona",
        "Wake-Up Commands",
        "Voice (TTS)",
        "AI Providers",
        "Bubble, Service & Privacy"
    )
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, tabs.lastIndex)) }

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
                title = { Text("Hey JB Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                edgePadding = 12.dp,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title) }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                when (selectedTab) {
                    0 -> GeneralAndPersonalitySection(
                        config = config,
                        onSetName = viewModel::setAssistantName,
                        onSetTheme = viewModel::setThemeMode,
                        onSetLanguage = viewModel::setLanguage,
                        onSetStyle = viewModel::setResponseStyle,
                        onSetStartActive = viewModel::setStartActiveOnLaunch,
                        onSetPersonality = viewModel::setPersonality
                    )
                    1 -> WakeCommandsSettingsSection(
                        config = config,
                        wakePhrases = wakePhrases,
                        onSetWakeMode = viewModel::setWakeEngineMode,
                        onAddPhrase = viewModel::addWakePhrase,
                        onUpdatePhrase = viewModel::updateWakePhrase,
                        onTogglePhrase = viewModel::toggleWakePhrase,
                        onDeletePhrase = viewModel::deleteCustomWakePhrase,
                        onTestReply = viewModel::testWakePhraseReply
                    )
                    2 -> VoiceSettingsSection(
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
                    3 -> AiProviderSettingsSection(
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
                    4 -> BubbleServiceAndPrivacySection(
                        config = config,
                        runtimeState = runtimeState,
                        onUpdateBubble = viewModel::updateBubbleSettings,
                        onStartService = viewModel::startForegroundService,
                        onStopService = viewModel::stopForegroundService,
                        onClearHistory = viewModel::clearAllHistory,
                        onDeleteAllKeys = viewModel::deleteAllApiKeys
                    )
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}
