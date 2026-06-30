package com.meshlink.emergency.core.mesh

import com.meshlink.emergency.core.protocol.MessageEnvelope
import com.meshlink.emergency.core.protocol.Priority
import com.meshlink.emergency.core.protocol.weight
import java.util.PriorityQueue

/**
 * 优先级比较（文档 7.2 / 4.5.6 节）。
 * 优先级高者先；同优先级按 createdAt 升序（先到先发）。
 */
fun comparePriority(a: MessageEnvelope, b: MessageEnvelope): Int {
    val w = a.prio.weight - b.prio.weight
    if (w != 0) return w
    return (a.createdAt - b.createdAt).toInt()
}

/**
 * 优先级发送队列（基于 PriorityQueue）。
 */
class PrioritySendQueue {
    private val q = PriorityQueue<MessageEnvelope> { a, b -> comparePriority(a, b) }

    fun enqueue(env: MessageEnvelope) = q.add(env)
    fun dequeue(): MessageEnvelope? = q.poll()
    fun peek(): MessageEnvelope? = q.peek()
    val length: Int get() = q.size
    fun toList(): List<MessageEnvelope> = q.toList()
    fun clear() = q.clear()
}
