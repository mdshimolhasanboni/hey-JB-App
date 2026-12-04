package com.heyjb.assistant.data.repository

import com.heyjb.assistant.database.DefaultWakePhrases
import com.heyjb.assistant.database.dao.HeyJbDao
import com.heyjb.assistant.database.entity.WakePhraseEntity
import com.heyjb.assistant.utils.LanguageUtils
import kotlinx.coroutines.flow.Flow

class WakePhraseRepository(private val dao: HeyJbDao) {

    fun observeAll(): Flow<List<WakePhraseEntity>> = dao.observeWakePhrases()

    suspend fun ensureSeeded() {
        if (dao.countWakePhrases() == 0) {
            dao.insertWakePhrases(DefaultWakePhrases.entries)
        }
    }

    suspend fun getEnabledPhrases(): List<WakePhraseEntity> {
        ensureSeeded()
        return dao.getEnabledWakePhrases()
    }

    suspend fun addPhrase(phrase: String, reply: String) {
        val cleanPhrase = phrase.trim()
        val cleanReply = reply.trim()
        if (cleanPhrase.isNotEmpty() && cleanReply.isNotEmpty()) {
            dao.insertWakePhrase(
                WakePhraseEntity(
                    phrase = cleanPhrase,
                    reply = cleanReply,
                    isEnabled = true,
                    isDefault = false
                )
            )
        }
    }

    suspend fun updatePhrase(entity: WakePhraseEntity) {
        dao.updateWakePhrase(entity)
    }

    suspend fun setEnabled(entity: WakePhraseEntity, enabled: Boolean) {
        dao.updateWakePhrase(entity.copy(isEnabled = enabled))
    }

    suspend fun deleteCustomPhrase(entity: WakePhraseEntity): Boolean {
        if (entity.isDefault) return false
        dao.deleteWakePhrase(entity)
        return true
    }

    /**
     * Matches recognized speech against enabled wake phrases while rejecting
     * long ordinary conversational sentences to prevent accidental triggers.
     */
    suspend fun matchWakePhrase(spokenText: String): WakePhraseEntity? {
        val normalizedInput = LanguageUtils.normalizeForMatch(spokenText)
        if (normalizedInput.isBlank()) return null

        val inputWords = normalizedInput.split(" ").filter { it.isNotBlank() }
        if (inputWords.isEmpty()) return null

        val enabled = getEnabledPhrases()
        for (candidate in enabled) {
            val normalizedPhrase = LanguageUtils.normalizeForMatch(candidate.phrase)
            if (normalizedPhrase.isBlank()) continue
            val phraseWords = normalizedPhrase.split(" ").filter { it.isNotBlank() }

            if (normalizedInput == normalizedPhrase) {
                return candidate
            }
            if (phraseWords.size == 1) {
                if (inputWords.size <= 2 && inputWords.any { it == normalizedPhrase }) {
                    return candidate
                }
            } else {
                if (normalizedInput.startsWith(normalizedPhrase) &&
                    inputWords.size <= phraseWords.size + 3
                ) {
                    return candidate
                }
            }
        }
        return null
    }
}
