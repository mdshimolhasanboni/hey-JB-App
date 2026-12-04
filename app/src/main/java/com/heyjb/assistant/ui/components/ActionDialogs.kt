package com.heyjb.assistant.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import com.example.ui.theme.EmeraldActive
import com.example.ui.theme.NeonCyan
import com.heyjb.assistant.domain.model.AiProviderType
import com.heyjb.assistant.domain.model.ContactSearchResult
import com.heyjb.assistant.domain.model.MessagingPlatform
import com.heyjb.assistant.domain.model.PendingMessageDraft
import com.heyjb.assistant.domain.model.ProviderCredentialStatus

@Composable
fun ContactPickerDialog(
    contacts: List<ContactSearchResult>,
    targetPlatform: MessagingPlatform?,
    prefilledMessage: String,
    onSelectForMessaging: (ContactSearchResult, MessagingPlatform, String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Matching Contacts (${contacts.size})") },
        text = {
            LazyColumn(
                modifier = Modifier.height(280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(contacts, key = { "${it.id}_${it.phoneNumber}" }) { contact ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = NeonCyan)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(contact.displayName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        contact.phoneNumber,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        onSelectForMessaging(
                                            contact,
                                            targetPlatform ?: MessagingPlatform.WHATSAPP,
                                            prefilledMessage
                                        )
                                    },
                                    modifier = Modifier.testTag("contact_whatsapp_btn")
                                ) {
                                    Text("WhatsApp")
                                }
                                OutlinedButton(
                                    onClick = {
                                        onSelectForMessaging(
                                            contact,
                                            MessagingPlatform.MESSENGER,
                                            prefilledMessage
                                        )
                                    },
                                    modifier = Modifier.testTag("contact_messenger_btn")
                                ) {
                                    Text("Messenger")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun MessageConfirmationDialog(
    initialDraft: PendingMessageDraft,
    onConfirmSend: (PendingMessageDraft) -> Unit,
    onCancel: () -> Unit
) {
    var recipient by remember(initialDraft) { mutableStateOf(initialDraft.recipientName) }
    var body by remember(initialDraft) { mutableStateOf(initialDraft.messageBody) }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Confirm ${initialDraft.platform.label} Message") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Hey JB never sends messages automatically. Review the recipient and message below before opening ${initialDraft.platform.label}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = recipient,
                    onValueChange = { recipient = it },
                    label = { Text("Recipient") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!initialDraft.phoneNumber.isNullOrBlank()) {
                    Text(
                        text = "Phone: ${initialDraft.phoneNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonCyan
                    )
                }
                OutlinedTextField(
                    value = body,
                    onValueChange = { body = it },
                    label = { Text("Message") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmSend(
                        initialDraft.copy(
                            recipientName = recipient.trim().ifBlank { initialDraft.recipientName },
                            messageBody = body.trim()
                        )
                    )
                },
                enabled = body.isNotBlank(),
                modifier = Modifier.testTag("confirm_external_message_button")
            ) {
                Text("Open ${initialDraft.platform.label}")
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Cancel") }
        }
    )
}

@Composable
fun QuickProviderDialog(
    activeProvider: AiProviderType,
    statuses: List<ProviderCredentialStatus>,
    onSelectProvider: (AiProviderType) -> Unit,
    onOpenProviderSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Switch AI Provider") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                statuses.forEach { st ->
                    val isSelected = st.provider == activeProvider
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectProvider(st.provider)
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(st.provider.displayName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "${st.selectedModel} • ${if (st.hasApiKey) "Key saved" else "No API key"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (st.hasApiKey) EmeraldActive else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = "Active provider",
                                    tint = NeonCyan
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onDismiss()
                onOpenProviderSettings()
            }) {
                Text("Manage Keys")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
