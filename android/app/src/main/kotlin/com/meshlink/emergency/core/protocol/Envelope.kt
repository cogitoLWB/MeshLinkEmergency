package com.meshlink.emergency.core.protocol

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * 加密信息块（文档 7.1 节）
 */
@Serializable
data class EncryptionInfo(
    val type: String = "none", // none|group|e2e
    val keyId: String? = null,
)

/**
 * 消息 Envelope - 所有消息外层统一格式（文档 7.1 节）。
 *
 * 转发时只能修改 ttl / hopCount，原始 payload 与 signature 不变。
 */
@Serializable
data class MessageEnvelope(
    val version: String = PROTOCOL_VERSION,
    val messageId: String,
    val sourceId: String,
    val destinationId: String, // "broadcast" | 设备 ID | 群组 ID
    val groupId: String? = null,
    val messageType: String,
    val priority: String,
    val createdAt: Long,
    val expiresAt: Long,
    val ttl: Int,
    val hopCount: Int,
    val encryption: EncryptionInfo = EncryptionInfo(),
    /** payload 序列化后的字符串（JSON） */
    val payload: String,
    /** base64 签名，覆盖除 signature/ttl/hopCount 外的字段 */
    val signature: String? = null,
) {
    val type: MessageType get() = MessageType.from(messageType)
    val prio: Priority get() = runCatching { Priority.valueOf(priority) }.getOrDefault(Priority.normal)
}

/** 协议级 JSON（稳定排序键，便于跨平台签名一致） */
val MeshJson: Json = Json {
    encodeDefaults = true
    ignoreUnknownKeys = true
}

/** 默认优先级（文档 7.2 节） */
fun defaultPriorityFor(type: MessageType): Priority = when (type) {
    MessageType.sos, MessageType.sos_voice -> Priority.critical
    MessageType.safe, MessageType.location, MessageType.system,
    MessageType.key_exchange, MessageType.nfc_invite -> Priority.high
    MessageType.ack -> Priority.low
    else -> Priority.normal
}

/** 构造 Envelope（不含签名，签名由 crypto 模块附加） */
fun buildEnvelope(
    sourceId: String,
    messageType: MessageType,
    payloadJson: String,
    destinationId: String = "broadcast",
    groupId: String? = null,
    priority: Priority = defaultPriorityFor(messageType),
    ttl: Int = DEFAULT_TTL,
    createdAt: Long = System.currentTimeMillis(),
    expiresAt: Long = createdAt + (ttlCacheMs[messageType] ?: ttlCacheMs.getValue(MessageType.text)),
    encryption: EncryptionInfo = EncryptionInfo(),
    messageId: String = UUID.randomUUID().toString(),
    hopCount: Int = 0,
): MessageEnvelope = MessageEnvelope(
    version = PROTOCOL_VERSION,
    messageId = messageId,
    sourceId = sourceId,
    destinationId = destinationId,
    groupId = groupId,
    messageType = messageType.name,
    priority = priority.name,
    createdAt = createdAt,
    expiresAt = expiresAt,
    ttl = ttl,
    hopCount = hopCount,
    encryption = encryption,
    payload = payloadJson,
)

/** 序列化为传输字符串 */
fun MessageEnvelope.serialize(): String = MeshJson.encodeToString(MessageEnvelope.serializer(), this)

/** 反序列化 */
fun deserializeEnvelope(raw: String): MessageEnvelope =
    MeshJson.decodeFromString(MessageEnvelope.serializer(), raw)

/**
 * 签名域 - 排除转发时会变化的字段，保证签名跨跳稳定（文档 7.3 节）。
 * 排除：signature / ttl / hopCount
 */
fun MessageEnvelope.signingInput(): String {
    val copy = copy(signature = null, ttl = 0, hopCount = 0)
    return MeshJson.encodeToString(MessageEnvelope.serializer(), copy)
}

/** 转发时构造下一跳 Envelope：ttl-1, hopCount+1，payload 与 signature 不变 */
fun MessageEnvelope.forRelay(): MessageEnvelope =
    copy(ttl = maxOf(0, ttl - 1), hopCount = hopCount + 1)

/** 是否已过期 */
fun MessageEnvelope.isExpired(now: Long = System.currentTimeMillis()): Boolean = expiresAt < now

/** 是否发往本设备 */
fun MessageEnvelope.isForMe(myDeviceId: String): Boolean =
    destinationId == "broadcast" || destinationId == myDeviceId || (groupId != null && destinationId == groupId)
