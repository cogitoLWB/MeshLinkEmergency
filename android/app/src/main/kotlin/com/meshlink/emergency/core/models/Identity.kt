package com.meshlink.emergency.core.models

import com.meshlink.emergency.core.protocol.DeviceCapability
import kotlinx.serialization.Serializable

/** 设备身份（文档 6.1 节） */
@Serializable
data class DeviceIdentity(
    val id: String,
    val deviceName: String? = null,
    /** base64 长期公钥（Ed25519） */
    val longTermPublicKey: String,
    /** base64 加密后的长期私钥 */
    val longTermPrivateKeyEncrypted: String,
    val createdAt: Long,
    val updatedAt: Long,
)

/** 设备临时身份 - 用于广播，定期轮换（文档 4.1 节） */
@Serializable
data class EphemeralIdentity(
    val deviceEphemeralId: String,
    val publicKeyHash: String,
    val rotatedAt: Long,
)

/**
 * 设备广播内容（文档 4.1 节）
 * 不包含手机号、昵称、真实 ID，只广播必要连接信息。
 */
@Serializable
data class DeviceAdvertisement(
    val protocol: String,
    val deviceEphemeralId: String,
    val capability: List<DeviceCapability>,
    val batteryLevel: Int,
    val publicKeyHash: String,
)
