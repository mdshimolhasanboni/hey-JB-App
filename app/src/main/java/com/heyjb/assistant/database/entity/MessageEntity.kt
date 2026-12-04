package com.heyjb.assistant.database.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class MessageSender {
    USER,
    ASSISTANT,
    SYSTEM
}

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["conversationId"])]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val conversationId: Long,
    val sender: MessageSender,
    val content: String,
    val providerName: String? = null,
    val attachmentUri: String? = null,
    val isError: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)
