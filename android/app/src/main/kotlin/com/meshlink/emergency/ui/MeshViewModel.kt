package com.meshlink.emergency.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meshlink.emergency.MeshLinkApp
import com.meshlink.emergency.core.models.LocationPayload
import com.meshlink.emergency.core.models.LocationSharingMode
import com.meshlink.emergency.core.models.NfcInvitePayload
import com.meshlink.emergency.core.models.PeerInfo
import com.meshlink.emergency.core.nfc.createInvite
import com.meshlink.emergency.core.protocol.CreateMessageInput
import com.meshlink.emergency.core.protocol.GroupType
import com.meshlink.emergency.core.protocol.MessageEnvelope
import com.meshlink.emergency.core.protocol.MessageType
import com.meshlink.emergency.core.protocol.Priority
import com.meshlink.emergency.core.protocol.SosType
import com.meshlink.emergency.engine.MeshEngine
import com.meshlink.emergency.service.MeshForegroundService
import com.meshlink.emergency.transport.web.WebPortalService
import com.meshlink.emergency.core.identity.ActivityManager
import com.meshlink.emergency.core.protocol.ActivityTemplate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * UI 状态与操作（文档第 9 节页面设计）。
 */
class MeshViewModel(private val app: MeshLinkApp) : ViewModel() {

    val engine: MeshEngine get() = app.engine

    val status: StateFlow<MeshEngine.EngineStatus> = engine.status
    val peers: StateFlow<List<PeerInfo>> = engine.peerList
    val messages: StateFlow<List<MessageEnvelope>> = engine.recentMessages

    private val _lastResult = MutableStateFlow<String?>(null)
    val lastResult: StateFlow<String?> = _lastResult.asStateFlow()

    private val _nfcInvite = MutableStateFlow<NfcInvitePayload?>(null)
    val nfcInvite: StateFlow<NfcInvitePayload?> = _nfcInvite.asStateFlow()

    /** 启动 Mesh（开启扫描 + 前台服务） */
    fun startMesh(context: Context) {
        engine.startScanning()
        MeshForegroundService.start(context)
    }

    fun stopMesh(context: Context) {
        engine.stopScanning()
        MeshForegroundService.stop(context)
    }

    fun setRelayEnabled(enabled: Boolean) = engine.setRelayEnabled(enabled)

    /* ---------- Web 门户（局域网 Web UI 接入） ---------- */
    private val _webPortalRunning = MutableStateFlow(false)
    val webPortalRunning: StateFlow<Boolean> = _webPortalRunning.asStateFlow()

    fun startWebPortal(context: Context) {
        WebPortalService.start(context)
        _webPortalRunning.value = true
    }

    fun stopWebPortal(context: Context) {
        WebPortalService.stop(context)
        _webPortalRunning.value = false
    }

    /* ---------- 学生会活动模式（一键创建活动结构） ---------- */
    fun createActivity(template: ActivityTemplate, myName: String) {
        val mgr = ActivityManager(app.database.groupDao())
        mgr.createActivity(
            template = template,
            myPublicKey = engine.publicKeyB64,
            myDisplayName = myName,
        )
        _lastResult.value = "已创建活动：${template.displayName}"
    }

    /* ---------- 文档 3.2 / 9.1：报平安 ---------- */
    fun sendSafe(content: String = "我安全", location: LocationPayload? = null) {
        val r = engine.sendMessage(
            CreateMessageInput(
                type = MessageType.safe,
                content = content,
                location = location,
                locationSharing = LocationSharingMode.approximate,
                priority = Priority.high,
            )
        )
        _lastResult.value = "报平安：${r.status.name}（送达 ${r.sentPeers.size} 台）"
    }

    /* ---------- 文档 3.1 / 9.2：SOS 求助 ---------- */
    fun sendSos(
        sosType: SosType,
        content: String,
        location: LocationPayload?,
        batteryLevel: Int? = null,
    ) {
        val r = engine.sendMessage(
            CreateMessageInput(
                type = MessageType.sos,
                sosType = sosType,
                content = content,
                location = location,
                batteryLevel = batteryLevel,
                priority = Priority.critical,
            )
        )
        _lastResult.value = "SOS：${r.status.name}（送达 ${r.sentPeers.size} 台）"
    }

    /** SOS 语音（文档 4.5 节） */
    fun sendSosVoice(
        sosType: SosType,
        audioBase64: String,
        durationMs: Long,
        sizeBytes: Long,
        location: LocationPayload?,
        batteryLevel: Int? = null,
    ) {
        val r = engine.sendMessage(
            CreateMessageInput(
                type = MessageType.sos_voice,
                sosType = sosType,
                audioPayload = audioBase64,
                durationMs = durationMs,
                sizeBytes = sizeBytes,
                location = location,
                batteryLevel = batteryLevel,
                priority = Priority.critical,
            )
        )
        _lastResult.value = "SOS 语音：${r.status.name}（送达 ${r.sentPeers.size} 台）"
    }

    /* ---------- 文档 9.4：发送文字 ---------- */
    fun sendText(content: String, groupId: String? = null) {
        val r = engine.sendMessage(
            CreateMessageInput(
                type = MessageType.text,
                content = content,
                groupId = groupId,
            )
        )
        _lastResult.value = "消息：${r.status.name}（送达 ${r.sentPeers.size} 台）"
    }

    fun sendVoice(audioBase64: String, durationMs: Long, sizeBytes: Long) {
        val r = engine.sendMessage(
            CreateMessageInput(
                type = MessageType.voice,
                audioPayload = audioBase64,
                durationMs = durationMs,
                sizeBytes = sizeBytes,
            )
        )
        _lastResult.value = "语音：${r.status.name}（送达 ${r.sentPeers.size} 台）"
    }

    /* ---------- 文档 4.7：NFC 邀请 ---------- */
    fun createNfcInvite(groupName: String, groupType: GroupType = GroupType.family) {
        _nfcInvite.value = createInvite(
            groupName = groupName,
            groupType = groupType,
            creatorPublicKey = engine.publicKeyB64,
        )
    }

    fun clearResult() { _lastResult.value = null }

    /* ---------- 权限检查（文档 4.12 节） ---------- */
    fun missingPermissions(context: Context): List<String> {
        val needed = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.NFC,
            Manifest.permission.CAMERA,
        )
        if (Build.VERSION.SDK_INT >= 31) {
            needed += listOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT,
            )
        } else {
            needed += listOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
            )
        }
        if (Build.VERSION.SDK_INT >= 33) {
            needed += Manifest.permission.POST_NOTIFICATIONS
        }
        return needed.filter {
            ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
        }
    }

    /** 获取最后已知位置（无 GPS 时返回 null，文档 4.10 节 last_known） */
    @Suppress("MissingPermission")
    fun lastKnownLocation(context: Context): LocationPayload? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val providers = lm.allProviders
        for (p in providers) {
            val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
            return LocationPayload(loc.latitude, loc.longitude, loc.accuracy.toInt(), "last_known")
        }
        return null
    }
}
