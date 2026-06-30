package com.meshlink.emergency.core.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface IdentityDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(row: DeviceIdentityEntity)

    @Query("SELECT * FROM device_identity WHERE id = :id")
    fun get(id: String): DeviceIdentityEntity?
}

@Dao
interface PeerDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(row: PeerEntity)

    @Query("SELECT * FROM peers ORDER BY last_seen_at DESC")
    fun list(): List<PeerEntity>

    @Query("DELETE FROM peers WHERE id = :id")
    fun delete(id: String)
}

@Dao
interface MessageDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(row: MessageEntity)

    @Query("SELECT * FROM messages WHERE id = :id")
    fun get(id: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE group_id = :groupId ORDER BY created_at ASC LIMIT :limit")
    fun listByGroup(groupId: String, limit: Int = 100): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE destination_id = 'broadcast' ORDER BY created_at ASC LIMIT :limit")
    fun listBroadcast(limit: Int = 100): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE destination_id = :me OR destination_id = 'broadcast' ORDER BY created_at ASC LIMIT :limit")
    fun listForMe(me: String, limit: Int = 200): List<MessageEntity>

    @Query("UPDATE messages SET status = :status WHERE id = :id")
    fun updateStatus(id: String, status: String)

    @Query("DELETE FROM messages WHERE expires_at < :now")
    fun purgeExpired(now: Long): Int
}

@Dao
interface VoiceDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAttachment(row: VoiceAttachmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertChunk(row: VoiceChunkEntity)

    @Query("SELECT * FROM voice_chunks WHERE message_id = :messageId ORDER BY chunk_index ASC")
    fun getChunks(messageId: String): List<VoiceChunkEntity>
}

@Dao
interface SeenMessageDao {
    @Query("SELECT expires_at FROM seen_messages WHERE message_id = :id")
    fun getExpires(id: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun add(row: SeenMessageEntity)

    @Query("DELETE FROM seen_messages WHERE message_id = :id")
    fun remove(id: String)

    @Query("DELETE FROM seen_messages WHERE expires_at < :now")
    fun purgeExpired(now: Long): Int

    fun has(id: String, now: Long = System.currentTimeMillis()): Boolean {
        val e = getExpires(id) ?: return false
        if (e < now) { remove(id); return false }
        return true
    }
}

@Dao
interface GroupDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(row: GroupEntity)

    @Query("SELECT * FROM groups WHERE id = :id")
    fun get(id: String): GroupEntity?

    @Query("SELECT * FROM groups ORDER BY updated_at DESC")
    fun list(): List<GroupEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun addMember(row: GroupMemberEntity)

    @Query("SELECT * FROM group_members WHERE group_id = :groupId")
    fun listMembers(groupId: String): List<GroupMemberEntity>
}

@Dao
interface RelayLogDao {
    @Insert
    fun insert(row: RelayLogEntity)
}
