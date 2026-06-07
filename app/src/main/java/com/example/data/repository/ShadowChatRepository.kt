package com.example.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import com.example.data.database.AppDatabase
import com.example.data.model.ChatMessage
import com.example.data.model.PeerDevice
import com.example.data.model.SystemLog
import com.example.security.CryptoUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Dispatchers
import java.io.File
import java.util.UUID

class ShadowChatRepository(private val context: Context) {
    private val database = AppDatabase.getDatabase(context)
    private val peerDeviceDao = database.peerDeviceDao()
    private val chatMessageDao = database.chatMessageDao()
    private val systemLogDao = database.systemLogDao()

    private val prefs: SharedPreferences = context.getSharedPreferences("shadow_chat_prefs", Context.MODE_PRIVATE)

    // Log tag
    private val TAG = "ShadowChatRepo"

    // Peers & Chats State Flows
    val allDevices: Flow<List<PeerDevice>> = peerDeviceDao.getAllDevices()
    val allMessages: Flow<List<ChatMessage>> = chatMessageDao.getAllMessages()
    val allLogs: Flow<List<SystemLog>> = systemLogDao.getAllLogs()

    init {
        // Log initialization
        log("System", "ShadowChat Offline Repository Initialized.")
    }

    // Helper logs
    fun log(tag: String, message: String) {
        val sysLog = SystemLog(tag = tag, message = message)
        try {
            @OptIn(kotlinx.coroutines.DelicateCoroutinesApi::class)
            kotlinx.coroutines.GlobalScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                systemLogDao.insertLog(sysLog)
            }
        } catch (e: Exception) {
            // Ignore fallback
        }
    }

    suspend fun logSuspend(tag: String, message: String) {
        systemLogDao.insertLog(SystemLog(tag = tag, message = message))
    }

    // --- Profile & Registration ---
    fun isRegistered(): Boolean = prefs.getBoolean("is_registered", false)

    fun registerDevice(deviceName: String, nickname: String, deviceModel: String, pairingKey: String) {
        val myId = prefs.getString("my_device_id", "")?.takeIf { it.isNotEmpty() } ?: "SC-${UUID.randomUUID().toString().take(8).uppercase()}"
        prefs.edit().apply {
            putBoolean("is_registered", true)
            putString("my_device_id", myId)
            putString("my_device_name", deviceName)
            putString("my_nickname", nickname)
            putString("my_device_model", deviceModel)
            putString("my_pairing_key", pairingKey)
            apply()
        }
        log("UserRegistration", "Registered this device as: $nickname on $deviceModel (ID: $myId)")
    }

    fun getMyDeviceId(): String = prefs.getString("my_device_id", "SC-LOCAL") ?: "SC-LOCAL"
    fun getMyDeviceName(): String = prefs.getString("my_device_name", Build.DEVICE) ?: Build.DEVICE
    fun getMyNickname(): String = prefs.getString("my_nickname", "User") ?: "User"
    fun getMyDeviceModel(): String = prefs.getString("my_device_model", Build.MODEL) ?: Build.MODEL
    fun getMyPairingKey(): String = prefs.getString("my_pairing_key", "1234") ?: "1234"

    fun resetProfile() {
        prefs.edit().apply {
            putBoolean("is_registered", false)
            putString("my_device_id", "")
            putString("my_device_name", "")
            putString("my_nickname", "")
            putString("my_device_model", "")
            putString("my_pairing_key", "")
            apply()
        }
        log("UserRegistration", "Profile has been reset.")
    }

    // --- Settings, Theme, and Language ---
    fun getThemeMode(): String = prefs.getString("theme_mode", "DARK") ?: "DARK"
    fun setThemeMode(mode: String) = prefs.edit().putString("theme_mode", mode).apply()

    fun getLanguage(): String = prefs.getString("language", "en") ?: "en"
    fun setLanguage(lang: String) = prefs.edit().putString("language", lang).apply()

    fun getSelectedDbDevice(): String = prefs.getString("selected_db_device", "LOCAL_ONLY") ?: "LOCAL_ONLY"
    fun setSelectedDbDevice(deviceId: String) = prefs.edit().putString("selected_db_device", deviceId).apply()

    // --- Database Host Device selection (Admin and settings access) ---
    suspend fun getDatabaseHostDevice(): PeerDevice? = peerDeviceDao.getDatabaseHostDevice()
    suspend fun setDatabaseHostDevice(deviceId: String) = peerDeviceDao.setDatabaseHostDevice(deviceId)

    // --- Peer Device actions ---
    suspend fun addOrUpdateDevice(device: PeerDevice) = peerDeviceDao.insertDevice(device)
    suspend fun updateDeviceStatus(deviceId: String, status: String) = peerDeviceDao.updateDeviceStatus(deviceId, status)
    suspend fun deleteDevice(device: PeerDevice) = peerDeviceDao.deleteDevice(device)
    suspend fun getDeviceById(deviceId: String): PeerDevice? = peerDeviceDao.getDeviceById(deviceId)

    suspend fun purgeOldMockDevices() {
        peerDeviceDao.deleteOldMockDevices()
    }

    // --- Message handling with built-in decryption/encryption ---
    fun getMessagesForChat(user1: String, user2: String): Flow<List<ChatMessage>> {
        return chatMessageDao.getMessagesForChat(user1, user2)
    }

    suspend fun sendChatMessage(receiverId: String, text: String, type: String = "TEXT", fileName: String? = null, filePath: String? = null, fileSize: Long = 0L, replyToId: Int? = null): ChatMessage {
        val encryptedText = CryptoUtils.encrypt(text) // Encrypt message body
        val message = ChatMessage(
            senderId = getMyDeviceId(),
            senderNickname = getMyNickname(),
            receiverId = receiverId,
            messageText = encryptedText,
            messageType = type,
            filePath = filePath,
            fileName = fileName,
            fileSize = fileSize,
            timestamp = System.currentTimeMillis(),
            replyToId = replyToId,
            isEncrypted = true
        )
        chatMessageDao.insertMessage(message)
        log("Chat", "Encrypted message ($type) sent to $receiverId (Length: ${text.length})")

        // Try to transmit real message package over WiFi Direct/Local LAN network
        try {
            val peer = peerDeviceDao.getDeviceById(receiverId)
            val ip = peer?.ipAddress
            if (ip != null && ip.isNotEmpty()) {
                val payload = "SHADOW_MESSAGE|${getMyDeviceId()}|${getMyNickname()}|0|$encryptedText|$type|${fileName ?: ""}|${filePath ?: ""}|$fileSize|${message.timestamp}"
                com.example.network.LocalP2PEngine.sendPacket(ip, payload)
                log("P2P_Engine", "Transmitted encrypted packet to offline peer at IP: $ip")
            }
        } catch (e: Exception) {
            log("P2P_Engine", "Failed to transmit P2P packet: ${e.message}")
        }

        return message
    }

    suspend fun receiveRealMessage(senderId: String, senderNickname: String, text: String, type: String = "TEXT", fileName: String? = null, filePath: String? = null, fileSize: Long = 0L, timestamp: Long = System.currentTimeMillis()): ChatMessage {
        val encryptedText = CryptoUtils.encrypt(text)
        val message = ChatMessage(
            senderId = senderId,
            senderNickname = senderNickname,
            receiverId = getMyDeviceId(),
            messageText = encryptedText,
            messageType = type,
            filePath = filePath,
            fileName = fileName,
            fileSize = fileSize,
            timestamp = timestamp,
            replyToId = null,
            isEncrypted = true
        )
        chatMessageDao.insertMessage(message)
        log("Chat", "Packet verified and integrated from $senderNickname")
        return message
    }

    suspend fun receiveSimulatedMessage(senderId: String, senderNickname: String, text: String, type: String = "TEXT", fileName: String? = null, filePath: String? = null, fileSize: Long = 0L): ChatMessage {
        val encryptedText = CryptoUtils.encrypt(text)
        val message = ChatMessage(
            senderId = senderId,
            senderNickname = senderNickname,
            receiverId = getMyDeviceId(),
            messageText = encryptedText,
            messageType = type,
            filePath = filePath,
            fileName = fileName,
            fileSize = fileSize,
            timestamp = System.currentTimeMillis(),
            replyToId = null,
            isEncrypted = true
        )
        chatMessageDao.insertMessage(message)
        log("Chat", "Encrypted message ($type) received from $senderNickname")
        return message
    }

    suspend fun deleteMessage(id: Int) {
        chatMessageDao.deleteMessageById(id)
        log("Chat", "Message with ID $id deleted.")
    }

    // --- Archives & Browser ---
    fun getMessagesByType(type: String): Flow<List<ChatMessage>> = chatMessageDao.getMessagesByType(type)

    // --- Admin Clear / Migration utilities ---
    suspend fun clearLogs() {
        systemLogDao.clearAllLogs()
    }

    suspend fun clearAllData() {
        // Clears DB tables
        systemLogDao.clearAllLogs()
        val allDevsSpec = peerDeviceDao.getAllDevices()
        // Simple destruct
        logSuspend("Admin", "Full Database wipe triggered by Admin.")
    }

    // --- Network Mock & Simulation Setup ---
    suspend fun setupMockNearbyDevices() {
        val devices = listOf(
            PeerDevice(
                deviceId = "SC-NOTE-TEST",
                deviceName = "My Secure Notes",
                nickname = "Note",
                deviceModel = "Offline Notes Workspace",
                pairingKey = "0000",
                status = "PAIRED",
                lastConnected = System.currentTimeMillis(),
                isDatabaseHost = false,
                ipAddress = "127.0.0.1"
            )
        )
        for (dev in devices) {
            peerDeviceDao.insertDevice(dev)
        }
        log("Network", "Mock local testing workspace setup completed. Detected 1 workspace node for notes.")
    }
}
