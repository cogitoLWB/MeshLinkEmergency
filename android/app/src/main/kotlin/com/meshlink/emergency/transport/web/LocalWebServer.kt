package com.meshlink.emergency.transport.web

import android.content.Context
import com.meshlink.emergency.core.protocol.CreateMessageInput
import com.meshlink.emergency.core.protocol.MessageEnvelope
import com.meshlink.emergency.core.protocol.MessageType
import com.meshlink.emergency.core.protocol.MeshJson
import com.meshlink.emergency.core.protocol.Priority
import com.meshlink.emergency.core.protocol.SosType
import com.meshlink.emergency.engine.MeshEngine
import fi.iki.elonen.NanoHTTPD
import fi.iki.elonen.NanoWSD
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.InputStream

/**
 * 局域网 Web 服务器
 *
 * - HTTP：从 assets/web 提供单页应用静态资源（index.html 等）
 * - WebSocket：/ws 端点双向通信，桥接到 MeshEngine
 *
 * 用户连上热点后访问 http://mesh.cn（经 DNS 改写）或 http://网关IP:端口
 * 即可打开 Web UI，与 Mesh 网络交互。
 *
 * Web <-> Engine 协议（JSON over WebSocket）：
 *   客户端发送：
 *     {"action":"send","type":"text","content":"hi","groupId":"..."}
 *     {"action":"sos","sosType":"medical","content":"有人受伤"}
 *     {"action":"safe"}
 *     {"action":"list"}
 *   服务端推送：
 *     {"event":"message","data":{envelope}}
 *     {"event":"peers","data":[...]}
 *     {"event":"status","data":{...}}
 *     {"event":"hello","deviceId":"...","publicKey":"..."}
 */
class LocalWebServer(
    private val context: Context,
    private val engine: MeshEngine,
    port: Int = 8080,
) : NanoWSD("0.0.0.0", port) {

    @Volatile private var started = false

    fun startServer(): Boolean {
        if (started) return true
        return try {
            start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
            started = true
            // 引擎消息 → 推送给所有 WebSocket 客户端
            engine.onMessage { env -> broadcastMessage(env) }
            true
        } catch (e: Exception) {
            false
        }
    }

    fun stopServer() {
        if (!started) return
        stop()
        started = false
    }

    /** HTTP 静态资源 */
    override fun serveHttp(session: NanoHTTPD.IHTTPSession): NanoHTTPD.Response {
        val uri = session.uri.trimStart('/').ifEmpty { "index.html" }
        val path = if (uri.startsWith("web/")) uri else "web/$uri"
        val mime = mimeFor(uri)
        return try {
            val ins: InputStream? = context.assets.open(path)
            ins ?: notFound()
            NanoHTTPD.newChunkedResponse(NanoHTTPD.Response.Status.OK, mime, ins)
        } catch (e: Exception) {
            // 资源不存在 → 回退到 index.html（SPA 路由）
            try {
                val idx = context.assets.open("web/index.html")
                NanoHTTPD.newChunkedResponse(NanoHTTPD.Response.Status.OK, "text/html", idx)
            } catch (_: Exception) {
                notFound()
            }
        }
    }

    private fun mimeFor(uri: String): String = when {
        uri.endsWith(".html") -> "text/html; charset=utf-8"
        uri.endsWith(".js") -> "application/javascript; charset=utf-8"
        uri.endsWith(".css") -> "text/css; charset=utf-8"
        uri.endsWith(".json") -> "application/json; charset=utf-8"
        uri.endsWith(".png") -> "image/png"
        uri.endsWith(".svg") -> "image/svg+xml"
        else -> "application/octet-stream"
    }

    private fun notFound(): NanoHTTPD.Response =
        NanoHTTPD.newFixedLengthResponse(NanoHTTPD.Response.Status.NOT_FOUND, "text/plain", "404")

    /* ---------- WebSocket ---------- */

    override fun openWebSocket(handshake: NanoHTTPD.IHTTPSession): WebSocket {
        return MeshWebSocket(handshake, engine)
    }

    private val clients = mutableSetOf<WebSocket>()

    @Synchronized
    private fun register(ws: WebSocket) { clients.add(ws) }

    @Synchronized
    private fun unregister(ws: WebSocket) { clients.remove(ws) }

    @Synchronized
    private fun broadcastMessage(env: MessageEnvelope) {
        val text = serializeEvent("message", envelopeToJson(env))
        clients.toList().forEach { runCatching { it.send(text) } }
    }

    @Synchronized
    fun broadcastPeers() {
        val arr = engine.listPeers().joinToString(",", "[", "]") { peerToJson(it) }
        val text = """{"event":"peers","data":$arr}"""
        clients.toList().forEach { runCatching { it.send(text) } }
    }

    @Synchronized
    fun broadcastStatus() {
        val s = engine.status.value
        val text = """{"event":"status","data":{"scanning":${s.scanning},"peers":${s.peerCount},"connected":${s.connectedCount},"power":"${s.powerMode}","relay":${s.relayEnabled}}}"""
        clients.toList().forEach { runCatching { it.send(text) } }
    }

    /** 单个 WebSocket 连接 */
    private inner class MeshWebSocket(
        handshake: NanoHTTPD.IHTTPSession,
        private val engine: MeshEngine,
    ) : WebSocket(handshake) {

        override fun onOpen() {
            register(this)
            // 握手响应：本机身份 + 最近消息
            val hello = buildJsonObject {
                put("event", JsonPrimitive("hello"))
                put("deviceId", JsonPrimitive(engine.deviceId))
                put("publicKey", JsonPrimitive(engine.publicKeyB64))
            }
            send(MeshJson.encodeToString(JsonObject.serializer(), hello))
            // 推送最近消息
            engine.recentMessages.value.forEach { send(serializeEvent("message", envelopeToJson(it))) }
            broadcastPeers()
            broadcastStatus()
        }

        override fun onClose(closeCode: NanoWSD.WebSocketFrame.CloseCode?, s: String?, b: Boolean) {
            unregister(this)
        }

        override fun onMessage(message: NanoWSD.WebSocketFrame) {
            handleClientMessage(message.textPayload ?: return)
        }

        override fun onPong(p: NanoWSD.WebSocketFrame) {}
        override fun onException(e: java.io.IOException) { unregister(this) }

        /** 处理客户端发来的 JSON 指令 */
        @Synchronized
        private fun handleClientMessage(raw: String) {
            val obj = runCatching {
                MeshJson.parseToJsonElement(raw).jsonObject
            }.getOrNull() ?: return
            val action = obj["action"]?.jsonPrimitive?.content ?: return
            when (action) {
                "send" -> handleSend(obj)
                "sos" -> handleSos(obj)
                "safe" -> handleSafe(obj)
                "list" -> broadcastPeers()
            }
        }

        private fun handleSend(obj: JsonObject) {
            val typeStr = obj["type"]?.jsonPrimitive?.content ?: "text"
            val type = runCatching { MessageType.valueOf(typeStr) }.getOrDefault(MessageType.text)
            val content = obj["content"]?.jsonPrimitive?.content
            val groupId = obj["groupId"]?.jsonPrimitive?.content
            val input = CreateMessageInput(
                type = type,
                content = content,
                groupId = groupId,
                priority = defaultPriority(type),
            )
            engine.sendMessage(input)
            broadcastStatus()
        }

        private fun handleSos(obj: JsonObject) {
            val sosTypeStr = obj["sosType"]?.jsonPrimitive?.content ?: "other"
            val sosType = runCatching { SosType.valueOf(sosTypeStr) }.getOrDefault(SosType.other)
            val content = obj["content"]?.jsonPrimitive?.content ?: ""
            val input = CreateMessageInput(
                type = MessageType.sos,
                sosType = sosType,
                content = content,
                priority = Priority.critical,
            )
            engine.sendMessage(input)
        }

        private fun handleSafe(obj: JsonObject) {
            val input = CreateMessageInput(
                type = MessageType.safe,
                content = "我安全",
                priority = Priority.high,
            )
            engine.sendMessage(input)
        }

        private fun defaultPriority(type: MessageType): Priority = when (type) {
            MessageType.sos, MessageType.sos_voice -> Priority.critical
            MessageType.safe -> Priority.high
            MessageType.voice -> Priority.normal
            else -> Priority.normal
        }
    }

    /* ---------- JSON 序列化辅助 ---------- */

    private fun serializeEvent(event: String, data: JsonObject): String {
        val obj = buildJsonObject {
            put("event", JsonPrimitive(event))
            put("data", data)
        }
        return MeshJson.encodeToString(JsonObject.serializer(), obj)
    }

    private fun envelopeToJson(env: MessageEnvelope): JsonObject = buildJsonObject {
        put("messageId", JsonPrimitive(env.messageId))
        put("sourceId", JsonPrimitive(env.sourceId))
        put("destinationId", JsonPrimitive(env.destinationId))
        env.groupId?.let { put("groupId", JsonPrimitive(it)) }
        put("type", JsonPrimitive(env.messageType))
        put("priority", JsonPrimitive(env.priority))
        put("ttl", JsonPrimitive(env.ttl))
        put("hopCount", JsonPrimitive(env.hopCount))
        put("createdAt", JsonPrimitive(env.createdAt))
        put("payload", runCatching {
            MeshJson.parseToJsonElement(env.payload).jsonObject
        }.getOrDefault(JsonObject(emptyMap())))
    }

    private fun peerToJson(p: com.meshlink.emergency.core.models.PeerInfo): String {
        val obj = buildJsonObject {
            put("peerId", JsonPrimitive(p.peerId))
            p.displayName?.let { put("name", JsonPrimitive(it)) }
            put("battery", JsonPrimitive(p.batteryLevel ?: 0))
            put("signal", JsonPrimitive(p.signalStrength ?: 0))
            put("connection", JsonPrimitive(p.connectionType.name))
        }
        return MeshJson.encodeToString(JsonObject.serializer(), obj)
    }
}
