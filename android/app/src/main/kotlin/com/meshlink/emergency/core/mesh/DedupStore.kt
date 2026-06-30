package com.meshlink.emergency.core.mesh

import com.meshlink.emergency.core.protocol.DEDUP_GC_INTERVAL_MS
import com.meshlink.emergency.core.protocol.MessageType
import com.meshlink.emergency.core.protocol.ttlCacheMs
import java.util.concurrent.ConcurrentHashMap

/**
 * 消息去重缓存（文档 4.3 / 7.3 节 seen_message_ids）
 *
 * SOS 与普通消息缓存时长不同；过期条目按周期清理。
 */
class DedupStore(private val gcIntervalMs: Long = DEDUP_GC_INTERVAL_MS) {

    private data class Entry(
        val messageId: String,
        val firstSeenAt: Long,
        val sourceId: String?,
        val expiresAt: Long,
    )

    private val store = ConcurrentHashMap<String, Entry>()
    @Volatile private var lastGc = 0L

    /** 是否已见过 */
    fun has(messageId: String, now: Long = System.currentTimeMillis()): Boolean {
        maybeGc(now)
        val e = store[messageId] ?: return false
        if (e.expiresAt < now) {
            store.remove(messageId)
            return false
        }
        return true
    }

    /** 记录一条已见消息 */
    fun add(
        messageId: String,
        messageType: MessageType,
        sourceId: String? = null,
        now: Long = System.currentTimeMillis(),
    ) {
        val ttl = ttlCacheMs[messageType] ?: ttlCacheMs.getValue(MessageType.text)
        store[messageId] = Entry(messageId, now, sourceId, now + ttl)
    }

    /** 若未见则记录并返回 true；已见返回 false */
    fun markSeen(
        messageId: String,
        messageType: MessageType,
        sourceId: String? = null,
    ): Boolean {
        if (has(messageId)) return false
        add(messageId, messageType, sourceId)
        return true
    }

    fun size(): Int = store.size

    /** 清理过期条目 */
    fun cleanup(now: Long = System.currentTimeMillis()): Int {
        var removed = 0
        val it = store.entries.iterator()
        while (it.hasNext()) {
            if (it.next().value.expiresAt < now) {
                it.remove()
                removed++
            }
        }
        lastGc = now
        return removed
    }

    fun clear() = store.clear()

    private fun maybeGc(now: Long) {
        if (now - lastGc > gcIntervalMs) cleanup(now)
    }
}
