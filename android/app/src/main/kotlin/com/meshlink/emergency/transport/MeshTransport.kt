package com.meshlink.emergency.transport

import com.meshlink.emergency.core.models.DeviceAdvertisement
import com.meshlink.emergency.core.models.PeerInfo

/**
 * 链路传输层抽象（文档 8.4 节 MeshEngine 依赖）。
 *
 * 真实环境由 Nearby Connections / BLE / Multipeer 实现。
 * 测试环境可注入内存实现。
 */
interface MeshTransport {
    /** 开始广播本机广告 */
    fun startAdvertising(ad: DeviceAdvertisement)
    fun stopAdvertising()

    /** 开始扫描，发现/丢失设备回调 */
    fun startScanning(onFound: (PeerInfo) -> Unit, onLost: (String) -> Unit)
    fun stopScanning()

    /** 向指定 peer 发送已序列化 Envelope */
    fun send(peerId: String, raw: String)

    /** 注册入站回调 */
    fun onReceive(cb: (fromPeerId: String, raw: String) -> Unit)

    /** 主动连接某 peer */
    fun connect(peerId: String) {}

    /** 断开 */
    fun disconnect(peerId: String) {}
}
