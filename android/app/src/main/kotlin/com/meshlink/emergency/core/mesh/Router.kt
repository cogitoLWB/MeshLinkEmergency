package com.meshlink.emergency.core.mesh

import com.meshlink.emergency.core.protocol.BATTERY_RELAY_LOW
import com.meshlink.emergency.core.protocol.MessageEnvelope
import com.meshlink.emergency.core.protocol.MessageType
import com.meshlink.emergency.core.protocol.Priority
import com.meshlink.emergency.core.protocol.isExpired
import com.meshlink.emergency.core.protocol.isForMe

/** 转发上下文：本机状态 */
data class RelayContext(
    val myDeviceId: String,
    val batteryLevel: Int,
    val relayEnabled: Boolean,
    val networkPoor: Boolean,
    val dedup: DedupStore,
    val now: Long = System.currentTimeMillis(),
)

/** 入站处理结果 */
data class IncomingResult(
    val duplicate: Boolean,
    val delivered: Boolean,
    val shouldRelay: Boolean,
    val trusted: Boolean,
    val expired: Boolean,
)

/**
 * should_relay 规则（文档 7.3 节伪代码逐条实现）
 */
fun shouldRelay(env: MessageEnvelope, ctx: RelayContext): Boolean {
    if (env.ttl <= 0) return false
    if (env.expiresAt < ctx.now) return false
    if (ctx.batteryLevel < BATTERY_RELAY_LOW && env.prio != Priority.critical) return false
    if (env.type == MessageType.sos || env.type == MessageType.sos_voice) return true
    if (env.type == MessageType.voice && ctx.networkPoor) return false
    if (ctx.relayEnabled) return true
    return false
}

/**
 * 处理入站消息（文档 7.3 节 handle_incoming_message）。
 *
 * @param verifySignature 验签函数
 */
fun handleIncomingMessage(
    env: MessageEnvelope,
    fromPeerId: String?,
    ctx: RelayContext,
    verifySignature: (MessageEnvelope) -> Boolean,
): IncomingResult {
    @Suppress("UNUSED_PARAMETER") val fromPeer = fromPeerId // 保留语义（转发时排除来源）

    if (ctx.dedup.has(env.messageId, ctx.now)) {
        return IncomingResult(true, false, false, false, false)
    }
    ctx.dedup.add(env.messageId, env.type, env.sourceId, ctx.now)

    val expired = env.isExpired(ctx.now)
    val trusted = verifySignature(env)

    if (expired) {
        return IncomingResult(false, false, false, trusted, true)
    }

    val delivered = trusted && env.isForMe(ctx.myDeviceId)
    val relay = trusted && shouldRelay(env, ctx)
    return IncomingResult(false, delivered, relay, trusted, false)
}

/** 排除来源 peer 后选择转发目标 */
fun selectRelayTargets(connectedPeers: List<String>, excludePeerId: String? = null): List<String> =
    connectedPeers.filter { it != excludePeerId }

/** 便捷工厂 */
fun makeRelayContext(
    myDeviceId: String,
    batteryLevel: Int,
    relayEnabled: Boolean,
    networkPoor: Boolean = false,
    dedup: DedupStore = DedupStore(),
): RelayContext = RelayContext(myDeviceId, batteryLevel, relayEnabled, networkPoor, dedup)
