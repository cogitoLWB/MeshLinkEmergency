package com.meshlink.emergency.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.meshlink.emergency.MeshLinkApp
import com.meshlink.emergency.R
import com.meshlink.emergency.ui.MainActivity

/**
 * Mesh 前台服务（文档 5.1 / 10.2 节）。
 *
 * 保持后台扫描与中继能力，避免被系统杀死。
 * Android 14+ 需要前台服务类型（已在 manifest 声明 connectedDevice|dataSync）。
 */
class MeshForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, buildNotification())
        // 启动扫描（若尚未启动）
        val app = application as MeshLinkApp
        runCatching { app.engine.startScanning() }
        return START_STICKY
    }

    override fun onDestroy() {
        runCatching { (application as MeshLinkApp).engine.stopScanning() }
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, MeshLinkApp.FG_CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.fg_service_running))
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    companion object {
        const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, MeshForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MeshForegroundService::class.java))
        }
    }
}
