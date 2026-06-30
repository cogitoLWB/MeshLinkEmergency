package com.meshlink.emergency.transport.web

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi

/**
 * 热点管理器
 *
 * 启动 Wi-Fi 热点（LocalOnlyHotspot，不共享移动数据，仅局域网），
 * 供其他设备连入并访问本机 Web UI。
 *
 * 说明：
 * - LocalOnlyHotspot（API 26+）无需系统级授权，SSID/密码由系统生成，
 *   适合局域网通信场景。
 * - 部分设备/系统可能限制；失败时返回 null，由上层提示用户手动开热点。
 * - 网关 IP 通常为 192.168.43.1，但以 reservation 实际值为准。
 */
class HotspotManager(private val context: Context) {

    data class HotspotInfo(
        val ssid: String,
        val passphrase: String?,
        val gatewayIp: String,
    )

    interface Callback {
        fun onStarted(info: HotspotInfo)
        fun onFailed(reason: String)
        fun onStopped()
    }

    private var reservation: WifiManager.LocalOnlyHotspotReservation? = null
    private var callback: Callback? = null

    @RequiresApi(Build.VERSION_CODES.O)
    fun start(cb: Callback) {
        callback = cb
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        if (wm == null) {
            cb.onFailed("WifiManager 不可用")
            return
        }
        try {
            wm.startLocalOnlyHotspot(
                object : WifiManager.LocalOnlyHotspotCallback() {
                    override fun onStarted(r: WifiManager.LocalOnlyHotspotReservation) {
                        reservation = r
                        val softAp = r.softApConfiguration
                        val ssid = softAp.ssid ?: "MeshLink"
                        val pass = softAp.passphrase
                        val gw = detectGatewayIp()
                        cb.onStarted(HotspotInfo(ssid, pass, gw))
                    }

                    override fun onStopped() {
                        reservation = null
                        callback?.onStopped()
                    }

                    override fun onFailed(reason: Int) {
                        reservation = null
                        callback?.onFailed("热点启动失败 code=$reason")
                    }
                },
                Handler(Looper.getMainLooper()),
            )
        } catch (e: SecurityException) {
            cb.onFailed("缺少权限: ${e.message}")
        } catch (e: Exception) {
            cb.onFailed("异常: ${e.message}")
        }
    }

    fun stop() {
        runCatching { reservation?.close() }
        reservation = null
    }

    /**
     * 检测当前是否已开启热点（含用户手动开的系统热点）。
     * 用于“用户手动开热点”的降级场景：检测到热点网关即启动 Web 服务。
     */
    fun detectGatewayIp(): String {
        // LocalOnlyHotspot 默认网关为 192.168.43.1
        // 这里返回标准值；实际可通过 NetworkInterface 遍历 wlan 接口获取
        return try {
            val interfaces = java.net.NetworkInterface.getNetworkInterfaces()
            for (iface in interfaces) {
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.displayName ?: ""
                // 热点接口常见名：ap0, wlan1, softap0
                if (name.contains("ap", ignoreCase = true) ||
                    name.contains("softap", ignoreCase = true) ||
                    name == "wlan1"
                ) {
                    val addrs = iface.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val a = addrs.nextElement()
                        if (a is java.net.Inet4Address && !a.isLoopbackAddress) {
                            return a.hostAddress ?: "192.168.43.1"
                        }
                    }
                }
            }
            "192.168.43.1"
        } catch (e: Exception) {
            "192.168.43.1"
        }
    }

    /** 是否支持自动开热点 */
    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
}
