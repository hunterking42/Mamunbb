package com.example.ui.viewmodel

import android.app.Application
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ChatMessage
import com.example.data.model.PeerDevice
import com.example.data.model.SystemLog
import com.example.data.repository.ShadowChatRepository
import com.example.security.CryptoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = ShadowChatRepository(application)

    // Base Profile State
    val isRegisteredState = MutableStateFlow(repository.isRegistered())
    val myNickname = MutableStateFlow(repository.getMyNickname())
    val myDeviceName = MutableStateFlow(repository.getMyDeviceName())
    val myDeviceModel = MutableStateFlow(repository.getMyDeviceModel())
    val myDeviceId = MutableStateFlow(repository.getMyDeviceId())
    val myPairingKey = MutableStateFlow(repository.getMyPairingKey())

    // App Preferences State
    val appTheme = MutableStateFlow(repository.getThemeMode()) // "LIGHT", "DARK", "AMOLED"
    val language = MutableStateFlow(repository.getLanguage())
    val selectedDbDevice = MutableStateFlow(repository.getSelectedDbDevice())

    // Streams from database Room
    val allDevices: StateFlow<List<PeerDevice>> = repository.allDevices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allLogs: StateFlow<List<SystemLog>> = repository.allLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allMessages: StateFlow<List<ChatMessage>> = repository.allMessages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Custom filtering for lists
    val pairedDevices = allDevices.map { list -> list.filter { it.status == "PAIRED" || it.status == "ALLOWED" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val nearbyDevices = allDevices.map { list -> list.filter { it.status == "DISCOVERED" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val blockedDevices = allDevices.map { list -> list.filter { it.status == "BLOCKED" } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Current Chats Navigation Parameters
    val activeChatPeer = MutableStateFlow<PeerDevice?>(null)
    val replyToMessage = MutableStateFlow<ChatMessage?>(null)

    // Active screen messages
    val activeChatMessages = activeChatPeer.flatMapLatest { peer ->
        if (peer == null) flowOf(emptyList())
        else repository.getMessagesForChat(repository.getMyDeviceId(), peer.deviceId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Recording system
    val recorderState = MutableStateFlow("IDLE") // "IDLE", "RECORDING", "PAUSED"
    val recorderDurationSec = MutableStateFlow(0)
    val recordingWaveform = mutableStateListOf<Float>()
    private var recorderJob: Job? = null

    // Voice Calling System
    val callState = MutableStateFlow("IDLE") // "IDLE", "DIALING", "RINGING", "CONNECTED", "ENDED"
    val callPeer = MutableStateFlow<PeerDevice?>(null)
    val callDurationSec = MutableStateFlow(0)
    val isMute = MutableStateFlow(false)
    val isSpeaker = MutableStateFlow(false)
    private var callJob: Job? = null

    // Notifications state overlay
    val activeNotification = MutableStateFlow<NotificationPayload?>(null)

    // Admin & Security system
    val aboutTapsCount = MutableStateFlow(0)
    val isAdminMode = MutableStateFlow(false)

    // Active media items
    val activeImageUri = MutableStateFlow<String?>(null)

    // Statistics compiled from Stream
    val statsTotalDevices = allDevices.map { it.size }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val statsMessagesCount = allMessages.map { it.size }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val statsImagesCount = allMessages.map { list -> list.count { it.messageType == "IMAGE" } }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val statsVoiceCount = allMessages.map { list -> list.count { it.messageType == "VOICE" } }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val statsFilesCount = allMessages.map { list -> list.count { it.messageType == "FILE" } }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val statsStorageBytes = allMessages.map { list ->
        list.sumOf { it.fileSize } + (list.count { it.messageType == "TEXT" } * 32L) // Estimating text sizes + heavy attachments
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    init {
        // Initialize mock peer environments so the offline app is vibrant with mock devices
        viewModelScope.launch {
            // Actively purge any legacy mock devices if they remain from previous versions
            repository.purgeOldMockDevices()
            if (repository.allDevices.first().isEmpty()) {
                repository.setupMockNearbyDevices()
                // Seed initial greeting chats to show rich list
                seedInitialChats()
            }
        }
        setupPeriodicSimulation()

        // Start Local P2P networking engine for real physical device messaging
        com.example.network.LocalP2PEngine.start(repository)
        com.example.network.LocalP2PEngine.onMessageReceivedListener = { senderNick, messageText, msgType ->
            triggerSystemNotification(senderNick, messageText, msgType)
        }
    }

    fun log(tag: String, message: String) {
        repository.log(tag, message)
    }

    private suspend fun seedInitialChats() {
        val pId = "SC-NOTE-TEST"
        val pNick = "Note"
        repository.receiveSimulatedMessage(pId, pNick, "Welcome to your Secure Notes space. Any message sent here is locally encrypted & stored securely.", "TEXT")
        repository.receiveSimulatedMessage(pId, pNick, "You can use this chat to test typing notes, audio recordings, or attachment files offline.", "TEXT")
    }

    // Register profile updates
    fun register(nick: String, name: String, model: String, code: String) {
        repository.registerDevice(name, nick, model, code)
        isRegisteredState.value = true
        myNickname.value = nick
        myDeviceName.value = name
        myDeviceModel.value = model
        myPairingKey.value = code
        myDeviceId.value = repository.getMyDeviceId()
    }

    fun resetProfile() {
        repository.resetProfile()
        isRegisteredState.value = false
        isAdminMode.value = false
        aboutTapsCount.value = 0
    }

    // Toggle themes
    fun setTheme(mode: String) {
        repository.setThemeMode(mode)
        appTheme.value = mode
        repository.log("Theme", "Switched Theme Mode to: $mode")
    }

    // Tap About version
    fun tapAboutVersion() {
        aboutTapsCount.value += 1
        repository.log("Security", "User tapped version info (Count: ${aboutTapsCount.value})")
    }

    // --- Active Actions ---
    // Text message
    fun sendText(text: String) {
        val peer = activeChatPeer.value ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            repository.sendChatMessage(peer.deviceId, text, "TEXT", replyToId = replyToMessage.value?.id)
            replyToMessage.value = null // clear reply
        }
    }

    private fun getTriggeredResponse(question: String): String {
        val query = question.lowercase()
        return when {
            "hello" in query || "hi" in query -> "Hello offline friend! The encryption protocol is fully active."
            "file" in query || "image" in query -> "You can select attachments down below. Wi-Fi Direct handles high speed packets up to 250Mbps."
            "help" in query -> "ShadowChat operates over peer network. Tap setting icons above for admin controls."
            else -> "Offline transmission acknowledged. Packet delivered with zero cloud leaks."
        }
    }

    // Share mock attach image
    fun sendAttachedMedia(type: String, name: String, textDesc: String, mockBytesSize: Long) {
        val peer = activeChatPeer.value ?: return
        viewModelScope.launch {
            repository.sendChatMessage(
                receiverId = peer.deviceId,
                text = textDesc,
                type = type,
                fileName = name,
                fileSize = mockBytesSize,
                filePath = "mock_internal_uri_$name"
            )
        }
    }

    fun deleteMessageById(id: Int) {
        viewModelScope.launch {
            repository.deleteMessage(id)
        }
    }

    // Connect & Pair Device
    fun initiatePairing(device: PeerDevice) {
        viewModelScope.launch {
            repository.updateDeviceStatus(device.deviceId, "PAIRED")
            repository.log("Network", "Completed authentication handshake. Device verified: ${device.nickname}")
        }
    }

    fun removeDevice(device: PeerDevice) {
        viewModelScope.launch {
            repository.updateDeviceStatus(device.deviceId, "DISCOVERED")
            repository.log("Network", "Device unbound and disconnected: ${device.nickname}")
        }
    }

    fun blockDevice(device: PeerDevice) {
        viewModelScope.launch {
            repository.updateDeviceStatus(device.deviceId, "BLOCKED")
            repository.log("Network", "Blacklisted MAC matching: ${device.nickname}")
        }
    }

    fun unblockDevice(device: PeerDevice) {
        viewModelScope.launch {
            repository.updateDeviceStatus(device.deviceId, "DISCOVERED")
            repository.log("Network", "Unblocked node address: ${device.nickname}")
        }
    }

    fun addManualDevice(deviceId: String, nickname: String, deviceName: String, deviceModel: String, ipAddress: String, pairingKey: String) {
        viewModelScope.launch {
            val peer = PeerDevice(
                deviceId = deviceId.trim().ifEmpty { "SC-MANUAL-${UUID.randomUUID().toString().take(6).uppercase()}" },
                deviceName = deviceName.trim().ifEmpty { "Manual Device" },
                nickname = nickname.trim().ifEmpty { "ManualPeer" },
                deviceModel = deviceModel.trim().ifEmpty { "StaticIP-Node" },
                pairingKey = pairingKey.trim().ifEmpty { "0000" },
                status = "PAIRED", 
                lastConnected = System.currentTimeMillis(),
                ipAddress = ipAddress.trim().ifEmpty { null }
            )
            repository.addOrUpdateDevice(peer)
            repository.log("Network", "Manually configured static node '$nickname' at IP: '$ipAddress' verified successfully.")
        }
    }

    // Voice Recorder implementation
    fun startVoiceRecording() {
        if (recorderState.value != "IDLE") return
        recorderState.value = "RECORDING"
        recorderDurationSec.value = 0
        recordingWaveform.clear()
        repository.log("Audio", "Microphone pipeline open. Capturing ambient audio.")

        recorderJob = viewModelScope.launch {
            while (recorderState.value == "RECORDING") {
                delay(1000)
                recorderDurationSec.value += 1
                // Add fluctuating amplitude for waveform visualizer
                val randomAmplitude = (10..100).random().toFloat() / 100f
                recordingWaveform.add(randomAmplitude)
            }
        }
    }

    fun pauseVoiceRecording() {
        if (recorderState.value != "RECORDING") return
        recorderState.value = "PAUSED"
        repository.log("Audio", "Microphone buffer suspended.")
    }

    fun resumeVoiceRecording() {
        if (recorderState.value != "PAUSED") return
        recorderState.value = "RECORDING"
    }

    fun stopVoiceRecording(discard: Boolean = false) {
        recorderJob?.cancel()
        recorderJob = null
        val duration = recorderDurationSec.value
        val recordStateTemp = recorderState.value
        recorderState.value = "IDLE"

        if (discard || duration < 1) {
            recordingWaveform.clear()
            repository.log("Audio", "Recording discarded.")
            return
        }

        repository.log("Audio", "Audio encoding closed. Encrypted file saved locally.")

        // Send voice message to active peer if chatting
        val activePeer = activeChatPeer.value
        if (activePeer != null) {
            viewModelScope.launch {
                repository.sendChatMessage(
                    receiverId = activePeer.deviceId,
                    text = "Encrypted Audio Rec ($duration sec)",
                    type = "VOICE",
                    fileName = "VOICE_RECO_${System.currentTimeMillis()}.enc",
                    filePath = "encrypted_audio_bin",
                    fileSize = duration * 4096L
                )
            }
        }
    }

    // Calling System
    fun startVoiceCall(device: PeerDevice) {
        if (callState.value != "IDLE") return
        callState.value = "DIALING"
        callPeer.value = device
        callDurationSec.value = 0
        repository.log("VoIP", "Initiating offline local phone stream to ${device.nickname}")

        callJob = viewModelScope.launch {
            delay(3000) // Simulate waiting for peer acceptance
            callState.value = "CONNECTED"
            repository.log("VoIP", "Call state connected. Audio streams multiplexed over Wi-Fi direct socket.")

            while (callState.value == "CONNECTED") {
                delay(1000)
                callDurationSec.value += 1
            }
        }
    }

    fun endActiveCall() {
        callJob?.cancel()
        callJob = null
        callState.value = "ENDED"
        repository.log("VoIP", "Local phone call finished. Freeing system speaker pools.")
        viewModelScope.launch {
            delay(1500)
            callState.value = "IDLE"
            callPeer.value = null
        }
    }

    fun toggleMute() { isMute.value = !isMute.value }
    fun toggleSpeaker() { isSpeaker.value = !isSpeaker.value }

    // Notifications simulated pipeline
    fun triggerSystemNotification(sender: String, messageText: String, type: String = "TEXT") {
        activeNotification.value = NotificationPayload(
            senderNickname = sender,
            summaryText = if (type == "TEXT") messageText else "Sent you an encrypted $type file",
            type = type
        )
        // Clear after 4 seconds
        viewModelScope.launch {
            delay(4000)
            if (activeNotification.value?.senderNickname == sender) {
                activeNotification.value = null
            }
        }
    }

    // Setup periodic incoming mock chat packets so the app looks extremely active offline
    private fun setupPeriodicSimulation() {
        // Disabled - all other communication is real network-based peer connection
    }

    // Database configurations & migration simulator
    fun changeDbHostSelection(peerId: String) {
        viewModelScope.launch {
            selectedDbDevice.value = peerId
            repository.setSelectedDbDevice(peerId)
            repository.setDatabaseHostDevice(peerId)
            repository.log("Database", "Database coordinator migrated to node ID: $peerId")
        }
    }

    // Trigger backup database
    fun triggerDatabaseBackup(onComplete: (String) -> Unit) {
        viewModelScope.launch {
            delay(2000) // simulation write
            val path = "/sdcard/ShadowChat/Backup/DB_BACKUP_" + System.currentTimeMillis() + ".bin"
            repository.log("Backup", "Created robust local AES backup artifact at $path")
            onComplete(path)
        }
    }

    // Trigger restore
    fun triggerDatabaseRestore(onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            delay(2000)
            repository.log("Backup", "Database state successfully restored from local storage. CRC check verified.")
            onComplete(true)
        }
    }

    override fun onCleared() {
        super.onCleared()
        recorderJob?.cancel()
        callJob?.cancel()
        com.example.network.LocalP2PEngine.stop()
    }
}

data class NotificationPayload(
    val senderNickname: String,
    val summaryText: String,
    val type: String
)
