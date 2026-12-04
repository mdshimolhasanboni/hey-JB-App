package com.heyjb.assistant.ui.settings

import android.content.Intent
import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.RoseError
import com.heyjb.assistant.domain.model.AppLanguage
import com.heyjb.assistant.domain.model.AppThemeMode
import com.heyjb.assistant.domain.model.AssistantConfigSnapshot
import com.heyjb.assistant.domain.model.BubbleAppearance
import com.heyjb.assistant.domain.model.BubbleSettings
import com.heyjb.assistant.domain.model.PersonalityPreset
import com.heyjb.assistant.domain.model.ResponseStyle
import com.heyjb.assistant.domain.model.VoiceSettings
import com.heyjb.assistant.service.AssistantRuntimeState
import com.heyjb.assistant.speech.InstalledVoiceInfo
import com.heyjb.assistant.utils.PermissionUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeneralAndPersonalitySection(
    config: AssistantConfigSnapshot,
    onSetName: (String) -> Unit,
    onSetTheme: (AppThemeMode) -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetStyle: (ResponseStyle) -> Unit,
    onSetStartActive: (Boolean) -> Unit,
    onSetPersonality: (PersonalityPreset, String?) -> Unit
) {
    var nameDraft by remember(config.assistantName) { mutableStateOf(config.assistantName) }
    var customInstr by remember(config.customPersonalityInstruction) {
        mutableStateOf(config.customPersonalityInstruction)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = nameDraft,
            onValueChange = {
                nameDraft = it
                onSetName(it)
            },
            label = { Text("Assistant Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Text("Theme", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = config.themeMode == mode,
                    onClick = { onSetTheme(mode) },
                    label = { Text(mode.label) }
                )
            }
        }

        Text("Language", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLanguage.entries.forEach { lang ->
                FilterChip(
                    selected = config.language == lang,
                    onClick = { onSetLanguage(lang) },
                    label = { Text(lang.label) }
                )
            }
        }

        Text("Default Response Style", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ResponseStyle.entries.forEach { st ->
                FilterChip(
                    selected = config.responseStyle == st,
                    onClick = { onSetStyle(st) },
                    label = { Text(st.label) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Start Active on Launch", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Default is Inactive for privacy. Enable only if you want Active mode immediately on launch.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = config.startActiveOnLaunch, onCheckedChange = onSetStartActive)
        }

        Spacer(Modifier.height(4.dp))
        Text("Personality Preset", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PersonalityPreset.entries.forEach { preset ->
                FilterChip(
                    selected = config.personalityPreset == preset,
                    onClick = { onSetPersonality(preset, customInstr) },
                    label = { Text(preset.label) }
                )
            }
        }

        OutlinedTextField(
            value = customInstr,
            onValueChange = {
                customInstr = it
                onSetPersonality(config.personalityPreset, it)
            },
            label = { Text("Custom Personality Instructions") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun VoiceSettingsSection(
    config: AssistantConfigSnapshot,
    voices: List<InstalledVoiceInfo>,
    isSpeaking: Boolean,
    isPaused: Boolean,
    bengaliFemaleAvailable: Boolean,
    bengaliAnyAvailable: Boolean,
    ttsAvailable: Boolean,
    onUpdateVoice: (VoiceSettings) -> Unit,
    onTestVoice: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onRefreshVoices: () -> Unit
) {
    val context = LocalContext.current
    val vs = config.voiceSettings
    var showVoicePicker by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!ttsAvailable) {
            Text(
                "Android TextToSpeech engine is unavailable on this device.",
                style = MaterialTheme.typography.bodyMedium,
                color = RoseError
            )
        } else if (!bengaliFemaleAvailable) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = AmberWarn.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (bengaliAnyAvailable) {
                            "Bengali voice pack installed, but no dedicated Bengali female voice was reported by your TTS engine. Hey JB will use the closest available Bengali/English voice."
                        } else {
                            "No Bengali TTS voice pack is currently installed on this device. Install Google Speech Recognition & Synthesis Bengali data or pick an installed voice below."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = AmberWarn
                    )
                    OutlinedButton(onClick = {
                        runCatching {
                            context.startActivity(
                                Intent("com.android.settings.TTS_SETTINGS")
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }) {
                        Text("Open Android TTS Settings")
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Spoken Voice Replies", style = MaterialTheme.typography.titleMedium)
            Switch(
                checked = vs.spokenRepliesEnabled,
                onCheckedChange = { onUpdateVoice(vs.copy(spokenRepliesEnabled = it)) }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Prefer Female Voice", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Automatically prioritizes installed female Bengali & English voices.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = vs.preferFemaleVoice,
                onCheckedChange = { onUpdateVoice(vs.copy(preferFemaleVoice = it)) }
            )
        }

        OutlinedButton(
            onClick = {
                onRefreshVoices()
                showVoicePicker = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            val selectedLabel = vs.selectedVoiceName.ifBlank { "Auto-select Best Female Voice" }
            Text("Installed Voice: $selectedLabel")
        }

        Text("Speech Speed: ${"%.2f".format(vs.speechRate)}x", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = vs.speechRate,
            onValueChange = { onUpdateVoice(vs.copy(speechRate = it)) },
            valueRange = 0.6f..1.8f
        )

        Text("Voice Pitch: ${"%.2f".format(vs.speechPitch)}", style = MaterialTheme.typography.labelMedium)
        Slider(
            value = vs.speechPitch,
            onValueChange = { onUpdateVoice(vs.copy(speechPitch = it)) },
            valueRange = 0.7f..1.5f
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onTestVoice) { Text("Test Voice") }
            if (isSpeaking) {
                OutlinedButton(onClick = onPause) { Text("Pause") }
            } else if (isPaused) {
                OutlinedButton(onClick = onResume) { Text("Resume") }
            }
            if (isSpeaking || isPaused) {
                OutlinedButton(onClick = onStop) { Text("Stop") }
            }
        }
    }

    if (showVoicePicker) {
        AlertDialog(
            onDismissRequest = { showVoicePicker = false },
            title = { Text("Select Installed Voice (${voices.size})") },
            text = {
                LazyColumn(modifier = Modifier.height(300.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateVoice(vs.copy(selectedVoiceName = ""))
                                    showVoicePicker = false
                                }
                        ) {
                            Text(
                                "Auto-select Best Female Voice",
                                modifier = Modifier.padding(12.dp),
                                color = NeonCyan
                            )
                        }
                    }
                    items(voices, key = { it.name }) { voice ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateVoice(vs.copy(selectedVoiceName = voice.name))
                                    showVoicePicker = false
                                }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(voice.displayLabel, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${voice.localeTag} • ${if (voice.requiresNetwork) "Network" else "Offline"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showVoicePicker = false }) { Text("Close") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BubbleServiceAndPrivacySection(
    config: AssistantConfigSnapshot,
    runtimeState: AssistantRuntimeState,
    onUpdateBubble: (BubbleSettings) -> Unit,
    onStartService: () -> Unit,
    onStopService: () -> Unit,
    onClearHistory: () -> Unit,
    onDeleteAllKeys: () -> Unit
) {
    val context = LocalContext.current
    val perms = PermissionUtils.snapshot(context)
    var confirmClearHistory by remember { mutableStateOf(false) }
    var confirmDeleteKeys by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Floating Visual Bubble", style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Enable Floating Bubble", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Visual status indicator only (never clickable for commands). Strictly hidden in Inactive mode.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = config.bubbleSettings.enabled,
                onCheckedChange = { onUpdateBubble(config.bubbleSettings.copy(enabled = it)) }
            )
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BubbleAppearance.entries.forEach { appearance ->
                FilterChip(
                    selected = config.bubbleSettings.appearance == appearance,
                    onClick = { onUpdateBubble(config.bubbleSettings.copy(appearance = appearance)) },
                    label = { Text(appearance.label) }
                )
            }
        }

        if (!perms.hasOverlay) {
            OutlinedButton(onClick = { context.startActivity(PermissionUtils.buildOverlaySettingsIntent(context)) }) {
                Text("Grant Overlay Permission (Display over other apps)")
            }
        }

        Spacer(Modifier.height(4.dp))
        Text("Foreground Service & Android Restrictions", style = MaterialTheme.typography.titleMedium)
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (runtimeState.isServiceRunning) "Service Status: RUNNING" else "Service Status: STOPPED",
                    color = if (runtimeState.isServiceRunning) EmeraldActive else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = "Android ${Build.VERSION.RELEASE} shows a persistent microphone/service notification whenever background wake standby is running. OS battery savers or background restrictions may pause microphone access; use Manual Activation anytime.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onStartService, enabled = !runtimeState.isServiceRunning) { Text("Start Service") }
                    OutlinedButton(onClick = onStopService, enabled = runtimeState.isServiceRunning) { Text("Stop Service") }
                }
                if (!perms.isIgnoringBatteryOptimizations) {
                    OutlinedButton(onClick = {
                        context.startActivity(PermissionUtils.buildBatteryOptimizationIntent(context))
                    }) {
                        Text("Battery Optimization Settings")
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Text("Permissions & Privacy Controls", style = MaterialTheme.typography.titleMedium)
        Text(
            "Mic: ${yesNo(perms.hasMicrophone)} • Overlay: ${yesNo(perms.hasOverlay)} • Contacts: ${yesNo(perms.hasContacts)} • Camera: ${yesNo(perms.hasCamera)} • Notifications: ${yesNo(perms.hasNotifications)}",
            style = MaterialTheme.typography.labelSmall,
            color = NeonCyan
        )
        Text(
            "All chat history is stored locally in Room. Hey JB never secretly records audio, captures images, or accesses banking/payment apps.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { context.startActivity(PermissionUtils.buildAppDetailsIntent(context)) }) {
                Text("App Permissions")
            }
            OutlinedButton(
                onClick = { confirmClearHistory = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseError)
            ) { Text("Clear History") }
            OutlinedButton(
                onClick = { confirmDeleteKeys = true },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RoseError)
            ) { Text("Delete Keys") }
        }
    }

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("Clear Conversation History?") },
            text = { Text("Delete all local conversations and messages permanently?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = RoseError),
                    onClick = {
                        onClearHistory()
                        confirmClearHistory = false
                    }
                ) { Text("Clear All") }
            },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text("Cancel") } }
        )
    }

    if (confirmDeleteKeys) {
        AlertDialog(
            onDismissRequest = { confirmDeleteKeys = false },
            title = { Text("Delete All API Keys?") },
            text = { Text("Remove all encrypted AI provider API keys from this device?") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = RoseError),
                    onClick = {
                        onDeleteAllKeys()
                        confirmDeleteKeys = false
                    }
                ) { Text("Delete Keys") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteKeys = false }) { Text("Cancel") } }
        )
    }
}

private fun yesNo(v: Boolean): String = if (v) "Granted" else "Off"
