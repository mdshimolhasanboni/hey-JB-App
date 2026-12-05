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
     * Common SpeechRecognizer phonetic/transliteration variants for default wake phrases
     * when Bengali/English recognition outputs alternate spellings.
     */
    private val phoneticVariants: Map<String, List<String>> = mapOf(
        "hey jb" to listOf("hey jb", "hey j b", "a jb", "hey jaypee", "hey jp", "হে জেবি", "হেই জেবি", "এই জেবি", "হেই জে বি"),
        "hello jb" to listOf("hello jb", "hello j b", "হ্যালো জেবি", "হ্যালো জে বি", "হেলো জেবি"),
        "wake up jb" to listOf("wake up jb", "wake up j b", "ওয়েক আপ জেবি", "ওয়াক আপ জেবি"),
        "আত্তা" to listOf("আত্তা", "atta", "atha", "আতা"),
        "besty" to listOf("besty", "bestie", "বেস্টি", "বেস্তি"),
        "নাইমা" to listOf("নাইমা", "naima", "nayma", "নাই মা"),
        "assistant" to listOf("assistant", "অ্যাসিস্ট্যান্ট", "এসিস্ট্যান্ট"),
        "বউ" to listOf("বউ", "বৌ", "bou", "bow"),
        "জান" to listOf("জান", "jaan", "jan", "john")
    )

    suspend fun matchWakePhraseFromHypotheses(hypotheses: List<String>): WakePhraseEntity? {
        for (h in hypotheses) {
            val hit = matchWakePhrase(h)
            if (hit != null) return hit
        }
        return null
    }

    /**
     * Matches recognized speech against enabled wake phrases while avoiding
     * accidental activation from long ordinary conversation.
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

            val variants = phoneticVariants[normalizedPhrase] ?: listOf(normalizedPhrase)
            for (variant in variants) {
                val normVar = LanguageUtils.normalizeForMatch(variant)
                val varWords = normVar.split(" ").filter { it.isNotBlank() }
                if (normalizedInput == normVar) {
                    return candidate
                }
                if (varWords.size == 1) {
                    if (inputWords.size <= 3 && inputWords.any { it == normVar }) {
                        return candidate
                    }
                } else {
                    if (normalizedInput.contains(normVar) && inputWords.size <= varWords.size + 4) {
                        return candidate
                    }
                }
            }
        }
        return null
    }

    /**
     * Strips a leading wake phrase if the user spoke wake phrase + command in one breath,
     * e.g., "Hey JB open YouTube" -> "open YouTube".
     */
    suspend fun stripLeadingWakePhrase(spokenText: String): String {
        val norm = LanguageUtils.normalizeForMatch(spokenText)
        val enabled = getEnabledPhrases()
        for (candidate in enabled) {
            val normPhrase = LanguageUtils.normalizeForMatch(candidate.phrase)
            val variants = phoneticVariants[normPhrase] ?: listOf(normPhrase)
            for (v in variants) {
                val nv = LanguageUtils.normalizeForMatch(v)
                if (norm.startsWith("$nv ")) {
                    return norm.removePrefix(nv).trim()
                }
            }
        }
        return spokenText.trim()
    }
}
