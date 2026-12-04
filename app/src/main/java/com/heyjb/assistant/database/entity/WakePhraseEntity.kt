package com.heyjb.assistant.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "wake_phrases")
data class WakePhraseEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val phrase: String,
    val reply: String,
    val isEnabled: Boolean = true,
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
