package com.meshlink.emergency.transport

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.ParcelUuid
import com.meshlink.emergency.core.models.DeviceAdvertisement
import com.meshlink.emergency.core.models.PeerInfo
import com.meshlink.emergency.core.protocol.ConnectionType
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * BLE Mesh 传输层
 *
 * 作为 Nearby Connections（Wi-Fi Direct 高速链路）的备用链路。
 * 利用 BLE GATT 可同时维护多个连接的特性，构成多连接 Mesh 骨干网。
 *
 * 设计：
 * - GATT Server：被多个 Client 同时连接，接收对端发来的消息
 * - GATT Client：主动连接对端 Server，向其发送消息
 * - 每台设备既当 Server 又当 Client，实现双向通信
 *
 * 带宽较低（~250Kbps），适合 SOS 文字、安全状态、位置等小消息；
 * 语音等大消息仍走 Nearby Connections 主链路。
 *
 * 多连接容量：单设备可同时 4~7 个 GATT 连接（硬件相关）。
 */
class BleMeshTransport(private val context: Context) : MeshTransport {

    companion object {
        // Mesh 服务与特征 UUID（自定义）
        val MESH_SERVICE_UUID: UUID = UUID.fromString("a1b2c3d4-0000-1000-8000-00805f9b34fb")
        val MESH_WRITE_UUID: UUID = UUID.fromString("a1b2c3d4-0001-1000-8000-00805f9b34fb")

        // 广告 Service UUID（用于被发现）
        val ADVERTISE_UUID: ParcelUuid = ParcelUuid(MESH_SERVICE_UUID)
    }

    private val bluetoothManager: BluetoothManager? =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = bluetoothManager?.adapter

    // GATT Server（接收侧，可被多 Client 连接）
    private var gattServer: BluetoothGattServer? = null
    private val serverConnectedDevices = ConcurrentHashMap<String, BluetoothDevice>()

    // GATT Client（发送侧，主动连接对端）
    private val gattClients = ConcurrentHashMap<String, BluetoothGatt>() // deviceAddress -> gatt
    private val writeCharacteristics = ConcurrentHashMap<String, BluetoothGattCharacteristic>() // address -> char

    // 扫描与回调
    private var scanning = false
    private var advertising = false
    private var onFoundCb: ((PeerInfo) -> Unit)? = null
    private var onLostCb: ((String) -> Unit)? = null
    private var onReceiveCb: ((fromPeerId: String, raw: String) -> Unit)? = null

    // 本机广告信息
    @Volatile private var myEphemeralId: String = ""
    @Volatile private var myDeviceName: String = "MeshLink"

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val addr = device.address
            // 解析广告数据中的 ephemeralId（简化：用 address 作为 peerId）
            val peerId = addr
            val peer = PeerInfo(
                peerId = peerId,
                ephemeralId = addr,
                displayName = device.name ?: "BLE-${addr.takeLast(4)}",
                connectionType = ConnectionType.ble,
                signalStrength = result.rssi,
                lastSeenAt = System.currentTimeMillis(),
            )
            onFoundCb?.invoke(peer)
            // 主动连接对端 GATT Server
            connectToServer(device)
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {}

    /* ---------- 广播（GATT Server） ---------- */

    @Synchronized
    override fun startAdvertising(ad: DeviceAdvertisement) {
        if (advertising) return
        myEphemeralId = ad.deviceEphemeralId
        myDeviceName = "MeshLink"
        startGattServer()
        startBleAdvertising()
        advertising = true
    }

    private fun startGattServer() {
        val bm = bluetoothManager ?: return
        val server = runCatching { bm.openGattServer(context, gattServerCallback) }.getOrNull() ?: return
        gattServer = server
        // 添加 Mesh Service + Write Characteristic
        val writeChar = BluetoothGattCharacteristic(
            MESH_WRITE_UUID,
            BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_WRITE,
        )
        val service = android.bluetooth.BluetoothGattService(
            MESH_SERVICE_UUID, android.bluetooth.BluetoothGattService.SERVICE_TYPE_PRIMARY,
        )
        service.addCharacteristic(writeChar)
        server.addService(service)
    }

    private fun startBleAdvertising() {
        val advertiser = adapter?.bluetoothLeAdvertiser ?: return
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        val data = android.bluetooth.le.AdvertiseData.Builder()
            .setIncludeDeviceName(true)
            .addServiceUuid(ADVERTISE_UUID)
            .build()
        runCatching { advertiser.startAdvertising(settings, data, advertiseCallback) }
    }

    @Synchronized
    override fun stopAdvertising() {
        if (!advertising) return
        adapter?.bluetoothLeAdvertiser?.stopAdvertising(advertiseCallback)
        runCatching { gattServer?.close() }
        gattServer = null
        serverConnectedDevices.clear()
        advertising = false
    }

    /* ---------- 扫描（GATT Client） ---------- */

    @Synchronized
    override fun startScanning(
        onFound: (PeerInfo) -> Unit,
        onLost: (String) -> Unit,
    ) {
        if (scanning) return
        onFoundCb = onFound
        onLostCb = onLost
        val scanner = adapter?.bluetoothLeScanner ?: return
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()
        runCatching { scanner.startScan(emptyList(), settings, scanCallback) }
        scanning = true
    }

    @Synchronized
    override fun stopScanning() {
        if (!scanning) return
        adapter?.bluetoothLeScanner?.stopScan(scanCallback)
        scanning = false
    }

    /* ---------- GATT Client 连接 ---------- */

    @Synchronized
    private fun connectToServer(device: BluetoothDevice) {
        val addr = device.address
        if (gattClients.containsKey(addr)) return // 已连接
        val gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            device.connectGatt(context, false, clientCallback, BluetoothDevice.TRANSPORT_LE)
        } else {
            device.connectGatt(context, false, clientCallback)
        }
        gattClients[addr] = gatt
    }

    private val clientCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val addr = gatt.device.address
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                gatt.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                gattClients.remove(addr)
                writeCharacteristics.remove(addr)
                runCatching { gatt.close() }
                onLostCb?.invoke(addr)
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            val service = gatt.getService(MESH_SERVICE_UUID) ?: return
            val writeChar = service.getCharacteristic(MESH_WRITE_UUID) ?: return
            writeCharacteristics[gatt.device.address] = writeChar
        }
    }

    /* ---------- 发送 ---------- */

    @Synchronized
    override fun send(peerId: String, raw: String) {
        // peerId 在 BLE 层即 device address
        val char = writeCharacteristics[peerId] ?: return
        val gatt = gattClients[peerId] ?: return
        char.value = raw.toByteArray(Charsets.UTF_8)
        char.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        runCatching { gatt.writeCharacteristic(char) }
    }

    /* ---------- 接收（GATT Server 回调） ---------- */

    private val gattServerCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            val addr = device.address
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                serverConnectedDevices[addr] = device
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                serverConnectedDevices.remove(addr)
            }
        }

        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray,
        ) {
            // 收到对端发来的消息
            val raw = String(value, Charsets.UTF_8)
            val fromPeerId = device.address
            onReceiveCb?.invoke(fromPeerId, raw)
            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, android.bluetooth.BluetoothGatt.GATT_SUCCESS, 0, value)
            }
        }
    }

    /* ---------- 连接管理 ---------- */

    override fun connect(peerId: String) {
        // BLE 中扫描到即自动连接，此处空实现
    }

    override fun disconnect(peerId: String) {
        gattClients.remove(peerId)?.let {
            runCatching { it.disconnect() }
            runCatching { it.close() }
        }
        writeCharacteristics.remove(peerId)
    }

    override fun onReceive(cb: (fromPeerId: String, raw: String) -> Unit) {
        onReceiveCb = cb
    }
}
