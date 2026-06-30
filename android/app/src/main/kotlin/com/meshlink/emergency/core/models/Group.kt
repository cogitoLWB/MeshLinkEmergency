package com.meshlink.emergency.core.models

import com.meshlink.emergency.core.protocol.GroupType
import kotlinx.serialization.Serializable

/** 入群方式（文档 4.6 节） */
enum class JoinMethod { qr, nfc, short_code, invite, key_import }

/** 成员角色 */
enum class MemberRole { member, admin, rescue }

@Serializable
data class GroupMember(
    val id: String,
    val groupId: String,
    val memberPublicKey: String,
    val displayName: String? = null,
    val role: MemberRole = MemberRole.member,
    val trusted: Boolean = false,
    val createdAt: Long,
)

@Serializable
data class Group(
    val id: String,
    val name: String,
    val groupType: GroupType,
    val sharedKeyEncrypted: String? = null,
    val joinMethods: List<JoinMethod> = emptyList(),
    val createdAt: Long,
    val updatedAt: Long,
    val members: List<GroupMember> = emptyList(),
)
