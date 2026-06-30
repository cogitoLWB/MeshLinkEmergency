package com.meshlink.emergency.core.models

import kotlinx.serialization.Serializable

/** 语音附件元数据（文档 6.4 节） */
@Serializable
data class VoiceAttachment(
    val id: String,
    val messageId: String,
    val codec: String = "opus",
    val durationMs: Long,
    val sizeBytes: Long,
    val localPath: String? = null,
    val transcript: String? = null,
    val checksum: String? = null,
    val createdAt: Long,
)

/** 语音分片（文档 4.5.4 / 6.5 节） */
@Serializable
data class VoiceChunk(
    val id: String,
    val messageId: String,
    val chunkIndex: Int,
    val chunkCount: Int,
    val chunkSize: Int,
    /** base64 分片内容 */
    val payload: String,
    val checksum: String? = null,
    val received: Boolean = true,
    val createdAt: Long,
)

/** 语音录制结果（文档 8.6 节） */
data class VoiceRecordingResult(
    val filePath: String,
    val codec: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val transcript: String? = null,
)
