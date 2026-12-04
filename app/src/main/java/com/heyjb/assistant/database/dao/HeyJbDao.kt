package com.heyjb.assistant.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.heyjb.assistant.database.entity.ConversationEntity
import com.heyjb.assistant.database.entity.MessageEntity
import com.heyjb.assistant.database.entity.WakePhraseEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface HeyJbDao {

    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getConversationById(id: Long): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversation(conversation: ConversationEntity): Long

    @Query("UPDATE conversations SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameConversation(id: Long, title: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE conversations SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touchConversation(id: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversationById(id: Long)

    @Query("DELETE FROM conversations")
    suspend fun deleteAllConversations()

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp ASC, id ASC")
    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp DESC, id DESC LIMIT :limit")
    suspend fun getRecentMessages(conversationId: Long, limit: Int): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: MessageEntity): Long

    @Query("DELETE FROM messages WHERE id = :messageId")
    suspend fun deleteMessageById(messageId: Long)

    @Query("SELECT * FROM wake_phrases ORDER BY isDefault DESC, id ASC")
    fun observeWakePhrases(): Flow<List<WakePhraseEntity>>

    @Query("SELECT * FROM wake_phrases WHERE isEnabled = 1")
    suspend fun getEnabledWakePhrases(): List<WakePhraseEntity>

    @Query("SELECT COUNT(*) FROM wake_phrases")
    suspend fun countWakePhrases(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWakePhrase(phrase: WakePhraseEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWakePhrases(phrases: List<WakePhraseEntity>)

    @Update
    suspend fun updateWakePhrase(phrase: WakePhraseEntity)

    @Delete
    suspend fun deleteWakePhrase(phrase: WakePhraseEntity)
}
