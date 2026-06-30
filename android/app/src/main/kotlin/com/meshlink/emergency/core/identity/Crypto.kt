package com.meshlink.emergency.core.identity

import android.util.Base64
import com.meshlink.emergency.core.models.DeviceAdvertisement
import com.meshlink.emergency.core.models.EphemeralIdentity
import com.meshlink.emergency.core.protocol.DeviceCapability
import com.meshlink.emergency.core.protocol.PROTOCOL_NAME
import org.bouncycastle.crypto.Signer
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.KeyGenerationParameters
import org.bouncycastle.crypto.digests.SHA256Digest
import java.security.SecureRandom

/** 密钥对 */
data class KeyPair(val publicKey: ByteArray, val secretKey: ByteArray)

/** 生成 Ed25519 密钥对（文档 4.9 节） */
fun generateKeyPair(): KeyPair {
    val gen = Ed25519KeyPairGenerator()
    gen.init(KeyGenerationParameters(SecureRandom(), 256))
    val pair = gen.generateKeyPair()
    return KeyPair(
        (pair.public as Ed25519PublicKeyParameters).encoded,
        (pair.private as Ed25519PrivateKeyParameters).encoded,
    )
}

fun ByteArray.toBase64(): String = Base64.encodeToString(this, Base64.NO_WRAP)
fun String.fromBase64(): ByteArray = Base64.decode(this, Base64.NO_WRAP)

/** 签名（文档 4.9 / 7.1 节），signingInput = env.signingInput() */
fun sign(signingInput: String, secretKey: ByteArray): String {
    val priv = Ed25519PrivateKeyParameters(secretKey, 0)
    val signer: Signer = Ed25519Signer()
    signer.init(true, priv)
    val data = signingInput.toByteArray()
    signer.update(data, 0, data.size)
    return signer.generateSignature().toBase64()
}

/** 验签 */
fun verify(signingInput: String, signatureBase64: String, publicKeyBase64: String): Boolean = runCatching {
    val pub = Ed25519PublicKeyParameters(publicKeyBase64.fromBase64(), 0)
    val signer: Signer = Ed25519Signer()
    signer.init(false, pub)
    val data = signingInput.toByteArray()
    signer.update(data, 0, data.size)
    signer.verifySignature(signatureBase64.fromBase64())
}.getOrDefault(false)

/** 公钥哈希摘要（文档 4.1 节，sha256 前 6 字节 hex） */
fun publicKeyHash(publicKey: ByteArray): String {
    val digest = SHA256Digest()
    val out = ByteArray(digest.digestSize)
    digest.update(publicKey, 0, publicKey.size)
    digest.doFinal(out, 0)
    return out.copyOfRange(0, 6).joinToString("") { "%02x".format(it) }
}

/** 生成临时设备 ID（8 字节 hex） */
fun generateEphemeralId(): String {
    val b = ByteArray(4).also { SecureRandom().nextBytes(it) }
    return b.joinToString("") { "%02x".format(it) }
}

/** 轮换临时身份 */
fun rotateEphemeralIdentity(publicKey: ByteArray): EphemeralIdentity =
    EphemeralIdentity(generateEphemeralId(), publicKeyHash(publicKey), System.currentTimeMillis())

/** 构造设备广播（文档 4.1 节，不含手机号/昵称/真实 ID） */
fun buildAdvertisement(
    ephemeral: EphemeralIdentity,
    batteryLevel: Int,
    capabilities: List<DeviceCapability>,
): DeviceAdvertisement = DeviceAdvertisement(
    protocol = PROTOCOL_NAME,
    deviceEphemeralId = ephemeral.deviceEphemeralId,
    capability = capabilities,
    batteryLevel = batteryLevel,
    publicKeyHash = ephemeral.publicKeyHash,
)

/**
 * 简化版共享密钥派生（文档 4.7.3 / 4.9 节）。
 * 生产环境应使用 X25519 ECDH，这里用 sha256(我的私钥 || 对方公钥) 做 KDF 占位。
 */
fun deriveSharedKey(mySecretKey: ByteArray, peerPublicKey: ByteArray): ByteArray {
    val digest = SHA256Digest()
    val out = ByteArray(digest.digestSize)
    digest.update(mySecretKey, 0, mySecretKey.size)
    digest.update(peerPublicKey, 0, peerPublicKey.size)
    digest.doFinal(out, 0)
    return out
}
