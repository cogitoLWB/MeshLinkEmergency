package com.meshlink.emergency.core.protocol

/**
 * 协议常量（对应技术文档 4.4 / 6 / 7 节）
 */

/** 协议版本，对应广播 "meshlink-v1" 与 Envelope.version */
const val PROTOCOL_NAME = "meshlink-v1"
const val PROTOCOL_VERSION = "1.0"

/** 消息类型（文档 4.4 节） */
enum class MessageType {
    text, voice, sos, sos_voice, safe, location, system, group, ack, key_exchange, nfc_invite;

    companion object {
        fun from(s: String): MessageType = entries.firstOrNull { it.name == s } ?: text
    }
}

/** 消息优先级（文档 7.2 节） */
enum class Priority { critical, high, normal, low }

/** 优先级权重，数值越小越先处理 */
val Priority.weight: Int
    get() = when (this) {
        Priority.critical -> 0
        Priority.high -> 1
        Priority.normal -> 2
        Priority.low -> 3
    }

/** 默认 TTL（跳数，文档 7.1 节默认 6） */
const val DEFAULT_TTL = 6

/** 各类消息缓存/过期时长（文档 4.3 节，毫秒） */
val ttlCacheMs: Map<MessageType, Long> = mapOf(
    MessageType.text to 30L * 60 * 1000,
    MessageType.voice to 30L * 60 * 1000,
    MessageType.sos to 6L * 60 * 60 * 1000,
    MessageType.sos_voice to 6L * 60 * 60 * 1000,
    MessageType.safe to 6L * 60 * 60 * 1000,
    MessageType.location to 30L * 60 * 1000,
    MessageType.system to 60L * 60 * 1000,
    MessageType.group to 30L * 60 * 1000,
    MessageType.ack to 5L * 60 * 1000,
    MessageType.key_exchange to 30L * 60 * 1000,
    MessageType.nfc_invite to 60L * 60 * 1000,
)

/** 连接类型（文档 8.3 节） */
enum class ConnectionType { ble, wifi_direct, nearby, multipeer, lan }

/** 设备能力（文档 4.1 节） */
enum class DeviceCapability { ble, wifi, relay, voice, nfc, location }

/** 加密策略（文档 7.1 / 4.9 节） */
enum class EncryptionType { none, group, e2e }

/** 群组类型（文档 4.6 / 8.5 节） */
enum class GroupType { family, outdoor, event, rescue, nearby }

/** 电量策略阈值（文档 4.11 节，百分比） */
const val BATTERY_RELAY_HIGH = 60
const val BATTERY_RELAY_MID = 30
const val BATTERY_RELAY_LOW = 15

/** 语音参数（文档 4.5.2 节） */
const val VOICE_CODEC = "opus"
const val VOICE_SAMPLE_RATE_HZ = 16000
const val VOICE_BITRATE_BPS = 8000
const val VOICE_DEFAULT_CHUNK_BYTES = 1024

/** 普通语音建议时长上限（文档 4.5.1 节，秒） */
const val VOICE_MAX_NORMAL_SECONDS = 15
const val VOICE_MAX_SOS_SECONDS = 20

/** 去重缓存清理周期（毫秒） */
const val DEDUP_GC_INTERVAL_MS = 60_000L
