package com.meshlink.emergency.core.nfc

import com.meshlink.emergency.core.models.InviteValidation
import com.meshlink.emergency.core.models.NfcInvitePayload
import com.meshlink.emergency.core.models.NfcJoinResult
import com.meshlink.emergency.core.models.NfcJoinStatus
import com.meshlink.emergency.core.protocol.GroupType
import com.meshlink.emergency.core.protocol.PROTOCOL_VERSION
import com.meshlink.emergency.core.protocol.MeshJson
import kotlinx.serialization.json.Json
import java.util.UUID

/** 创建 NFC 入群邀请（文档 4.7.2 节） */
fun createInvite(
    groupName: String,
    groupType: GroupType,
    creatorPublicKey: String,
    groupId: String = UUID.randomUUID().toString(),
    ttlMs: Long = 60 * 60 * 1000,
    now: Long = System.currentTimeMillis(),
): NfcInvitePayload = NfcInvitePayload(
    version = PROTOCOL_VERSION,
    groupId = groupId,
    groupName = groupName,
    groupType = groupType,
    inviteToken = UUID.randomUUID().toString(),
    creatorPublicKey = creatorPublicKey,
    expiresAt = now + ttlMs,
)

fun encodeInvite(invite: NfcInvitePayload): String =
    MeshJson.encodeToString(NfcInvitePayload.serializer(), invite)

fun decodeInvite(raw: String): NfcInvitePayload {
    val obj = MeshJson.decodeFromString(NfcInvitePayload.serializer(), raw)
    if (obj.type != "meshlink_nfc_invite") error("not a meshlink nfc invite: ${obj.type}")
    return obj
}

/** 校验邀请（文档 4.7.3 节安全策略） */
fun validateInvite(invite: NfcInvitePayload, now: Long = System.currentTimeMillis()): InviteValidation {
    if (invite.inviteToken.isBlank()) return InviteValidation(false, false, "missing invite token")
    if (invite.creatorPublicKey.isBlank()) return InviteValidation(false, false, "missing creator public key")
    if (invite.expiresAt < now) return InviteValidation(false, true, "invite expired")
    return InviteValidation(true, false)
}

/**
 * 处理一次 NFC 入群（文档 4.7.1 / 8.5 节流程）。
 * 需用户手动确认，因此有效邀请返回 pending_confirmation。
 */
fun processNfcJoin(raw: String, now: Long = System.currentTimeMillis()): Pair<NfcInvitePayload?, NfcJoinResult> {
    val invite = try { decodeInvite(raw) } catch (e: Exception) {
        return null to NfcJoinResult("", NfcJoinStatus.failed, error = e.message ?: "invalid payload")
    }
    val v = validateInvite(invite, now)
    if (!v.valid) {
        return invite to NfcJoinResult(
            invite.groupId,
            if (v.expired) NfcJoinStatus.expired else NfcJoinStatus.failed,
            invite.groupName,
            v.reason,
        )
    }
    return invite to NfcJoinResult(invite.groupId, NfcJoinStatus.pending_confirmation, invite.groupName)
}

/** 用户确认后调用 */
fun confirmJoin(invite: NfcInvitePayload): NfcJoinResult =
    NfcJoinResult(invite.groupId, NfcJoinStatus.joined, invite.groupName)
