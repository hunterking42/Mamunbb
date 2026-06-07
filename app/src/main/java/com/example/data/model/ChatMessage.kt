package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chat_messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val senderId: String,
    val senderNickname: String,
    val receiverId: String,
    val messageText: String, // Base64 encrypted for privacy
    val messageType: String, // "TEXT", "IMAGE", "VOICE", "FILE"
    val filePath: String? = null, // URI or relative system card path
    val fileName: String? = null,
    val fileSize: Long = 0L,
    val timestamp: Long = System.currentTimeMillis(),
    val replyToId: Int? = null,
    val isEncrypted: Boolean = true
)
