package com.heyjb.assistant.data.repository

import com.heyjb.assistant.data.preferences.AppPreferences
import com.heyjb.assistant.database.dao.HeyJbDao
import com.heyjb.assistant.database.entity.ConversationEntity
import com.heyjb.assistant.database.entity.MessageEntity
import com.heyjb.assistant.database.entity.MessageSender
import kotlinx.coroutines.flow.Flow

class ChatRepository(
    private val dao: HeyJbDao,
    private val preferences: AppPreferences
) {
    fun observeConversations(): Flow<List<ConversationEntity>> = dao.observeConversations()

    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> =
        dao.observeMessages(conversationId)

    suspend fun ensureActiveConversation(): Long {
        val lastId = preferences.getLastConversationId()
        if (lastId != null && dao.getConversationById(lastId) != null) {
            return lastId
        }
        return createNewConversation("New Chat")
    }

    suspend fun createNewConversation(title: String = "New Chat"): Long {
        val id = dao.insertConversation(ConversationEntity(title = title))
        preferences.setLastConversationId(id)
        return id
    }

    suspend fun selectConversation(id: Long) {
        if (dao.getConversationById(id) != null) {
            preferences.setLastConversationId(id)
        }
    }

    suspend fun renameConversation(id: Long, newTitle: String) {
        val clean = newTitle.trim().take(60)
        if (clean.isNotEmpty()) {
            dao.renameConversation(id, clean)
        }
    }

    suspend fun deleteConversation(id: Long) {
        val current = preferences.getLastConversationId()
        dao.deleteConversationById(id)
        if (current == id) {
            preferences.setLastConversationId(null)
        }
    }

    suspend fun clearAllHistory() {
        dao.deleteAllConversations()
        preferences.setLastConversationId(null)
    }

    suspend fun addMessage(
        conversationId: Long,
        sender: MessageSender,
        content: String,
        providerName: String? = null,
        attachmentUri: String? = null,
        isError: Boolean = false
    ): Long {
        val msgId = dao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                sender = sender,
                content = content,
                providerName = providerName,
                attachmentUri = attachmentUri,
                isError = isError
            )
        )
        dao.touchConversation(conversationId)

        if (sender == MessageSender.USER) {
            val conv = dao.getConversationById(conversationId)
            if (conv != null && conv.title == "New Chat") {
                val autoTitle = content.trim().replace("\n", " ").take(36)
                if (autoTitle.isNotBlank()) {
                    dao.renameConversation(conversationId, autoTitle)
                }
            }
        }
        return msgId
    }

    suspend fun getRecentContext(conversationId: Long, limit: Int = 12): List<MessageEntity> {
        return dao.getRecentMessages(conversationId, limit)
            .filter { !it.isError && it.sender != MessageSender.SYSTEM }
            .reversed()
    }
}
