package com.meshlink.emergency.core.models

import com.meshlink.emergency.core.protocol.GroupType
import kotlinx.serialization.Serializable

/** NFC 入群邀请（文档 8.5 节） */
@Serializable
data class NfcInvitePayload(
    val type: String = "meshlink_nfc_invite",
    val version: String,
    val groupId: String,
    val groupName: String,
    val groupType: GroupType,
    val inviteToken: String,
    val creatorPublicKey: String,
    val keyExchangeHint: String? = "x25519",
    val expiresAt: Long,
)

/** NFC 入群结果（文档 8.5 节） */
@Serializable
data class NfcJoinResult(
    val groupId: String,
    val status: NfcJoinStatus,
    val groupName: String? = null,
    val error: String? = null,
)

enum class NfcJoinStatus { joined, pending_confirmation, expired, failed }

/** 邀请校验结果 */
data class InviteValidation(val valid: Boolean, val expired: Boolean, val reason: String? = null)
