package com.meshlink.emergency.transport

import android.app.Activity
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import com.meshlink.emergency.core.models.NfcInvitePayload
import com.meshlink.emergency.core.nfc.decodeInvite
import com.meshlink.emergency.core.nfc.encodeInvite
import java.nio.charset.StandardCharsets

/**
 * NFC 入群处理（文档 4.7 节）。
 *
 * - 手机对手机：通过 Android Beam / NDEF push（Android 10 后 Beam 被移除，
 *   故新机型主要依赖 NFC 标签写入与读取）。
 * - NFC 标签：将邀请写入 NDEF，贴近标签即可被 App 读取（文档 4.7.5 节）。
 */
class NfcHandler {

    private val mime = "application/vnd.com.meshlink.emergency.nfcinvite"

    /** 将邀请编码为 NDEF 消息（用于写入标签或 NDEF push） */
    fun inviteToNdef(invite: NfcInvitePayload): NdefMessage {
        val raw = encodeInvite(invite).toByteArray(StandardCharsets.UTF_8)
        return NdefMessage(arrayOf(
            NdefRecord.createMime(mime, raw),
        ))
    }

    /** 从 Tag 读取并解析邀请 */
    fun readInviteFromTag(tag: Tag): NfcInvitePayload? {
        val ndef = Ndef.get(tag) ?: return null
        return runCatching {
            ndef.connect()
            val msg = ndef.ndefMessage ?: return@runCatching null
            parseNdef(msg)
        }.getOrNull()
    }

    /** 把邀请写入 NFC 标签 */
    fun writeInviteToTag(tag: Tag, invite: NfcInvitePayload): Boolean = runCatching {
        val ndef = Ndef.get(tag) ?: return false
        val msg = inviteToNdef(invite)
        ndef.connect()
        if (!ndef.isWritable) return false
        if (ndef.maxSize < msg.byteArrayLength) return false
        ndef.writeNdefMessage(msg)
        true
    }.getOrDefault(false)

    /** 从 NdefMessage 解析邀请 */
    fun parseNdef(msg: NdefMessage): NfcInvitePayload? {
        val record = msg.records.firstOrNull { it.toMimeType() == mime } ?: return null
        val raw = String(record.payload, StandardCharsets.UTF_8)
        return runCatching { decodeInvite(raw) }.getOrNull()
    }

    /** 启用前台分发（在 Activity onResume/onPause 配合使用） */
    fun enableReaderMode(activity: Activity, adapter: NfcAdapter?, onTag: (Tag) -> Unit) {
        adapter?.enableReaderMode(
            activity,
            { tag -> onTag(tag) },
            NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_NFC_B,
            null,
        )
    }

    fun disableReaderMode(activity: Activity, adapter: NfcAdapter?) {
        adapter?.disableReaderMode(activity)
    }
}
