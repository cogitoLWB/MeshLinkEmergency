package com.meshlink.emergency.core.storage

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/* 文档第 6 节核心数据模型 - 9 张表实体 */

@Entity(tableName = "device_identity")
data class DeviceIdentityEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "device_name") val deviceName: String?,
    @ColumnInfo(name = "long_term_public_key") val longTermPublicKey: String,
    @ColumnInfo(name = "long_term_private_key_encrypted") val longTermPrivateKeyEncrypted: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "peers")
data class PeerEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "ephemeral_id") val ephemeralId: String?,
    @ColumnInfo(name = "public_key") val publicKey: String?,
    @ColumnInfo(name = "display_name") val displayName: String?,
    @ColumnInfo(name = "last_seen_at") val lastSeenAt: Long?,
    @ColumnInfo(name = "connection_type") val connectionType: String?,
    @ColumnInfo(name = "signal_strength") val signalStrength: Int?,
    @ColumnInfo(name = "battery_level") val batteryLevel: Int?,
    @ColumnInfo(name = "capabilities") val capabilities: String?,
    @ColumnInfo(name = "trust_level") val trustLevel: String? = "unknown",
)

@Entity(
    tableName = "messages",
    indices = [
        Index("created_at"), Index("message_type"),
        Index("group_id"), Index("destination_id"),
    ],
)
data class MessageEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "source_id") val sourceId: String,
    @ColumnInfo(name = "destination_id") val destinationId: String?,
    @ColumnInfo(name = "group_id") val groupId: String?,
    @ColumnInfo(name = "message_type") val messageType: String,
    @ColumnInfo(name = "priority") val priority: String,
    @ColumnInfo(name = "payload_encrypted") val payloadEncrypted: String?,
    @ColumnInfo(name = "payload_plain") val payloadPlain: String?,
    @ColumnInfo(name = "signature") val signature: String?,
    @ColumnInfo(name = "ttl") val ttl: Int = 6,
    @ColumnInfo(name = "hop_count") val hopCount: Int = 0,
    @ColumnInfo(name = "status") val status: String = "pending",
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "received_at") val receivedAt: Long?,
    @ColumnInfo(name = "expires_at") val expiresAt: Long?,
)

@Entity(tableName = "voice_attachments")
data class VoiceAttachmentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "message_id") val messageId: String,
    @ColumnInfo(name = "codec") val codec: String = "opus",
    @ColumnInfo(name = "duration_ms") val durationMs: Long?,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long?,
    @ColumnInfo(name = "local_path") val localPath: String?,
    @ColumnInfo(name = "transcript") val transcript: String?,
    @ColumnInfo(name = "checksum") val checksum: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "voice_chunks", indices = [Index("message_id")])
data class VoiceChunkEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "message_id") val messageId: String,
    @ColumnInfo(name = "chunk_index") val chunkIndex: Int,
    @ColumnInfo(name = "chunk_count") val chunkCount: Int,
    @ColumnInfo(name = "payload_path") val payloadPath: String?,
    @ColumnInfo(name = "checksum") val checksum: String?,
    @ColumnInfo(name = "received") val received: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "seen_messages", indices = [Index("expires_at")])
data class SeenMessageEntity(
    @PrimaryKey @ColumnInfo(name = "message_id") val messageId: String,
    @ColumnInfo(name = "first_seen_at") val firstSeenAt: Long,
    @ColumnInfo(name = "source_id") val sourceId: String?,
    @ColumnInfo(name = "expires_at") val expiresAt: Long,
)

@Entity(tableName = "groups")
data class GroupEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "group_type") val groupType: String?,
    @ColumnInfo(name = "shared_key_encrypted") val sharedKeyEncrypted: String?,
    @ColumnInfo(name = "join_methods") val joinMethods: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "group_members", indices = [Index("group_id")])
data class GroupMemberEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "group_id") val groupId: String,
    @ColumnInfo(name = "member_public_key") val memberPublicKey: String,
    @ColumnInfo(name = "display_name") val displayName: String?,
    val role: String = "member",
    val trusted: Boolean = false,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "relay_logs")
data class RelayLogEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "message_id") val messageId: String,
    @ColumnInfo(name = "from_peer_id") val fromPeerId: String?,
    @ColumnInfo(name = "to_peer_id") val toPeerId: String?,
    @ColumnInfo(name = "relay_status") val relayStatus: String?,
    @ColumnInfo(name = "relay_at") val relayAt: Long,
)
