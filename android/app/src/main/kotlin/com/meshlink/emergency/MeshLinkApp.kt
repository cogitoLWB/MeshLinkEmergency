package com.meshlink.emergency

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.meshlink.emergency.core.storage.MeshDatabase
import com.meshlink.emergency.engine.MeshEngine
import com.meshlink.emergency.transport.BleMeshTransport
import com.meshlink.emergency.transport.MultiTransport
import com.meshlink.emergency.transport.NearbyConnectionsTransport

/**
 * 应用入口。持有全局 MeshEngine 单例（简易 DI）。
 */
class MeshLinkApp : Application() {

    lateinit var database: MeshDatabase
        private set

    val engine: MeshEngine by lazy {
        MeshEngine(
            context = this,
            // 双链路：Nearby Connections（Wi-Fi Direct 高速）+ BLE 多连接（冗余保底）
            transport = MultiTransport(
                primary = NearbyConnectionsTransport(this),
                fallback = BleMeshTransport(this),
            ),
            db = database,
            batteryLevel = 100,
        )
    }

    override fun onCreate() {
        super.onCreate()
        database = MeshDatabase.get(this)
        createNotificationChannel()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                FG_CHANNEL_ID,
                getString(R.string.fg_service_channel),
                NotificationManager.IMPORTANCE_LOW,
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    companion object {
        const val FG_CHANNEL_ID = "meshlink_fg_service"
    }
}
