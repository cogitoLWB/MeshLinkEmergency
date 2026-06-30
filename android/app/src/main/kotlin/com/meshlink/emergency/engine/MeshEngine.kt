package com.meshlink.emergency.engine

import android.content.Context
import com.meshlink.emergency.core.identity.KeyPair
import com.meshlink.emergency.core.identity.buildAdvertisement
import com.meshlink.emergency.core.identity.generateKeyPair
import com.meshlink.emergency.core.identity.rotateEphemeralIdentity
import com.meshlink.emergency.core.identity.sign
import com.meshlink.emergency.core.identity.toBase64
import com.meshlink.emergency.core.identity.verify
import com.meshlink.emergency.core.mesh.DedupStore
import com.meshlink.emergency.core.mesh.handleIncomingMessage
import com.meshlink.emergency.core.mesh.makeRelayContext
import com.meshlink.emergency.core.mesh.selectRelayTargets
import com.meshlink.emergency.core.models.DeviceAdvertisement
import com.meshlink.emergency.core.models.EphemeralIdentity
import com.meshlink.emergency.core.models.PeerInfo
import com.meshlink.emergency.core.protocol.BATTERY_RELAY_HIGH
import com.meshlink.emergency.core.protocol.BATTERY_RELAY_LOW
import com.meshlink.emergency.core.protocol.BATTERY_RELAY_MID
import com.meshlink.emergency.core.protocol.CreateMessageInput
import com.meshlink.emergency.core.protocol.DeviceCapability
import com.meshlink.emergency.core.protocol.MessageEnvelope
import com.meshlink.emergency.core.protocol.MessageType
import com.meshlink.emergency.core.protocol.MeshJson
import com.meshlink.emergency.core.protocol.Priority
import com.meshlink.emergency.core.protocol.SendStatus
import com.meshlink.emergency.core.protocol.SendMessageResult
import com.meshlink.emergency.core.protocol.buildEnvelope
import com.meshlink.emergency.core.protocol.defaultPriorityFor
import com.meshlink.emergency.core.protocol.forRelay
import com.meshlink.emergency.core.protocol.serialize
import com.meshlink.emergency.core.protocol.signingInput
import com.meshlink.emergency.core.storage.MeshDatabase
import com.meshlink.emergency.core.storage.MessageEntity
import com.meshlink.emergency.core.storage.PeerEntity
import com.meshlink.emergency.core.storage.RelayLogEntity
import com.meshlink.emergency.transport.MeshTransport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * MeshEngine - 通信引擎（文档 8.4 节 MeshEngine 接口）。
 *
 * 整合：身份/加密、传输、去重、路由、本地存储。
 * 平台无关核心逻辑 + 通过 MeshTransport 注入真实链路（Nearby Connections）。
 */
class MeshEngine(
    val context: Context,
    val transport: MeshTransport,
    val db: MeshDatabase,
    deviceName: String? = null,
    relayEnabled: Boolean = true,
    batteryLevel: Int = 100,
    capabilities: List<DeviceCapability> = listOf(
        DeviceCapability.ble, DeviceCapability.wifi, DeviceCapability.relay,
        DeviceCapability.voice, DeviceCapability.nfc, DeviceCapability.location,
    ),
    keyPair: KeyPair = generateKeyPair(),
) {
    val deviceId: String = UUID.randomUUID().toString()
    val publicKeyB64: String = keyPair.publicKey.toBase64()
    private val secretKey: ByteArray = keyPair.secretKey
    private val keyPairField: KeyPair = keyPair

    private val dedup = DedupStore()
    private val trustedPublicKeys = mutableMapOf<String, String>()

    @Volatile private var ephemeral: EphemeralIdentity = rotateEphemeralIdentity(keyPair.publicKey)
    @Volatile private var advertisement: DeviceAdvertisement? = null
    @Volatile private var scanning = false
    @Volatile private var advertising = false
    @Volatile private var relayEnabled = relayEnabled
    @Volatile private var batteryLevel = batteryLevel
    @Volatile private var networkPoor = false
    private val capabilitiesList = capabilities

    private val connectedPeers = mutableSetOf<String>()
    private val peers = mutableMapOf<String, PeerInfo>()

    /** 待重发的 critical 消息（连接断开时入队，重连后自动 flush） */
    private val pendingCritical = mutableListOf<MessageEnvelope>()
    /** peer 最近活跃时间（用于断线检测） */
    private val peerLastSeen = mutableMapOf<String, Long>()

    private val messageHandlers = mutableSetOf<(MessageEnvelope) -> Unit>()
    private val peerFoundHandlers = mutableSetOf<(PeerInfo) -> Unit>()
    private val peerLostHandlers = mutableSetOf<(String) -> Unit>()

    /** 引擎状态（UI 可观察） */
    data class EngineStatus(
        val scanning: Boolean,
        val advertising: Boolean,
        val connectedCount: Int,
        val peerCount: Int,
        val batteryLevel: Int,
        val canRelay: Boolean,
        val relayEnabled: Boolean,
        val powerMode: String,
    )

    private val _status = MutableStateFlow(snapshotStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    private val _messages = MutableStateFlow<List<MessageEnvelope>>(emptyList())
    val recentMessages: StateFlow<List<MessageEnvelope>> = _messages.asStateFlow()

    private val _peers = MutableStateFlow<List<PeerInfo>>(emptyList())
    val peerList: StateFlow<List<PeerInfo>> = _peers.asStateFlow()

    init {
        transport.onReceive { from, raw -> handleRawIncoming(from, raw) }
    }

    /* ---------- 扫描与广播 ---------- */

    @Synchronized
    fun startScanning() {
        if (scanning) return
        refreshAdvertisement()
        advertisement?.let { transport.startAdvertising(it); advertising = true }
        transport.startScanning(
            onFound = { p -> handlePeerDiscovered(p) },
            onLost = { id -> handlePeerLost(id) },
        )
        scanning = true
        pushStatus()
    }

    @Synchronized
    fun stopScanning() {
        if (!scanning) return
        transport.stopScanning()
        if (advertising) { transport.stopAdvertising(); advertising = false }
        scanning = false
        pushStatus()
    }

    /** 轮换临时身份（文档 4.1 节） */
    @Synchronized
    fun rotateIdentity() {
        ephemeral = rotateEphemeralIdentity(keyPairField.publicKey)
        if (advertising) { refreshAdvertisement(); advertisement?.let { transport.startAdvertising(it) } }
    }

    private fun refreshAdvertisement() {
        advertisement = buildAdvertisement(ephemeral, batteryLevel, capabilitiesList)
    }

    /* ---------- 连接 ---------- */

    fun connect(peerId: String) { connectedPeers.add(peerId); pushStatus() }
    fun disconnect(peerId: String) { connectedPeers.remove(peerId); transport.disconnect(peerId); pushStatus() }

    /* ---------- 发送 ---------- */

    fun sendMessage(input: CreateMessageInput): SendMessageResult {
        val env = createEnvelope(input)
        return dispatchEnvelope(env, null)
    }

    fun createEnvelope(input: CreateMessageInput): MessageEnvelope {
        val payloadJson = buildPayloadJson(input)
        val env = buildEnvelope(
            sourceId = deviceId,
            messageType = input.type,
            payloadJson = payloadJson,
            destinationId = input.destinationId ?: "broadcast",
            groupId = input.groupId,
            priority = input.priority ?: defaultPriorityFor(input.type),
        )
        val sig = sign(env.signingInput(), secretKey)
        return env.copy(signature = sig)
    }

    /** 验证签名（公开，便于测试） */
    fun verifySignature(env: MessageEnvelope, pubB64: String): Boolean {
        val sig = env.signature ?: return true
        return verify(env.signingInput(), sig, pubB64)
    }

    private fun dispatchEnvelope(env: MessageEnvelope, excludePeer: String?): SendMessageResult {
        dedup.add(env.messageId, env.type, deviceId)
        db.messageDao().insert(env.toEntity("sent"))
        val targets = selectRelayTargets(connectedPeers.toList(), excludePeer)
        if (targets.isEmpty()) {
            // SOS/critical 无可用 peer 时入队，等重连后自动重发
            if (env.prio == Priority.critical) {
                pendingCritical.add(env)
            }
            pushStatus()
            return SendMessageResult(env.messageId, SendStatus.queued, emptyList())
        }
        val raw = env.serialize()
        var sent = 0
        for (p in targets) {
            runCatching { transport.send(p, raw); sent++ }
        }
        val st = when {
            sent == targets.size -> SendStatus.sent
            sent > 0 -> SendStatus.partially_sent
            else -> SendStatus.failed
        }
        pushStatus()
        return SendMessageResult(env.messageId, st, targets.take(sent))
    }

    /* ---------- 入站 ---------- */

    @Synchronized
    private fun handleRawIncoming(fromPeerId: String, raw: String) {
        markPeerSeen(fromPeerId)
        val env = runCatching { com.meshlink.emergency.core.protocol.deserializeEnvelope(raw) }.getOrNull() ?: return
        if (env.version != "1.0") return

        val ctx = makeRelayContext(deviceId, batteryLevel, relayEnabled, networkPoor, dedup)
        val result = handleIncomingMessage(env, fromPeerId, ctx) { verifyEnvelope(it) }

        if (result.duplicate || result.expired) return

        db.relayLogDao().insert(RelayLogEntity(
            id = UUID.randomUUID().toString(),
            messageId = env.messageId,
            fromPeerId = fromPeerId,
            toPeerId = null,
            relayStatus = if (result.shouldRelay) "will_relay" else "no_relay",
            relayAt = System.currentTimeMillis(),
        ))

        if (result.delivered) {
            db.messageDao().insert(env.toEntity("received", System.currentTimeMillis()))
            _messages.value = (_messages.value + env).takeLast(200)
            messageHandlers.forEach { runCatching { it(env) } }
        }
        if (result.shouldRelay) {
            dispatchEnvelope(env.forRelay(), fromPeerId)
        }
    }

    private fun verifyEnvelope(env: MessageEnvelope): Boolean {
        val sig = env.signature ?: return true // 匿名广播
        if (env.sourceId == deviceId) return true
        val pub = trustedPublicKeys[env.sourceId] ?: return false
        return verify(env.signingInput(), sig, pub)
    }

    /* ---------- peer 发现 ---------- */

    private fun handlePeerDiscovered(peer: PeerInfo) {
        peers[peer.peerId] = peer
        peerLastSeen[peer.peerId] = System.currentTimeMillis()
        db.peerDao().upsert(peer.toEntity())
        val wasEmpty = connectedPeers.isEmpty()
        connectedPeers.add(peer.peerId)
        _peers.value = peers.values.toList()
        peerFoundHandlers.forEach { runCatching { it(peer) } }
        // 新连接建立后，重发待发的 critical 消息
        if (wasEmpty) flushPendingCritical()
        pushStatus()
    }

    private fun handlePeerLost(peerId: String) {
        peers.remove(peerId)
        connectedPeers.remove(peerId)
        _peers.value = peers.values.toList()
        peerLostHandlers.forEach { runCatching { it(peerId) } }
        pushStatus()
    }

    /* ---------- 信任 ---------- */

    fun trustPublicKey(deviceId: String, pubB64: String) { trustedPublicKeys[deviceId] = pubB64 }

    /* ---------- 状态 ---------- */

    private fun snapshotStatus() = EngineStatus(
        scanning = scanning,
        advertising = advertising,
        connectedCount = connectedPeers.size,
        peerCount = peers.size,
        batteryLevel = batteryLevel,
        canRelay = canRelayNow(),
        relayEnabled = relayEnabled,
        powerMode = powerMode(),
    )

    private fun pushStatus() { _status.value = snapshotStatus() }

    fun canRelayNow(): Boolean = relayEnabled && batteryLevel >= BATTERY_RELAY_MID

    /** 文档 4.11 节省电模式 */
    fun powerMode(): String = when {
        batteryLevel >= BATTERY_RELAY_HIGH && relayEnabled -> "relay"
        batteryLevel < BATTERY_RELAY_LOW -> "extreme"
        batteryLevel < BATTERY_RELAY_MID -> "low_battery"
        relayEnabled -> "standard"
        else -> "saving"
    }

    fun setBatteryLevel(level: Int) { batteryLevel = level.coerceIn(0, 100); pushStatus() }
    fun setRelayEnabled(enabled: Boolean) { relayEnabled = enabled; pushStatus() }
    fun setNetworkPoor(poor: Boolean) { networkPoor = poor }

    fun listPeers(): List<PeerInfo> = peers.values.toList()
    fun listConnectedPeers(): List<String> = connectedPeers.toList()

    /* ---------- 回调 ---------- */

    fun onMessage(cb: (MessageEnvelope) -> Unit) { messageHandlers.add(cb) }
    fun onPeerFound(cb: (PeerInfo) -> Unit) { peerFoundHandlers.add(cb) }
    fun onPeerLost(cb: (peerId: String) -> Unit) { peerLostHandlers.add(cb) }

    /* ---------- SOS 自动重发 ---------- */

    /** 重发所有待发的 critical 消息（连接恢复后调用） */
    @Synchronized
    fun flushPendingCritical() {
        if (pendingCritical.isEmpty()) return
        val toSend = pendingCritical.toList()
        pendingCritical.clear()
        for (env in toSend) {
            dispatchEnvelope(env, null)
        }
    }

    /* ---------- 心跳检测 ---------- */

    /** 更新 peer 活跃时间（收到该 peer 任何消息时调用） */
    fun markPeerSeen(peerId: String) {
        peerLastSeen[peerId] = System.currentTimeMillis()
    }

    /** 检查并清理超时未活跃的 peer（默认 90s 无活动视为断线） */
    @Synchronized
    fun checkPeerTimeout(timeoutMs: Long = 90_000L) {
        val now = System.currentTimeMillis()
        val expired = peerLastSeen.filter { now - it.value > timeoutMs }.keys
        for (id in expired) {
            handlePeerLost(id)
            peerLastSeen.remove(id)
        }
    }

    @Synchronized
    fun close() {
        stopScanning()
    }
}

/* ---------- payload 构造 ---------- */

private fun buildPayloadJson(input: CreateMessageInput): String {
    val now = System.currentTimeMillis()
    val map = linkedMapOf<String, kotlinx.serialization.json.JsonElement>()
    map["type"] = kotlinx.serialization.json.JsonPrimitive(input.type.name)
    when (input.type) {
        MessageType.text -> {
            map["content"] = kotlinx.serialization.json.JsonPrimitive(input.content ?: "")
            input.transcript?.let { map["senderName"] = kotlinx.serialization.json.JsonPrimitive(it) }
            map["timestamp"] = kotlinx.serialization.json.JsonPrimitive(now)
        }
        MessageType.voice -> {
            map["audioCodec"] = kotlinx.serialization.json.JsonPrimitive("opus")
            map["durationMs"] = kotlinx.serialization.json.JsonPrimitive(input.durationMs ?: 0L)
            map["sizeBytes"] = kotlinx.serialization.json.JsonPrimitive(input.sizeBytes ?: 0L)
            map["audioPayload"] = kotlinx.serialization.json.JsonPrimitive(input.audioPayload ?: "")
            input.transcript?.let { map["transcript"] = kotlinx.serialization.json.JsonPrimitive(it) }
            map["timestamp"] = kotlinx.serialization.json.JsonPrimitive(now)
        }
        MessageType.sos -> {
            map["sosType"] = kotlinx.serialization.json.JsonPrimitive(input.sosType?.name ?: "other")
            map["content"] = kotlinx.serialization.json.JsonPrimitive(input.content ?: "")
            input.batteryLevel?.let { map["batteryLevel"] = kotlinx.serialization.json.JsonPrimitive(it) }
            map["timestamp"] = kotlinx.serialization.json.JsonPrimitive(now)
        }
        MessageType.sos_voice -> {
            map["sosType"] = kotlinx.serialization.json.JsonPrimitive(input.sosType?.name ?: "other")
            map["audioCodec"] = kotlinx.serialization.json.JsonPrimitive("opus")
            map["durationMs"] = kotlinx.serialization.json.JsonPrimitive(input.durationMs ?: 0L)
            map["sizeBytes"] = kotlinx.serialization.json.JsonPrimitive(input.sizeBytes ?: 0L)
            map["audioPayload"] = kotlinx.serialization.json.JsonPrimitive(input.audioPayload ?: "")
            input.batteryLevel?.let { map["batteryLevel"] = kotlinx.serialization.json.JsonPrimitive(it) }
            map["timestamp"] = kotlinx.serialization.json.JsonPrimitive(now)
        }
        MessageType.safe -> {
            map["content"] = kotlinx.serialization.json.JsonPrimitive(input.content ?: "我安全")
            map["locationSharing"] = kotlinx.serialization.json.JsonPrimitive(input.locationSharing?.name ?: "approximate")
            input.batteryLevel?.let { map["batteryLevel"] = kotlinx.serialization.json.JsonPrimitive(it) }
            map["timestamp"] = kotlinx.serialization.json.JsonPrimitive(now)
        }
        MessageType.location -> {
            map["sharingMode"] = kotlinx.serialization.json.JsonPrimitive(input.locationSharing?.name ?: "approximate")
            map["lat"] = kotlinx.serialization.json.JsonPrimitive(input.location?.lat ?: 0.0)
            map["lng"] = kotlinx.serialization.json.JsonPrimitive(input.location?.lng ?: 0.0)
            input.location?.accuracy?.let { map["accuracy"] = kotlinx.serialization.json.JsonPrimitive(it) }
            input.location?.source?.let { map["source"] = kotlinx.serialization.json.JsonPrimitive(it) }
            map["timestamp"] = kotlinx.serialization.json.JsonPrimitive(now)
        }
        else -> {
            map["content"] = kotlinx.serialization.json.JsonPrimitive(input.content ?: "")
            map["timestamp"] = kotlinx.serialization.json.JsonPrimitive(now)
        }
    }
    val obj = kotlinx.serialization.json.JsonObject(map)
    return MeshJson.encodeToString(kotlinx.serialization.json.JsonElement.serializer(), obj)
}

/* ---------- Entity 转换 ---------- */

private fun MessageEnvelope.toEntity(status: String, receivedAt: Long? = null): MessageEntity = MessageEntity(
    id = messageId,
    sourceId = sourceId,
    destinationId = destinationId,
    groupId = groupId,
    messageType = messageType,
    priority = priority,
    payloadEncrypted = null,
    payloadPlain = payload,
    signature = signature,
    ttl = ttl,
    hopCount = hopCount,
    status = status,
    createdAt = createdAt,
    receivedAt = receivedAt,
    expiresAt = expiresAt,
)

private fun PeerInfo.toEntity(): PeerEntity = PeerEntity(
    id = peerId,
    ephemeralId = ephemeralId,
    publicKey = null,
    displayName = displayName,
    lastSeenAt = lastSeenAt,
    connectionType = connectionType.name,
    signalStrength = signalStrength,
    batteryLevel = batteryLevel,
    capabilities = capabilities.joinToString(",") { it.name },
    trustLevel = trustLevel.name,
)
