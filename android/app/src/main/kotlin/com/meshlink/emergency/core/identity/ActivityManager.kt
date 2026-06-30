package com.meshlink.emergency.core.identity

import com.meshlink.emergency.core.protocol.ActivityTemplate
import com.meshlink.emergency.core.protocol.CrossGroupMark
import com.meshlink.emergency.core.protocol.MemberRole
import com.meshlink.emergency.core.protocol.TemplateGroup
import com.meshlink.emergency.core.storage.GroupDao
import com.meshlink.emergency.core.storage.GroupEntity
import com.meshlink.emergency.core.storage.GroupMemberEntity
import java.util.UUID

/**
 * 活动管理器：一键生成活动结构 + 权限鉴权（学生会活动模式）
 *
 * 设计思路（宽松权限模型）：
 * - commander: 总指挥，可全局广播 + SOS + 跨组发送 + 接收任意组回复
 * - leader:    组长，可组内消息 + 跨组消息（带 crossGroup 标记） + 接收跨组回复
 * - member:    组员，可组内消息 + 临时跨组回复（针对收到的跨组消息回复时允许）
 */
class ActivityManager(private val groupDao: GroupDao) {

    /**
     * 一键创建活动：根据模板生成所有群组 + 把自己加入对应角色。
     *
     * @param template 活动模板
     * @param myPublicKey 本机公钥（base64）
     * @param myDisplayName 本机显示名
     * @param myInitialRole 本机初始角色（通常是 commander，作为总控发起活动）
     * @param myGroupId 本机所属群组（commander 通常在 "command" 组）
     * @return 创建的群组 ID 列表
     */
    fun createActivity(
        template: ActivityTemplate,
        myPublicKey: String,
        myDisplayName: String,
        myInitialRole: MemberRole = MemberRole.commander,
        myGroupId: String = "command",
    ): List<String> {
        val now = System.currentTimeMillis()
        val activityId = "act_${UUID.randomUUID().toString().take(8)}"
        val createdGroupIds = mutableListOf<String>()

        for (g in template.groups) {
            val groupId = "${activityId}_${g.id}"
            val entity = GroupEntity(
                id = groupId,
                name = "${template.displayName}-${g.name}",
                groupType = "event",
                sharedKeyEncrypted = null,
                joinMethods = "invite,nfc,short_code",
                createdAt = now,
                updatedAt = now,
            )
            groupDao.upsert(entity)
            createdGroupIds.add(groupId)

            // 如果是自己初始所在的组，把自己加进去
            if (g.id == myGroupId) {
                groupDao.addMember(GroupMemberEntity(
                    id = UUID.randomUUID().toString(),
                    groupId = groupId,
                    memberPublicKey = myPublicKey,
                    displayName = myDisplayName,
                    role = myInitialRole.name,
                    trusted = true,
                    createdAt = now,
                ))
            }
        }
        return createdGroupIds
    }

    /**
     * 加入指定组（学生加入某个组的场景）
     */
    fun joinGroup(
        groupId: String,
        memberPublicKey: String,
        displayName: String,
        role: MemberRole = MemberRole.member,
    ) {
        groupDao.addMember(GroupMemberEntity(
            id = UUID.randomUUID().toString(),
            groupId = groupId,
            memberPublicKey = memberPublicKey,
            displayName = displayName,
            role = role.name,
            trusted = true,
            createdAt = System.currentTimeMillis(),
        ))
        // 更新群组 updatedAt
        groupDao.get(groupId)?.let { g ->
            groupDao.upsert(g.copy(updatedAt = System.currentTimeMillis()))
        }
    }

    /**
     * 获取本机在某个群组的角色
     */
    fun myRoleInGroup(groupId: String, myPublicKey: String): MemberRole? {
        val members = groupDao.listMembers(groupId)
        val me = members.find { it.memberPublicKey == myPublicKey } ?: return null
        return runCatching { MemberRole.valueOf(me.role) }.getOrNull()
    }

    /**
     * 权限检查：是否能向目标群组发送消息
     *
     * 规则：
     * - commander: 可发任意目标（包括 broadcast）
     * - leader:    目标是自己所在组 → 允许；目标是其他组 → 允许（跨组）
     * - member:    目标是自己所在组 → 允许；目标不是自己组 → 拒绝（除非 replyTo 不为空，即临时跨组回复）
     */
    fun canSendTo(
        myPublicKey: String,
        fromGroupId: String?,
        targetGroupId: String,
        crossGroup: CrossGroupMark? = null,
    ): Boolean {
        // 广播消息：只有 commander 能发
        if (targetGroupId == "broadcast") {
            return hasGlobalRole(myPublicKey, MemberRole.commander)
        }

        fromGroupId ?: return false

        // 自己所在组
        if (fromGroupId == targetGroupId) return true

        // 跨组场景
        val role = myRoleInGroup(fromGroupId, myPublicKey) ?: return false
        return when (role) {
            MemberRole.commander -> true
            MemberRole.leader -> true
            MemberRole.member -> crossGroup?.replyTo != null  // member 仅能临时跨组回复
        }
    }

    /** 检查本机在任意群组中是否拥有指定角色（用于 broadcast 鉴权） */
    private fun hasGlobalRole(myPublicKey: String, role: MemberRole): Boolean {
        return groupDao.list().any { g ->
            groupDao.listMembers(g.id).any { it.memberPublicKey == myPublicKey && it.role == role.name }
        }
    }

    /**
     * 列出本机参与的所有群组及其角色
     */
    fun myGroups(myPublicKey: String): List<Pair<String, MemberRole>> {
        return groupDao.list().mapNotNull { g ->
            val me = groupDao.listMembers(g.id).find { it.memberPublicKey == myPublicKey }
            me?.let { g.id to runCatching { MemberRole.valueOf(it.role) }.getOrDefault(MemberRole.member) }
        }
    }
}
