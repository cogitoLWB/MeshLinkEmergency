/**
 * MeshLink Emergency - 协议常量
 * 对应技术文档 4.4 / 6 / 7 节
 */

/** 协议版本，对应广播中的 "meshlink-v1" 与 Envelope.version */
export const PROTOCOL_NAME = 'meshlink-v1';
export const PROTOCOL_VERSION = '1.0';

/**
 * 消息类型（文档 4.4 节）
 */
export type MessageType =
  | 'text'
  | 'voice'
  | 'sos'
  | 'sos_voice'
  | 'safe'
  | 'location'
  | 'system'
  | 'group'
  | 'ack'
  | 'key_exchange'
  | 'nfc_invite';

/**
 * 消息优先级（文档 7.2 节）
 * critical: 立即发送、优先转发、重复广播
 * high:     优先发送
 * normal:   正常排队
 * low:      网络空闲时发送
 */
export type Priority = 'critical' | 'high' | 'normal' | 'low';

/** 优先级排序权重，数值越小越先处理 */
export const PRIORITY_WEIGHT: Record<Priority, number> = {
  critical: 0,
  high: 1,
  normal: 2,
  low: 3,
};

/**
 * 默认 TTL（跳数）。文档 4.3 / 7.1 节，Envelope 默认 6。
 */
export const DEFAULT_TTL = 6;

/**
 * 各类消息缓存/过期时长（文档 4.3 节，单位毫秒）
 */
export const TTL_CACHE_MS: Record<MessageType, number> = {
  text: 30 * 60 * 1000, // 普通消息 30 分钟
  voice: 30 * 60 * 1000, // 普通语音 30 分钟
  sos: 6 * 60 * 60 * 1000, // SOS 消息 6 小时
  sos_voice: 6 * 60 * 60 * 1000, // SOS 语音 6 小时
  safe: 6 * 60 * 60 * 1000, // 报平安 6 小时
  location: 30 * 60 * 1000,
  system: 60 * 60 * 1000, // 系统广播 1 小时
  group: 30 * 60 * 1000,
  ack: 5 * 60 * 1000,
  key_exchange: 30 * 60 * 1000,
  nfc_invite: 60 * 60 * 1000,
};

/**
 * 连接类型（文档 8.3 节）
 */
export type ConnectionType =
  | 'ble'
  | 'wifi_direct'
  | 'nearby'
  | 'multipeer'
  | 'lan';

/**
 * 设备能力（文档 4.1 节 capability 字段）
 */
export type DeviceCapability =
  | 'ble'
  | 'wifi'
  | 'relay'
  | 'voice'
  | 'nfc'
  | 'location';

/**
 * 加密策略（文档 7.1 / 4.9 节）
 */
export type EncryptionType = 'none' | 'group' | 'e2e';

/** 群组类型（文档 4.6 / 8.5 节） */
export type GroupType = 'family' | 'outdoor' | 'event' | 'rescue' | 'nearby';

/** 电量策略阈值（文档 4.11 节，百分比） */
export const BATTERY_RELAY_HIGH = 60;
export const BATTERY_RELAY_MID = 30;
export const BATTERY_RELAY_LOW = 15;

/** 语音参数（文档 4.5.2 节） */
export const VOICE_CODEC = 'opus' as const;
export const VOICE_SAMPLE_RATE_HZ = 16000;
export const VOICE_BITRATE_BPS = 8000; // 8 kbps ≈ 1 KB/s
export const VOICE_DEFAULT_CHUNK_BYTES = 1024;

/** 普通语音建议时长上限（文档 4.5.1 节，秒） */
export const VOICE_MAX_NORMAL_SECONDS = 15;
export const VOICE_MAX_SOS_SECONDS = 20;

/** 去重缓存清理周期（毫秒） */
export const DEDUP_GC_INTERVAL_MS = 60 * 1000;
