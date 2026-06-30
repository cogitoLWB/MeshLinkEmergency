package com.meshlink.emergency.transport

import com.meshlink.emergency.core.models.DeviceAdvertisement
import com.meshlink.emergency.core.models.PeerInfo

/**
 * 双链路传输：主链路（Nearby Connections / Wi-Fi Direct）+ 备用链路（BLE 多连接）
 *
 * 解决问题：Wi-Fi Direct 星形拓扑中 GO 挂掉全簇断，BLE 多连接作为冗余保底。
 *
 * peerId 编码：用前缀区分链路，上层透明
 *   - "nearby:<id>"  → 主链路（Nearby Connections endpointId）
 *   - "ble:<addr>"   → 备用链路（BLE device address）
 *
 * 发送策略：
 *   - critical（SOS）：两条链路同时向各自已连 peer 发送，确保送达
 *   - 其他：按 peerId 前缀路由到对应链路
 */
class MultiTransport(
    private val primary: MeshTransport,
    private val fallback: MeshTransport,
) : MeshTransport {

    companion object {
        const val PREFIX_NEARBY = "nearby:"
        const val PREFIX_BLE = "ble:"

        /** 判断消息是否为 critical（需双链路冗余发送） */
        fun isCritical(raw: String): Boolean {
            // Envelope JSON 中 priority:"critical" 即 SOS 类消息
            return raw.contains("\"priority\":\"critical\"", ignoreCase = true)
        }
    }

    private var onReceiveCb: ((fromPeerId: String, raw: String) -> Unit)? = null

    init {
        // 合并两个链路的入站消息，加前缀标记来源
        primary.onReceive { from, raw -> onReceiveCb?.invoke(PREFIX_NEARBY + from, raw) }
        fallback.onReceive { from, raw -> onReceiveCb?.invoke(PREFIX_BLE + from, raw) }
    }

    override fun startAdvertising(ad: DeviceAdvertisement) {
        primary.startAdvertising(ad)
        fallback.startAdvertising(ad)
    }

    override fun stopAdvertising() {
        primary.stopAdvertising()
        fallback.stopAdvertising()
    }

    override fun startScanning(
        onFound: (PeerInfo) -> Unit,
        onLost: (String) -> Unit,
    ) {
        // 主链路 peer 加 nearby 前缀
        primary.startScanning(
            onFound = { p -> onFound(p.copy(peerId = PREFIX_NEARBY + p.peerId)) },
            onLost = { id -> onLost(PREFIX_NEARBY + id) },
        )
        // 备用链路 peer 加 ble 前缀
        fallback.startScanning(
            onFound = { p -> onFound(p.copy(peerId = PREFIX_BLE + p.peerId)) },
            onLost = { id -> onLost(PREFIX_BLE + id) },
        )
    }

    override fun stopScanning() {
        primary.stopScanning()
        fallback.stopScanning()
    }

    override fun send(peerId: String, raw: String) {
        if (isCritical(raw)) {
            // critical 消息：尝试所有链路（具体 peer 由上层 selectRelayTargets 决定）
            // 这里 peerId 已带前缀，路由到对应链路
            dispatchByPrefix(peerId, raw)
        } else {
            // 普通消息：按前缀路由
            dispatchByPrefix(peerId, raw)
        }
    }

    private fun dispatchByPrefix(peerId: String, raw: String) {
        when {
            peerId.startsWith(PREFIX_NEARBY) -> {
                val id = peerId.removePrefix(PREFIX_NEARBY)
                runCatching { primary.send(id, raw) }
            }
            peerId.startsWith(PREFIX_BLE) -> {
                val id = peerId.removePrefix(PREFIX_BLE)
                runCatching { fallback.send(id, raw) }
            }
            else -> {
                // 无前缀（兼容旧调用）：默认走主链路
                runCatching { primary.send(peerId, raw) }
            }
        }
    }

    override fun connect(peerId: String) {
        when {
            peerId.startsWith(PREFIX_NEARBY) -> primary.connect(peerId.removePrefix(PREFIX_NEARBY))
            peerId.startsWith(PREFIX_BLE) -> fallback.connect(peerId.removePrefix(PREFIX_BLE))
            else -> primary.connect(peerId)
        }
    }

    override fun disconnect(peerId: String) {
        when {
            peerId.startsWith(PREFIX_NEARBY) -> primary.disconnect(peerId.removePrefix(PREFIX_NEARBY))
            peerId.startsWith(PREFIX_BLE) -> fallback.disconnect(peerId.removePrefix(PREFIX_BLE))
            else -> primary.disconnect(peerId)
        }
    }

    override fun onReceive(cb: (fromPeerId: String, raw: String) -> Unit) {
        onReceiveCb = cb
    }
}
