package com.meshlink.emergency.transport.web

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

/**
 * Web Portal 前台服务
 *
 * 整合三层，对外提供“开热点 → DNS 改写 → Web UI”一站式局域网接入：
 *   1. HotspotManager：开启 LocalOnlyHotspot
 *   2. DnsRewriteServer：把 mesh.cn 改写到网关 IP
 *   3. LocalWebServer：提供 Web UI + WebSocket 桥接 MeshEngine
 *
 * 启动后，其他设备连上热点即可在浏览器输入 mesh.cn 打开 Web UI。
 */
class WebPortalService : Service() {

    private var hotspot: HotspotManager? = null
    private var dns: DnsRewriteServer? = null
    private var webServer: LocalWebServer? = null

    @Volatile private var accessUrl: String = "http://mesh.cn"

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        when (action) {
            ACTION_START -> startPortal()
            ACTION_STOP -> { stopPortal(); stopSelf() }
        }
        return START_STICKY
    }

    private fun startPortal() {
        startForeground(NOTIF_ID, buildNotification("正在启动热点…"))

        val app = applicationContext as? com.meshlink.emergency.MeshLinkApp
        val engine = app?.engine
        if (engine == null) {
            updateNotification("引擎未初始化")
            return
        }

        // Web 服务先起来（无论热点是否成功，局域网内已连设备都能访问）
        val server = LocalWebServer(this, engine)
        val ok = server.startServer()
        webServer = server
        if (!ok) {
            updateNotification("Web 服务启动失败（端口被占用？）")
            return
        }

        val hp = HotspotManager(this)
        hotspot = hp
        if (!hp.isSupported()) {
            // 降级：提示用户手动开热点，Web 服务仍可用
            accessUrl = "http://${hp.detectGatewayIp()}:8080"
            updateNotification("热点不支持自动开启，请手动开热点后访问 $accessUrl")
            return
        }
        hp.start(object : HotspotManager.Callback {
            override fun onStarted(info: HotspotManager.HotspotInfo) {
                accessUrl = "http://mesh.cn"
                // 启动 DNS 改写（53 端口可能失败，失败则提示用 IP 访问）
                val dnsOk = startDns(info.gatewayIp)
                val tip = buildString {
                    append("热点: ${info.ssid}")
                    if (!info.passphrase.isNullOrEmpty()) append("\n密码: ${info.passphrase}")
                    append("\n访问: $accessUrl")
                    if (!dnsOk) append("\n(DNS 改写未生效，请用 http://${info.gatewayIp}:8080)")
                }
                updateNotification(tip)
            }
            override fun onFailed(reason: String) {
                accessUrl = "http://${hp.detectGatewayIp()}:8080"
                updateNotification("热点启动失败: $reason\n请手动开热点后访问 $accessUrl")
            }
            override fun onStopped() {
                updateNotification("热点已关闭")
            }
        })
    }

    private fun startDns(gatewayIp: String): Boolean {
        val d = DnsRewriteServer(gatewayIp)
        val ok = d.start()
        dns = d
        return ok
    }

    private fun stopPortal() {
        runCatching { hotspot?.stop() }
        runCatching { dns?.stop() }
        runCatching { webServer?.stopServer() }
        hotspot = null
        dns = null
        webServer = null
    }

    override fun onDestroy() {
        stopPortal()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /* ---------- 通知 ---------- */

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(NotificationChannel(
                    CHANNEL_ID, "MeshLink Web 门户", NotificationManager.IMPORTANCE_LOW,
                ))
            }
        }
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("MeshLink Web 门户")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .build()

    private fun updateNotification(text: String) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIF_ID, buildNotification(text))
    }

    companion object {
        private const val CHANNEL_ID = "meshlink_web_portal"
        private const val NOTIF_ID = 4321
        const val ACTION_START = "com.meshlink.emergency.WEB_PORTAL_START"
        const val ACTION_STOP = "com.meshlink.emergency.WEB_PORTAL_STOP"

        fun start(ctx: Context) {
            val intent = Intent(ctx, WebPortalService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ctx.startForegroundService(intent)
            } else {
                ctx.startService(intent)
            }
        }

        fun stop(ctx: Context) {
            val intent = Intent(ctx, WebPortalService::class.java).apply { action = ACTION_STOP }
            ctx.startService(intent)
        }
    }
}
