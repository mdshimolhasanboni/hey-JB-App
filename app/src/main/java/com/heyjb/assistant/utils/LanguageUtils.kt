package com.heyjb.assistant.utils

import com.heyjb.assistant.domain.model.AppLanguage
import java.util.Locale

enum class DetectedTextLanguage {
    BENGALI,
    ENGLISH,
    MIXED
}

object LanguageUtils {

    private val bengaliRange = '\u0980'..'\u09FF'

    fun detectTextLanguage(text: String): DetectedTextLanguage {
        var bnCount = 0
        var enCount = 0
        for (ch in text) {
            when {
                ch in bengaliRange -> bnCount++
                ch in 'a'..'z' || ch in 'A'..'Z' -> enCount++
            }
        }
        return when {
            bnCount > 0 && enCount > 0 -> DetectedTextLanguage.MIXED
            bnCount > 0 -> DetectedTextLanguage.BENGALI
            else -> DetectedTextLanguage.ENGLISH
        }
    }

    fun resolveSpeechLocale(language: AppLanguage): String {
        return when (language) {
            AppLanguage.BENGALI -> "bn-BD"
            AppLanguage.ENGLISH -> "en-US"
            AppLanguage.AUTO_MIXED -> "bn-BD"
        }
    }

    fun resolveTtsLocale(text: String, preferredLanguage: AppLanguage): Locale {
        val detected = detectTextLanguage(text)
        return when (preferredLanguage) {
            AppLanguage.BENGALI -> Locale.forLanguageTag("bn-BD")
            AppLanguage.ENGLISH -> Locale.US
            AppLanguage.AUTO_MIXED -> when (detected) {
                DetectedTextLanguage.BENGALI, DetectedTextLanguage.MIXED -> Locale.forLanguageTag("bn-BD")
                DetectedTextLanguage.ENGLISH -> Locale.US
            }
        }
    }

    fun normalizeForMatch(input: String): String {
        return input
            .lowercase(Locale.ROOT)
            .replace(Regex("[\\p{Punct}।,!?;:'\"\\-–—]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
