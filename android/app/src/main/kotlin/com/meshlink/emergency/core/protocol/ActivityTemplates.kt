package com.meshlink.emergency.core.protocol

/**
 * 成员角色（学生会活动模式用）
 *
 * 权限模型（宽松版，允许临时跨组）：
 * - commander: 总指挥，可全局广播 + SOS + 跨组发送 + 接收任意组回复
 * - leader:    组长，可组内消息 + 跨组消息（带 crossGroup 标记） + 接收跨组回复
 * - member:    组员，可组内消息 + 临时跨组回复（针对收到的跨组消息回复时允许）
 */
enum class MemberRole { commander, leader, member }

/**
 * 预设活动模板（学生会场景）
 */
enum class ActivityTemplate(val displayName: String, val groups: List<TemplateGroup>) {
    SPORTS_MEET(
        "校运会",
        listOf(
            TemplateGroup("command", "总控频道", MemberRole.commander),
            TemplateGroup("security", "安保组", MemberRole.leader),
            TemplateGroup("logistics", "后勤组", MemberRole.leader),
            TemplateGroup("referee", "裁判组", MemberRole.leader),
            TemplateGroup("mobile", "机动组", MemberRole.leader),
        ),
    ),
    CULTURE_FESTIVAL(
        "文化节",
        listOf(
            TemplateGroup("command", "总控频道", MemberRole.commander),
            TemplateGroup("stage", "舞台组", MemberRole.leader),
            TemplateGroup("booth", "摊位组", MemberRole.leader),
            TemplateGroup("security", "安保组", MemberRole.leader),
            TemplateGroup("media", "宣传组", MemberRole.leader),
        ),
    ),
    NEW_STUDENT(
        "迎新活动",
        listOf(
            TemplateGroup("command", "总控频道", MemberRole.commander),
            TemplateGroup("gate", "校门引导", MemberRole.leader),
            TemplateGroup("dorm", "宿舍引导", MemberRole.leader),
            TemplateGroup("checkin", "报到点", MemberRole.leader),
            TemplateGroup("mobile", "机动组", MemberRole.leader),
        ),
    ),
    EXAM(
        "大型考试",
        listOf(
            TemplateGroup("command", "总控频道", MemberRole.commander),
            TemplateGroup("invigilate", "监考组", MemberRole.leader),
            TemplateGroup("logistics", "后勤组", MemberRole.leader),
            TemplateGroup("security", "安保组", MemberRole.leader),
        ),
    ),
}

/** 模板中的单个群组定义 */
data class TemplateGroup(
    val id: String,
    val name: String,
    val defaultRole: MemberRole,
)

/**
 * 跨组消息标记（用于 member 临时回复鉴权）
 *
 * 当 leader/commander 发起跨组消息时，payload 中带 crossGroup=true 和 targetGroupId。
 * member 收到后可以针对该消息回复（replyTo），回复时也带 crossGroup=true。
 */
data class CrossGroupMark(
    val fromGroupId: String,
    val targetGroupId: String,
    val replyTo: String? = null,
)
