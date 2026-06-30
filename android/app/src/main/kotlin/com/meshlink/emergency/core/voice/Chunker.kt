package com.meshlink.emergency.core.voice

import com.meshlink.emergency.core.models.VoiceChunk
import com.meshlink.emergency.core.protocol.VOICE_DEFAULT_CHUNK_BYTES
import org.bouncycastle.crypto.digests.SHA256Digest
import java.util.UUID

/** 分片结果 */
data class ChunkResult(
    val messageId: String,
    val chunks: List<VoiceChunk>,
    val chunkCount: Int,
    val totalSize: Int,
    val checksum: String, // 整体 sha256
)

/**
 * 语音分片（文档 4.5.4 节）。
 * @param audioBase64 完整音频 base64
 */
fun chunkVoice(
    audioBase64: String,
    messageId: String = UUID.randomUUID().toString(),
    chunkSize: Int = VOICE_DEFAULT_CHUNK_BYTES,
    createdAt: Long = System.currentTimeMillis(),
): ChunkResult {
    val bytes = android.util.Base64.decode(audioBase64, android.util.Base64.NO_WRAP)
    val total = bytes.size
    val count = maxOf(1, (total + chunkSize - 1) / chunkSize)
    val chunks = (0 until count).map { i ->
        val start = i * chunkSize
        val end = minOf(start + chunkSize, total)
        val slice = bytes.copyOfRange(start, end)
        VoiceChunk(
            id = UUID.randomUUID().toString(),
            messageId = messageId,
            chunkIndex = i,
            chunkCount = count,
            chunkSize = slice.size,
            payload = android.util.Base64.encodeToString(slice, android.util.Base64.NO_WRAP),
            checksum = sha256Hex(slice),
            received = true,
            createdAt = createdAt,
        )
    }
    return ChunkResult(messageId, chunks, count, total, sha256Hex(bytes))
}

/** 组装分片为完整 base64 音频 */
data class AssembleResult(val audioBase64: String, val complete: Boolean, val checksum: String, val missing: List<Int>)

fun assembleChunks(chunks: List<VoiceChunk>): AssembleResult {
    if (chunks.isEmpty()) return AssembleResult("", true, "", emptyList())
    val sorted = chunks.sortedBy { it.chunkIndex }
    val count = sorted.first().chunkCount
    val byIndex = sorted.associateBy { it.chunkIndex }
    val missing = (0 until count).filter { it !in byIndex }
    val parts = (0 until count).mapNotNull { byIndex[it] }
        .map { android.util.Base64.decode(it.payload, android.util.Base64.NO_WRAP) }
    val buf = parts.reduce { acc, b -> acc + b }
    return AssembleResult(
        audioBase64 = android.util.Base64.encodeToString(buf, android.util.Base64.NO_WRAP),
        complete = missing.isEmpty(),
        checksum = sha256Hex(buf),
        missing = missing,
    )
}

/** 校验单片 */
fun verifyChunk(chunk: VoiceChunk): Boolean {
    val cs = chunk.checksum ?: return true
    val bytes = android.util.Base64.decode(chunk.payload, android.util.Base64.NO_WRAP)
    return sha256Hex(bytes) == cs
}

private fun sha256Hex(bytes: ByteArray): String {
    val d = SHA256Digest(); val out = ByteArray(d.digestSize)
    d.update(bytes, 0, bytes.size); d.doFinal(out, 0)
    return out.joinToString("") { "%02x".format(it) }
}
