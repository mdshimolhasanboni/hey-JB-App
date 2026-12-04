package com.heyjb.assistant.database

import com.heyjb.assistant.database.entity.WakePhraseEntity

object DefaultWakePhrases {
    val entries: List<WakePhraseEntity> = listOf(
        WakePhraseEntity(
            phrase = "Hey JB",
            reply = "Hello boss, আমি আপনার জন্য কি করতে পারি?",
            isEnabled = true,
            isDefault = true
        ),
        WakePhraseEntity(
            phrase = "Hello JB",
            reply = "Hello boss, আমি আপনার জন্য কি করতে পারি?",
            isEnabled = true,
            isDefault = true
        ),
        WakePhraseEntity(
            phrase = "Wake up JB",
            reply = "Hello boss, আমি আপনার জন্য কি করতে পারি?",
            isEnabled = true,
            isDefault = true
        ),
        WakePhraseEntity(
            phrase = "আত্তা",
            reply = "বলো আত্তা আমি তোমার জন্য কি করতে পারি",
            isEnabled = true,
            isDefault = true
        ),
        WakePhraseEntity(
            phrase = "Besty",
            reply = "হ্যাঁ Besty বল, আমি তোর জন্য কি করতে পারি?",
            isEnabled = true,
            isDefault = true
        ),
        WakePhraseEntity(
            phrase = "নাইমা",
            reply = "হ্যাঁ বল কি করতে পারি?",
            isEnabled = true,
            isDefault = true
        ),
        WakePhraseEntity(
            phrase = "assistant",
            reply = "হ্যাঁ বস কি করতে পারি",
            isEnabled = true,
            isDefault = true
        ),
        WakePhraseEntity(
            phrase = "বউ",
            reply = "হ্যাঁ জামাই কি করতে পারি বলো?",
            isEnabled = true,
            isDefault = true
        ),
        WakePhraseEntity(
            phrase = "জান",
            reply = "Hello Jan তোমার জন্য কি করতে পারি বলো",
            isEnabled = true,
            isDefault = true
        )
    )
}
