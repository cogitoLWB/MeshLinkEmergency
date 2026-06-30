/**
 * 核心数据模型 - 消息 Envelope 与各类型 payload
 * 对应技术文档第 7 节（消息协议设计）与第 4.4 节（消息类型模块）
 */
import type {
  EncryptionType,
  MessageType,
  Priority,
} from '../protocol/constants.js';

/** 地理位置（文档 4.4 / 4.10 节） */
export interface LocationPayload {
  lat: number;
  lng: number;
  /** 精度，单位米 */
  accuracy?: number;
  source?: 'gps' | 'cell' | 'wifi' | 'manual' | 'last_known';
}

/** 位置共享模式（文档 4.10 节） */
export type LocationSharingMode =
  | 'none'
  | 'approximate'
  | 'precise'
  | 'manual'
  | 'last_known';

/**
 * 加密信息块（文档 7.1 节）
 */
export interface EncryptionInfo {
  type: EncryptionType;
  keyId?: string;
}

/**
 * 消息 Envelope - 所有消息外层统一格式（文档 7.1 节）
 *
 * 注意：转发时只能修改 ttl / hop_count，原始 payload 与 signature 不变。
 */
export interface MessageEnvelope {
  version: string;
  messageId: string;
  sourceId: string;
  destinationId: string; // "broadcast" | 设备 ID | 群组 ID
  groupId?: string;
  messageType: MessageType;
  priority: Priority;
  createdAt: number;
  expiresAt: number;
  ttl: number;
  hopCount: number;
  encryption: EncryptionInfo;
  /** payload 序列化后的字符串（JSON 或 base64） */
  payload: string;
  /** base64 签名，覆盖除 signature 外的字段 */
  signature?: string;
}

/* ---------------- 各类型 payload ---------------- */

export interface TextPayload {
  type: 'text';
  content: string;
  senderName?: string;
  timestamp: number;
}

export interface VoicePayload {
  type: 'voice';
  audioCodec: 'opus';
  durationMs: number;
  sizeBytes: number;
  /** base64 音频或分片引用 */
  audioPayload: string;
  transcript?: string;
  timestamp: number;
}

export interface SosType {
  sosType:
    | 'injured'
    | 'trapped'
    | 'water'
    | 'medicine'
    | 'food'
    | 'rescue'
    | 'family_lost'
    | 'other';
}

export interface SosPayload extends SosType {
  type: 'sos';
  content: string;
  location?: LocationPayload;
  batteryLevel?: number;
  timestamp: number;
}

export interface SosVoicePayload extends SosType {
  type: 'sos_voice';
  audioCodec: 'opus';
  durationMs: number;
  sizeBytes: number;
  audioPayload: string;
  location?: LocationPayload;
  batteryLevel?: number;
  timestamp: number;
}

export interface SafePayload {
  type: 'safe';
  content: string;
  locationSharing: LocationSharingMode;
  batteryLevel?: number;
  location?: LocationPayload;
  timestamp: number;
}

export interface LocationMessagePayload {
  type: 'location';
  sharingMode: LocationSharingMode;
  lat: number;
  lng: number;
  accuracy?: number;
  source?: string;
  timestamp: number;
}

export type MessagePayload =
  | TextPayload
  | VoicePayload
  | SosPayload
  | SosVoicePayload
  | SafePayload
  | LocationMessagePayload;

/** 创建消息的输入（文档 8.1 节） */
export interface CreateMessageInput {
  type: MessageType;
  content?: string;
  voiceFilePath?: string;
  transcript?: string;
  groupId?: string;
  destinationId?: string;
  priority?: Priority;
  location?: LocationPayload;
  /** 语音相关 */
  audioPayload?: string;
  durationMs?: number;
  sizeBytes?: number;
  sosType?: SosType['sosType'];
  batteryLevel?: number;
  locationSharing?: LocationSharingMode;
}

/** 发送消息结果（文档 8.2 节） */
export interface SendMessageResult {
  messageId: string;
  status: 'queued' | 'sent' | 'partially_sent' | 'failed';
  sentPeers: string[];
}
