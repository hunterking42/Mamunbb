package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.dao.ChatMessageDao
import com.example.data.dao.PeerDeviceDao
import com.example.data.dao.SystemLogDao
import com.example.data.model.ChatMessage
import com.example.data.model.PeerDevice
import com.example.data.model.SystemLog

@Database(entities = [PeerDevice::class, ChatMessage::class, SystemLog::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun peerDeviceDao(): PeerDeviceDao
    abstract fun chatMessageDao(): ChatMessageDao
    abstract fun systemLogDao(): SystemLogDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "shadow_chat_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
