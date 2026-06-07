package com.example.network

import android.util.Log
import com.example.data.model.PeerDevice
import com.example.data.repository.ShadowChatRepository
import com.example.security.CryptoUtils
import kotlinx.coroutines.*
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.Collections

object LocalP2PEngine {
    private const val TAG = "LocalP2PEngine"
    private const val PORT = 18182
    private var socket: DatagramSocket? = null
    private var isRunning = false
    private var job: Job? = null
    private var repository: ShadowChatRepository? = null

    // Callbacks to trigger UI notification in MainActivity/ViewModel
    var onMessageReceivedListener: ((senderNickname: String, messageText: String, messageType: String) -> Unit)? = null

    fun getLocalIpAddress(): String? {
        try {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (intf in interfaces) {
                val addrs = Collections.list(intf.inetAddresses)
                for (addr in addrs) {
                    if (!addr.isLoopbackAddress) {
                        val sAddr = addr.hostAddress
                        val isIPv4 = sAddr.indexOf(':') < 0
                        if (isIPv4) {
                            return sAddr
                        }
                    }
                }
            }
        } catch (ex: Exception) {
            Log.e(TAG, "Error getting local IP address", ex)
        }
        return null
    }

    fun start(repo: ShadowChatRepository) {
        if (isRunning) return
        repository = repo
        isRunning = true
        job = CoroutineScope(Dispatchers.IO).launch {
            listenLoop()
        }
        repo.log("P2P_Engine", "Local P2P mesh radio engine started on UDP port $PORT.")
    }

    fun stop() {
        isRunning = false
        socket?.close()
        socket = null
        job?.cancel()
        job = null
    }

    private suspend fun listenLoop() {
        try {
            val ds = DatagramSocket(PORT).apply {
                reuseAddress = true
                broadcast = true
            }
            socket = ds
            val buffer = ByteArray(8192)
            while (isRunning) {
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    withContext(Dispatchers.IO) {
                        ds.receive(packet)
                    }
                    val message = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    handleIncomingPacket(message, packet.address.hostAddress)
                } catch (e: Exception) {
                    if (!isRunning) break
                    Log.e(TAG, "Error receiving packet", e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Socket loop error", e)
        }
    }

    private suspend fun handleIncomingPacket(payload: String, senderIp: String) {
        val repo = repository ?: return
        val parts = payload.split("|")
        if (parts.isEmpty()) return

        val command = parts[0]
        val myId = repo.getMyDeviceId()

        when (command) {
            "SHADOW_DISCOVER" -> {
                if (parts.size >= 7) {
                    val peerId = parts[1]
                    val peerDeviceName = parts[2]
                    val peerNickname = parts[3]
                    val peerModel = parts[4]
                    val peerKey = parts[5]
                    val peerIp = parts[6]

                    if (peerId != myId) {
                        // Check if we already have this device in database
                        val existing = repo.getDeviceById(peerId)
                        val status = existing?.status ?: "DISCOVERED"
                        
                        val peer = PeerDevice(
                            deviceId = peerId,
                            deviceName = peerDeviceName,
                            nickname = peerNickname,
                            deviceModel = peerModel,
                            pairingKey = peerKey,
                            status = status,
                            lastConnected = System.currentTimeMillis(),
                            ipAddress = peerIp
                        )
                        repo.addOrUpdateDevice(peer)
                        repo.log("P2P_Discover", "Discovered node $peerNickname ($peerModel) at IP $peerIp via broadcast.")

                        // Unicast reply back with our details
                        val ourIp = getLocalIpAddress() ?: "0.0.0.0"
                        sendPacket(
                            targetIp = peerIp,
                            payload = "SHADOW_REPLY|$myId|${repo.getMyDeviceName()}|${repo.getMyNickname()}|${repo.getMyDeviceModel()}|${repo.getMyPairingKey()}|$ourIp"
                        )
                    }
                }
            }
            "SHADOW_REPLY" -> {
                if (parts.size >= 7) {
                    val peerId = parts[1]
                    val peerDeviceName = parts[2]
                    val peerNickname = parts[3]
                    val peerModel = parts[4]
                    val peerKey = parts[5]
                    val peerIp = parts[6]

                    if (peerId != myId) {
                        val existing = repo.getDeviceById(peerId)
                        val status = existing?.status ?: "DISCOVERED"

                        val peer = PeerDevice(
                            deviceId = peerId,
                            deviceName = peerDeviceName,
                            nickname = peerNickname,
                            deviceModel = peerModel,
                            pairingKey = peerKey,
                            status = status,
                            lastConnected = System.currentTimeMillis(),
                            ipAddress = peerIp
                        )
                        repo.addOrUpdateDevice(peer)
                        repo.log("P2P_Discover", "Linked response from node $peerNickname ($peerModel) at IP $peerIp.")
                    }
                }
            }
            "SHADOW_MESSAGE" -> {
                if (parts.size >= 10) {
                    val remoteSenderId = parts[1]
                    val remoteSenderNick = parts[2]
                    val remoteMsgId = parts[3]
                    val encryptedText = parts[4]
                    val msgType = parts[5]
                    val fileName = parts[6].takeIf { it.isNotEmpty() && it != "null" }
                    val filePath = parts[7].takeIf { it.isNotEmpty() && it != "null" }
                    val fileSize = parts[8].toLongOrNull() ?: 0L
                    val timestamp = parts[9].toLongOrNull() ?: System.currentTimeMillis()

                    if (remoteSenderId != myId) {
                        // Check block status
                        val existing = repo.getDeviceById(remoteSenderId)
                        if (existing?.status == "BLOCKED") {
                            repo.log("P2P_Msg", "Blocked incoming message from $remoteSenderNick.")
                            return
                        }

                        // Save received message
                        val decrypted = try { CryptoUtils.decrypt(encryptedText) } catch (e: Exception) { "[Decryption Failure]" }
                        repo.receiveRealMessage(
                            senderId = remoteSenderId,
                            senderNickname = remoteSenderNick,
                            text = decrypted,
                            type = msgType,
                            fileName = fileName,
                            filePath = filePath,
                            fileSize = fileSize,
                            timestamp = timestamp
                        )

                        onMessageReceivedListener?.invoke(remoteSenderNick, decrypted, msgType)
                    }
                }
            }
        }
    }

    fun broadcastDiscovery() {
        val repo = repository ?: return
        val ourIp = getLocalIpAddress() ?: "0.0.0.0"
        val myId = repo.getMyDeviceId()
        val payload = "SHADOW_DISCOVER|$myId|${repo.getMyDeviceName()}|${repo.getMyNickname()}|${repo.getMyDeviceModel()}|${repo.getMyPairingKey()}|$ourIp"
        
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val ds = socket ?: DatagramSocket().apply { broadcast = true }
                val address = InetAddress.getByName("255.255.255.255")
                val data = payload.toByteArray(Charsets.UTF_8)
                val packet = DatagramPacket(data, data.size, address, PORT)
                ds.send(packet)
                repo.log("P2P_Engine", "Broadcasted search ping on IP $ourIp.")
            } catch (e: Exception) {
                Log.e(TAG, "Failed broadcast", e)
                repo.log("P2P_Engine", "Broadcast scan warning: Local Wi-Fi mesh radio restricted.")
            }
        }
    }

    fun sendPacket(targetIp: String, payload: String) {
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val ds = socket ?: DatagramSocket()
                val address = InetAddress.getByName(targetIp)
                val data = payload.toByteArray(Charsets.UTF_8)
                val packet = DatagramPacket(data, data.size, address, PORT)
                ds.send(packet)
            } catch (e: Exception) {
                Log.e(TAG, "Unicast send failed to $targetIp", e)
            }
        }
    }
}
