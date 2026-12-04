package com.heyjb.assistant.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.heyjb.assistant.database.dao.HeyJbDao
import com.heyjb.assistant.database.entity.ConversationEntity
import com.heyjb.assistant.database.entity.MessageEntity
import com.heyjb.assistant.database.entity.MessageSender
import com.heyjb.assistant.database.entity.WakePhraseEntity

class HeyJbTypeConverters {
    @TypeConverter
    fun fromSender(sender: MessageSender): String = sender.name

    @TypeConverter
    fun toSender(raw: String): MessageSender =
        runCatching { MessageSender.valueOf(raw) }.getOrDefault(MessageSender.ASSISTANT)
}

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        WakePhraseEntity::class
    ],
    version = 1,
    exportSchema = false
)
@TypeConverters(HeyJbTypeConverters::class)
abstract class HeyJbDatabase : RoomDatabase() {

    abstract fun dao(): HeyJbDao

    companion object {
        @Volatile
        private var INSTANCE: HeyJbDatabase? = null

        fun getInstance(context: Context): HeyJbDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HeyJbDatabase::class.java,
                    "hey_jb_assistant.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
