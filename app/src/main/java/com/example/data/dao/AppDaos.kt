package com.example.data.dao

import androidx.room.*
import com.example.data.model.ChatMessage
import com.example.data.model.PeerDevice
import com.example.data.model.SystemLog
import kotlinx.coroutines.flow.Flow

@Dao
interface PeerDeviceDao {
    @Query("SELECT * FROM peer_devices ORDER BY lastConnected DESC")
    fun getAllDevices(): Flow<List<PeerDevice>>

    @Query("SELECT * FROM peer_devices WHERE deviceId = :id LIMIT 1")
    suspend fun getDeviceById(id: String): PeerDevice?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDevice(device: PeerDevice)

    @Update
    suspend fun updateDevice(device: PeerDevice)

    @Query("UPDATE peer_devices SET status = :status WHERE deviceId = :id")
    suspend fun updateDeviceStatus(id: String, status: String)

    @Query("SELECT * FROM peer_devices WHERE isDatabaseHost = 1 LIMIT 1")
    suspend fun getDatabaseHostDevice(): PeerDevice?

    @Query("UPDATE peer_devices SET isDatabaseHost = (deviceId = :id)")
    suspend fun setDatabaseHostDevice(id: String)

    @Delete
    suspend fun deleteDevice(device: PeerDevice)

    @Query("DELETE FROM peer_devices WHERE deviceId IN ('SC-RM-49B2', 'SC-SM-G99F', 'SC-OP-824A', 'SC-PX-928X', 'SC-XM-592P')")
    suspend fun deleteOldMockDevices()
}

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun getAllMessages(): Flow<List<ChatMessage>>

    @Query("SELECT * FROM chat_messages WHERE (senderId = :user1 AND receiverId = :user2) OR (senderId = :user2 AND receiverId = :user1) ORDER BY timestamp ASC")
    fun getMessagesForChat(user1: String, user2: String): Flow<List<ChatMessage>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessage)

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun deleteMessageById(id: Int)

    @Query("SELECT * FROM chat_messages WHERE id = :id LIMIT 1")
    suspend fun getMessageById(id: Int): ChatMessage?

    @Query("SELECT * FROM chat_messages WHERE messageType = :type ORDER BY timestamp DESC")
    fun getMessagesByType(type: String): Flow<List<ChatMessage>>
}

@Dao
interface SystemLogDao {
    @Query("SELECT * FROM system_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<SystemLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: SystemLog)

    @Query("DELETE FROM system_logs")
    suspend fun clearAllLogs()
}
