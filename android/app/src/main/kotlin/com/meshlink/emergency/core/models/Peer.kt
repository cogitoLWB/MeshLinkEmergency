package com.meshlink.emergency.core.models

import com.meshlink.emergency.core.protocol.DeviceCapability
import com.meshlink.emergency.core.protocol.ConnectionType
import kotlinx.serialization.Serializable

/** 信任级别（文档 6.2 节 trust_level） */
enum class TrustLevel { unknown, verified, trusted, blocked }

/**
 * PeerInfo - 发现到的附近设备（文档 8.3 节）
 */
@Serializable
data class PeerInfo(
    val peerId: String,
    val ephemeralId: String? = null,
    val displayName: String? = null,
    val connectionType: ConnectionType = ConnectionType.lan,
    val signalStrength: Int? = null,
    val batteryLevel: Int? = null,
    val capabilities: List<DeviceCapability> = emptyList(),
    val lastSeenAt: Long,
    val trustLevel: TrustLevel = TrustLevel.unknown,
    val canRelay: Boolean = false,
)

/** 信号强度等级 */
fun signalLevel(rssi: Int?): String = when {
    rssi == null -> "unknown"
    rssi >= -60 -> "strong"
    rssi >= -80 -> "medium"
    else -> "weak"
}
