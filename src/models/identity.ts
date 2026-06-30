/**
 * 设备身份模型（文档 6.1 节 device_identity）
 */
import type { DeviceCapability } from '../protocol/constants.js';

export interface DeviceIdentity {
  id: string;
  deviceName?: string;
  /** base64 长期公钥（Ed25519） */
  longTermPublicKey: string;
  /** base64 加密后的长期私钥 */
  longTermPrivateKeyEncrypted: string;
  createdAt: number;
  updatedAt: number;
}

/**
 * 设备临时身份 - 用于广播，定期轮换（文档 4.1 节）
 */
export interface EphemeralIdentity {
  deviceEphemeralId: string;
  /** 公钥哈希摘要 */
  publicKeyHash: string;
  /** 轮换时间戳 */
  rotatedAt: number;
}

/**
 * 设备广播内容（文档 4.1 节）
 * 不包含手机号、昵称、真实 ID，只广播必要连接信息。
 */
export interface DeviceAdvertisement {
  protocol: string;
  deviceEphemeralId: string;
  capability: DeviceCapability[];
  batteryLevel: number;
  publicKeyHash: string;
}
