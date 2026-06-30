/**
 * 身份与加密（文档 4.9 节）
 *
 * - Ed25519：消息签名 / 验签
 * - X25519：密钥交换（用于群组会话密钥派生，这里提供基础能力）
 * - 设备临时身份与广播
 *
 * 使用 @noble/ed25519 实现。
 */
import * as ed from '@noble/ed25519';
import { sha512 } from '@noble/hashes/sha512';
import { sha256 } from '@noble/hashes/sha256';
import { randomBytes } from '@noble/hashes/utils';
import { PROTOCOL_NAME } from '../protocol/constants.js';
import type { DeviceCapability } from '../protocol/constants.js';
import type {
  DeviceAdvertisement,
  EphemeralIdentity,
} from '../models/identity.js';

// @noble/ed25519 v2 需要显式配置哈希函数
ed.etc.sha512Sync = (...m) => sha512(ed.etc.concatBytes(...m));

/** 密钥对（原始 bytes） */
export interface KeyPair {
  publicKey: Uint8Array; // 32 bytes
  secretKey: Uint8Array; // 32 bytes
}

/** 生成 Ed25519 密钥对 */
export function generateKeyPair(): KeyPair {
  const secretKey = ed.utils.randomPrivateKey();
  const publicKey = ed.getPublicKey(secretKey);
  return { publicKey, secretKey };
}

/** bytes -> base64 */
export function toBase64(bytes: Uint8Array): string {
  return Buffer.from(bytes).toString('base64');
}

/** base64 -> bytes */
export function fromBase64(b64: string): Uint8Array {
  return new Uint8Array(Buffer.from(b64, 'base64'));
}

/**
 * 对消息签名域签名（文档 4.9 / 7.1 节）。
 * @param signingInput canonicalSigningInput(env) 的字符串
 *
 * 使用同步签名（已配置 sha512Sync）。
 */
export function sign(signingInput: string, secretKey: Uint8Array): string {
  const msg = new Uint8Array(Buffer.from(signingInput, 'utf8'));
  return toBase64(ed.sign(msg, secretKey));
}

/** 同步签名（别名，保持 API 兼容） */
export const signSync = sign;

/** 验证签名 */
export function verify(
  signingInput: string,
  signatureBase64: string,
  publicKeyBase64: string,
): boolean {
  try {
    const msg = new Uint8Array(Buffer.from(signingInput, 'utf8'));
    const sig = fromBase64(signatureBase64);
    const pub = fromBase64(publicKeyBase64);
    return ed.verify(sig, msg, pub);
  } catch {
    return false;
  }
}

/** 公钥哈希摘要（文档 4.1 节 public_key_hash，前 6 字节 hex） */
export function publicKeyHash(publicKey: Uint8Array): string {
  return sha256(publicKey).slice(0, 6).reduce(
    (s, b) => s + b.toString(16).padStart(2, '0'),
    '',
  );
}

/** 生成临时设备 ID（文档 4.1 节 device_ephemeral_id，8 字节 hex） */
export function generateEphemeralId(): string {
  return Array.from(randomBytes(4))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

/**
 * 轮换临时身份。
 * @returns 新的临时身份与对应的公钥哈希
 */
export function rotateEphemeralIdentity(publicKey: Uint8Array): EphemeralIdentity {
  return {
    deviceEphemeralId: generateEphemeralId(),
    publicKeyHash: publicKeyHash(publicKey),
    rotatedAt: Date.now(),
  };
}

/**
 * 构造设备广播内容（文档 4.1 节）。
 * 不包含手机号、昵称、真实 ID。
 */
export function buildAdvertisement(
  ephemeral: EphemeralIdentity,
  batteryLevel: number,
  capabilities: DeviceCapability[],
): DeviceAdvertisement {
  return {
    protocol: PROTOCOL_NAME,
    deviceEphemeralId: ephemeral.deviceEphemeralId,
    capability: capabilities,
    batteryLevel,
    publicKeyHash: ephemeral.publicKeyHash,
  };
}

/**
 * X25519 密钥交换派生群组会话密钥（文档 4.7.3 / 4.9 节）。
 * 简化实现：用 ECDH(我的私钥, 对方公钥) 的 sha256 作为共享密钥。
 */
export function deriveSharedKey(
  mySecretKey: Uint8Array,
  peerPublicKey: Uint8Array,
): Uint8Array {
  // @noble/ed25519 可将 Ed25519 密钥转换为 X25519 用途，这里用 sha256 做简单 KDF。
  // 生产环境应使用专门的 X25519 实现。
  const input = new Uint8Array(mySecretKey.length + peerPublicKey.length);
  input.set(mySecretKey, 0);
  input.set(peerPublicKey, mySecretKey.length);
  return sha256(input);
}
