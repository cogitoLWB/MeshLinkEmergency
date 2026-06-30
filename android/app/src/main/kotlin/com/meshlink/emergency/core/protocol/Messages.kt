package com.meshlink.emergency.core.protocol

import com.meshlink.emergency.core.models.LocationPayload
import com.meshlink.emergency.core.models.LocationSharingMode
import kotlinx.serialization.Serializable

/** SOS 类型（文档 3.1 / 4.4 节） */
@Serializable
enum class SosType {
    injured, trapped, water, medicine, food, rescue, family_lost, other
}

/* ----------------- 各类型 payload（文档 4.4 节） ----------------- */

@Serializable
data class TextPayload(
    val type: String = "text",
    val content: String,
    val senderName: String? = null,
    val timestamp: Long,
)

@Serializable
data class VoicePayload(
    val type: String = "voice",
    val audioCodec: String = "opus",
    val durationMs: Long,
    val sizeBytes: Long,
    val audioPayload: String,
    val transcript: String? = null,
    val timestamp: Long,
)

@Serializable
data class SosPayload(
    val type: String = "sos",
    val sosType: SosType,
    val content: String,
    val location: LocationPayload? = null,
    val batteryLevel: Int? = null,
    val timestamp: Long,
)

@Serializable
data class SosVoicePayload(
    val type: String = "sos_voice",
    val sosType: SosType,
    val audioCodec: String = "opus",
    val durationMs: Long,
    val sizeBytes: Long,
    val audioPayload: String,
    val location: LocationPayload? = null,
    val batteryLevel: Int? = null,
    val timestamp: Long,
)

@Serializable
data class SafePayload(
    val type: String = "safe",
    val content: String,
    val locationSharing: LocationSharingMode,
    val batteryLevel: Int? = null,
    val location: LocationPayload? = null,
    val timestamp: Long,
)

@Serializable
data class LocationMessagePayload(
    val type: String = "location",
    val sharingMode: LocationSharingMode,
    val lat: Double,
    val lng: Double,
    val accuracy: Int? = null,
    val source: String? = null,
    val timestamp: Long,
)

/**
 * 创建消息输入（文档 8.1 节）。
 */
data class CreateMessageInput(
    val type: MessageType,
    val content: String? = null,
    val voiceFilePath: String? = null,
    val transcript: String? = null,
    val groupId: String? = null,
    val destinationId: String? = null,
    val priority: Priority? = null,
    val location: LocationPayload? = null,
    val audioPayload: String? = null,
    val durationMs: Long? = null,
    val sizeBytes: Long? = null,
    val sosType: SosType? = null,
    val batteryLevel: Int? = null,
    val locationSharing: LocationSharingMode? = null,
)

/** 发送结果（文档 8.2 节） */
data class SendMessageResult(
    val messageId: String,
    val status: SendStatus,
    val sentPeers: List<String>,
)

enum class SendStatus { queued, sent, partially_sent, failed }
