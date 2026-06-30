/**
 * 设备发现 / Peer 模型
 * 对应技术文档 4.1（设备发现模块）与 6.2（peers 表）及 8.3（PeerInfo 接口）
 */
import type {
  ConnectionType,
  DeviceCapability,
} from '../protocol/constants.js';

/** 信任级别（文档 6.2 节 trust_level） */
export type TrustLevel = 'unknown' | 'verified' | 'trusted' | 'blocked';

/**
 * PeerInfo - 发现到的附近设备（文档 8.3 节）
 */
export interface PeerInfo {
  peerId: string;
  ephemeralId: string;
  displayName?: string;
  connectionType: ConnectionType;
  signalStrength?: number;
  batteryLevel?: number;
  capabilities?: DeviceCapability[];
  lastSeenAt: number;
  trustLevel?: TrustLevel;
  /** 是否可作为中继 */
  canRelay?: boolean;
}

/** 信号强度等级 */
export function signalLevel(rssi?: number): 'strong' | 'medium' | 'weak' | 'unknown' {
  if (rssi === undefined) return 'unknown';
  if (rssi >= -60) return 'strong';
  if (rssi >= -80) return 'medium';
  return 'weak';
}
