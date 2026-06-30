package com.meshlink.emergency.core.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * MeshLink 本地数据库（文档第 6 节，9 张表）。
 */
@Database(
    entities = [
        DeviceIdentityEntity::class,
        PeerEntity::class,
        MessageEntity::class,
        VoiceAttachmentEntity::class,
        VoiceChunkEntity::class,
        SeenMessageEntity::class,
        GroupEntity::class,
        GroupMemberEntity::class,
        RelayLogEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class MeshDatabase : RoomDatabase() {
    abstract fun identityDao(): IdentityDao
    abstract fun peerDao(): PeerDao
    abstract fun messageDao(): MessageDao
    abstract fun voiceDao(): VoiceDao
    abstract fun seenMessageDao(): SeenMessageDao
    abstract fun groupDao(): GroupDao
    abstract fun relayLogDao(): RelayLogDao

    companion object {
        @Volatile private var INSTANCE: MeshDatabase? = null

        fun get(context: Context): MeshDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MeshDatabase::class.java,
                    "meshlink.db",
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
    }
}
