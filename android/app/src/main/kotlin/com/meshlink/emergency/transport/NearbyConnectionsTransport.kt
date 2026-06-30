package com.meshlink.emergency.transport

import android.content.Context
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import com.meshlink.emergency.core.models.DeviceAdvertisement
import com.meshlink.emergency.core.models.PeerInfo
import com.meshlink.emergency.core.protocol.ConnectionType
import com.meshlink.emergency.core.protocol.MeshJson
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets

/**
 * 基于 Google Nearby Connections 的传输层（文档 4.1 / 4.2 / 12.4 节）。
 *
 * Nearby Connections 内部已封装 BLE + Wi-Fi Direct + 局域网 的发现与 P2P，
 * 适合作为 Android MVP 主链路。Strategy.P2P_CLUSTER 支持多跳 Mesh 拓扑。
 *
 * 本机 endpointId 即作为 peerId 使用；广告内容（DeviceAdvertisement）通过
 * serviceId 区分，并通过自定义 endpointInfo 携带。
 */
class NearbyConnectionsTransport(private val context: Context) : MeshTransport {

    private val connectionsClient by lazy { Nearby.getConnectionsClient(context) }

    /** 应用层服务标识，相同 serviceId 的设备才能互相发现 */
    private val serviceId = "com.meshlink.emergency.v1"

    private var onFoundCb: ((PeerInfo) -> Unit)? = null
    private var onLostCb: ((String) -> Unit)? = null
    private var onReceiveCb: ((String, String) -> Unit)? = null

    private val connectedEndpoints = mutableSetOf<String>()
    private var currentAd: DeviceAdvertisement? = null
    private var advertising = false
    private var discovering = false

    /** endpointId -> 广告信息（用于构造 PeerInfo） */
    private val endpointInfo = mutableMapOf<String, DeviceAdvertisement>()

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            // 应急场景：自动接受连接（文档 1.3 节"一键可用"）
            connectionsClient.acceptConnection(endpointId, payloadCallback)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.statusCode == ConnectionsStatusCodes.STATUS_OK) {
                connectedEndpoints.add(endpointId)
            } else {
                connectedEndpoints.remove(endpointId)
            }
        }

        override fun onDisconnected(endpointId: String) {
            connectedEndpoints.remove(endpointId)
            onLostCb?.invoke(endpointId)
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            if (payload.type == Payload.Type.BYTES) {
                val raw = payload.asBytes()?.toString(StandardCharsets.UTF_8) ?: return
                onReceiveCb?.invoke(endpointId, raw)
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            // 字节 payload 在 onPayloadReceived 即完成，无需处理
        }
    }

    private val discoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            // 解析对端广告（endpointInfo 中携带）
            val ad = parseEndpointInfo(info.endpointName) ?: currentAd ?: return
            endpointInfo[endpointId] = ad
            val peer = PeerInfo(
                peerId = endpointId,
                connectionType = ConnectionType.nearby,
                batteryLevel = ad.batteryLevel,
                capabilities = ad.capability,
                lastSeenAt = System.currentTimeMillis(),
                canRelay = ad.capability.any { it.name == "relay" },
            )
            onFoundCb?.invoke(peer)
            // 发现后主动发起连接
            connectionsClient.requestConnection(ad.deviceEphemeralId, endpointId, connectionLifecycleCallback)
        }

        override fun onEndpointLost(endpointId: String) {
            endpointInfo.remove(endpointId)
            onLostCb?.invoke(endpointId)
        }
    }

    override fun startAdvertising(ad: DeviceAdvertisement) {
        currentAd = ad
        val options = AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        connectionsClient.startAdvertising(
            ad.deviceEphemeralId, // endpointName 携带广告摘要
            serviceId,
            connectionLifecycleCallback,
            options,
        )
        advertising = true
    }

    override fun stopAdvertising() {
        if (!advertising) return
        connectionsClient.stopAdvertising()
        advertising = false
    }

    override fun startScanning(onFound: (PeerInfo) -> Unit, onLost: (String) -> Unit) {
        onFoundCb = onFound
        onLostCb = onLost
        val options = DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        connectionsClient.startDiscovery(serviceId, discoveryCallback, options)
        discovering = true
    }

    override fun stopScanning() {
        if (!discovering) return
        connectionsClient.stopDiscovery()
        discovering = false
    }

    override fun send(peerId: String, raw: String) {
        connectionsClient.sendPayload(peerId, Payload.fromBytes(raw.toByteArray(StandardCharsets.UTF_8)))
    }

    override fun onReceive(cb: (fromPeerId: String, raw: String) -> Unit) {
        onReceiveCb = cb
    }

    override fun connect(peerId: String) {
        // Nearby Connections 通过 requestConnection 建立连接，已在发现回调中处理
    }

    override fun disconnect(peerId: String) {
        connectionsClient.disconnectFromEndpoint(peerId)
        connectedEndpoints.remove(peerId)
    }

    fun connectedPeers(): List<String> = connectedEndpoints.toList()

    /** endpointName 携带 deviceEphemeralId，这里简单还原一个最小广告 */
    private fun parseEndpointInfo(name: String): DeviceAdvertisement? {
        return currentAd?.copy(deviceEphemeralId = name)
    }
}
