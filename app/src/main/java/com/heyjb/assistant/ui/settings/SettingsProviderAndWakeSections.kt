package com.heyjb.assistant.ui.settings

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.RoseError
import com.heyjb.assistant.database.entity.WakePhraseEntity
import com.heyjb.assistant.domain.model.AiProviderType
import com.heyjb.assistant.domain.model.AssistantConfigSnapshot
import com.heyjb.assistant.domain.model.ProviderCredentialStatus
import com.heyjb.assistant.domain.model.WakeEngineMode

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiProviderSettingsSection(
    config: AssistantConfigSnapshot,
    statuses: List<ProviderCredentialStatus>,
    testStates: Map<AiProviderType, ProviderTestState>,
    onSetActive: (AiProviderType) -> Unit,
    onSaveKey: (AiProviderType, String) -> Unit,
    onDeleteKey: (AiProviderType) -> Unit,
    onSetModel: (AiProviderType, String) -> Unit,
    onSetBaseUrl: (AiProviderType, String) -> Unit,
    onTestConnection: (AiProviderType) -> Unit
) {
    var editingKeyProvider by remember { mutableStateOf<AiProviderType?>(null) }
    var keyDraft by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "API keys are encrypted on-device using Android Keystore (AES-256-GCM) and never displayed in full after saving.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        statuses.forEach { st ->
            val isDefault = st.provider == config.activeProvider
            val testState = testStates[st.provider]
            var customModelDraft by remember(st.selectedModel) { mutableStateOf(st.selectedModel) }
            var baseUrlDraft by remember(st.customBaseUrl) { mutableStateOf(st.customBaseUrl) }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (isDefault) NeonCyan else MaterialTheme.colorScheme.outline,
                        RoundedCornerShape(16.dp)
                    )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(st.provider.displayName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Key: ${st.maskedKey}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (st.hasApiKey) EmeraldActive else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (isDefault) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Default", style = MaterialTheme.typography.labelMedium, color = NeonCyan)
                            }
                        } else {
                            OutlinedButton(onClick = { onSetActive(st.provider) }) {
                                Text("Set Default")
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        st.provider.availableModels.forEach { modelOpt ->
                            FilterChip(
                                selected = st.selectedModel == modelOpt,
                                onClick = {
                                    customModelDraft = modelOpt
                                    onSetModel(st.provider, modelOpt)
                                },
                                label = { Text(modelOpt, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = customModelDraft,
                        onValueChange = {
                            customModelDraft = it
                            onSetModel(st.provider, it)
                        },
                        label = { Text("Model ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (st.provider == AiProviderType.CUSTOM_OPENAI) {
                        OutlinedTextField(
                            value = baseUrlDraft,
                            onValueChange = {
                                baseUrlDraft = it
                                onSetBaseUrl(st.provider, it)
                            },
                            label = { Text("Base URL (OpenAI-compatible)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                editingKeyProvider = st.provider
                                keyDraft = ""
                            },
                            modifier = Modifier.testTag("edit_key_${st.provider.name}")
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (st.hasApiKey) "Update Key" else "Add Key")
                        }

                        OutlinedButton(
                            onClick = { onTestConnection(st.provider) },
                            enabled = st.hasApiKey && testState?.isTesting != true,
                            modifier = Modifier.testTag("test_conn_${st.provider.name}")
                        ) {
                            if (testState?.isTesting == true) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(6.dp))
                            }
                            Text("Test")
                        }

                        if (st.hasApiKey) {
                            IconButton(
                                onClick = { onDeleteKey(st.provider) },
                                modifier = Modifier.testTag("delete_key_${st.provider.name}")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete API Key", tint = RoseError)
                            }
                        }
                    }

                    testState?.statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                testState.isTesting -> NeonCyan
                                testState.isSuccess -> EmeraldActive
                                else -> RoseError
                            }
                        )
                    }
                }
            }
        }
    }

    editingKeyProvider?.let { target ->
        AlertDialog(
            onDismissRequest = { editingKeyProvider = null },
            title = { Text("${target.displayName} API Key") },
            text = {
                OutlinedTextField(
                    value = keyDraft,
                    onValueChange = { keyDraft = it },
                    label = { Text("Paste API Key") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveKey(target, keyDraft)
                        editingKeyProvider = null
                    },
                    enabled = keyDraft.isNotBlank()
                ) { Text("Encrypt & Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingKeyProvider = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun WakeCommandsSettingsSection(
    config: AssistantConfigSnapshot,
    wakePhrases: List<WakePhraseEntity>,
    onSetWakeMode: (WakeEngineMode) -> Unit,
    onAddPhrase: (String, String) -> Unit,
    onUpdatePhrase: (WakePhraseEntity) -> Unit,
    onTogglePhrase: (WakePhraseEntity, Boolean) -> Unit,
    onDeletePhrase: (WakePhraseEntity) -> Unit,
    onTestReply: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingEntity by remember { mutableStateOf<WakePhraseEntity?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Wake Detection Mechanism", style = MaterialTheme.typography.titleMedium)
        WakeEngineMode.entries.forEach { mode ->
            val selected = config.wakeEngineMode == mode
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (selected) NeonCyan else MaterialTheme.colorScheme.outline,
                        RoundedCornerShape(14.dp)
                    )
                    .clickable { onSetWakeMode(mode) }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(mode.label, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        mode.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Wake-Up Phrases (${wakePhrases.size})", style = MaterialTheme.typography.titleMedium)
            Button(
                onClick = { showAddDialog = true },
                modifier = Modifier.testTag("add_wake_phrase_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Phrase")
            }
        }

        wakePhrases.forEach { entity ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entity.phrase + if (entity.isDefault) " • Default" else " • Custom",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (entity.isEnabled) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Reply: ${entity.reply}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = entity.isEnabled,
                            onCheckedChange = { onTogglePhrase(entity, it) }
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { onTestReply(entity.reply) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Test")
                        }
                        TextButton(onClick = { editingEntity = entity }) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Edit")
                        }
                        if (!entity.isDefault) {
                            TextButton(onClick = { onDeletePhrase(entity) }) {
                                Icon(Icons.Default.Delete, contentDescription = null, tint = RoseError, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Delete", color = RoseError)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        WakePhraseEditDialog(
            title = "Add Custom Wake Phrase",
            initialPhrase = "",
            initialReply = "",
            onConfirm = { p, r ->
                onAddPhrase(p, r)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false }
        )
    }

    editingEntity?.let { target ->
        WakePhraseEditDialog(
            title = "Edit Wake Phrase",
            initialPhrase = target.phrase,
            initialReply = target.reply,
            onConfirm = { p, r ->
                onUpdatePhrase(target.copy(phrase = p, reply = r))
                editingEntity = null
            },
            onDismiss = { editingEntity = null }
        )
    }
}

@Composable
private fun WakePhraseEditDialog(
    title: String,
    initialPhrase: String,
    initialReply: String,
    onConfirm: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var phrase by remember { mutableStateOf(initialPhrase) }
    var reply by remember { mutableStateOf(initialReply) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it },
                    label = { Text("Wake Phrase (English or বাংলা)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = reply,
                    onValueChange = { reply = it },
                    label = { Text("Spoken Reply") },
                    minLines = 2
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(phrase, reply) },
                enabled = phrase.isNotBlank() && reply.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
