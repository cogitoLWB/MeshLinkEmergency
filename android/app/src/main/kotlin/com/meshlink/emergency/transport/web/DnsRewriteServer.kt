package com.meshlink.emergency.transport.web

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer

/**
 * DNS 改写服务器
 *
 * 作用：在 Wi-Fi 热点网关上监听 UDP 53，把 mesh.cn 及其子域名
 * 改写到热点网关 IP（如 192.168.43.1），从而让连上热点的设备
 * 在浏览器输入 mesh.cn 即可打开本机 Web UI，无需记忆 IP:端口。
 *
 * 说明：
 * - 只改写 mesh.cn / *.mesh.cn 的 A 记录查询，其他域名返回 NXDOMAIN，
 *   不影响其他网络行为（实际上连上本热点的设备本来也无互联网）。
 * - 53 是特权端口，部分设备/系统可能绑定失败；此时降级为
 *   “用户直接访问 IP”，Web 服务本身仍可用。
 */
class DnsRewriteServer(
    private val gatewayIp: String,
    private val port: Int = 53,
) {
    @Volatile private var running = false
    private var socket: DatagramSocket? = null
    private var thread: Thread? = null

    /** 启动 DNS 改写；返回是否成功绑定 53 端口 */
    fun start(): Boolean {
        if (running) return true
        return try {
            val sock = DatagramSocket(port)
            socket = sock
            running = true
            thread = Thread({ loop(sock) }, "MeshLink-DNS").apply {
                isDaemon = true
                start()
            }
            true
        } catch (e: Exception) {
            // 53 端口绑定失败（特权端口限制），降级
            false
        }
    }

    fun stop() {
        running = false
        socket?.close()
        socket = null
        thread?.interrupt()
        thread = null
    }

    private fun loop(sock: DatagramSocket) {
        val buf = ByteArray(512)
        while (running) {
            val req = DatagramPacket(buf, buf.size)
            try {
                sock.receive(req)
            } catch (e: Exception) {
                if (running) continue else break
            }
            val query = req.data.copyOf(req.length)
            val name = parseQueryName(query) ?: continue
            val resp = if (matchesMeshCn(name)) {
                buildAResponse(query, gatewayIp)
            } else {
                buildNxDomain(query)
            }
            try {
                sock.send(DatagramPacket(resp, resp.size, req.address, req.port))
            } catch (_: Exception) {
                /* 忽略单包发送失败 */
            }
        }
    }

    /** 解析 DNS query 中的 QNAME */
    private fun parseQueryName(data: ByteArray): String? {
        if (data.size < 12) return null
        val sb = StringBuilder()
        var i = 12
        while (i < data.size) {
            val len = data[i].toInt() and 0xFF
            if (len == 0) break
            if (i + 1 + len > data.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(data, i + 1, len))
            i += 1 + len
        }
        return sb.toString()
    }

    /** 匹配 mesh.cn 或 *.mesh.cn */
    private fun matchesMeshCn(name: String): Boolean {
        val n = name.lowercase().trimEnd('.')
        return n == "mesh.cn" || n.endsWith(".mesh.cn") || n == "www.mesh.cn"
    }

    /** 构造 A 记录响应 */
    private fun buildAResponse(query: ByteArray, ip: String): ByteArray {
        val ipParts = ip.split('.').map { it.toInt() }
        require(ipParts.size == 4)
        // header: 复制 query 并设 QR=1, RA=1
        val header = query.copyOfRange(0, 12)
        header[2] = (header[2].toInt() or 0x80).toByte()  // QR=1
        header[3] = (header[3].toInt() or 0x80).toByte()  // RA=1
        // 找到 query 末尾(offset of first 0x00 + 4)
        var qEnd = 12
        while (qEnd < query.size && query[qEnd].toInt() != 0) qEnd += (query[qEnd].toInt() and 0xFF) + 1
        qEnd += 5  // 0x00 + type(2) + class(2)
        val qSection = query.copyOfRange(12, qEnd)
        // answer: 指针 0xC00C + type A + class IN + TTL + rdlen + rdata
        val answer = ByteArray(16)
        answer[0] = 0xC0.toByte(); answer[1] = 0x0C          // 指针到 offset 12
        answer[2] = 0x00; answer[3] = 0x01                    // type A
        answer[4] = 0x00; answer[5] = 0x01                    // class IN
        ByteBuffer.wrap(answer, 6, 4).putInt(300)             // TTL 300s
        answer[10] = 0x00; answer[11] = 0x04                  // rdlength 4
        answer[12] = ipParts[0].toByte()
        answer[13] = ipParts[1].toByte()
        answer[14] = ipParts[2].toByte()
        answer[15] = ipParts[3].toByte()
        // 组装：header(设 ANCOUNT=1) + question + answer
        header[6] = 0x00; header[7] = 0x01  // ANCOUNT=1
        return header + qSection + answer
    }

    /** 构造 NXDOMAIN 响应（非 mesh.cn 域名快速失败） */
    private fun buildNxDomain(query: ByteArray): ByteArray {
        val header = query.copyOfRange(0, 12)
        header[2] = (header[2].toInt() or 0x80).toByte()
        header[3] = (header[3].toInt() or 0x83).toByte()  // RA=1, RCODE=3 NXDOMAIN
        var qEnd = 12
        while (qEnd < query.size && query[qEnd].toInt() != 0) qEnd += (query[qEnd].toInt() and 0xFF) + 1
        qEnd += 5
        return header + query.copyOfRange(12, qEnd)
    }
}
