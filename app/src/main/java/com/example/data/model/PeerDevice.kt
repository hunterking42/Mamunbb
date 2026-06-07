package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "peer_devices")
data class PeerDevice(
    @PrimaryKey val deviceId: String,
    val deviceName: String,
    val nickname: String,
    val deviceModel: String,
    val pairingKey: String,
    val status: String, // "DISCOVERED", "PAIRED", "BLOCKED", "ALLOWED"
    val lastConnected: Long,
    val isDatabaseHost: Boolean = false,
    val ipAddress: String? = null
)
