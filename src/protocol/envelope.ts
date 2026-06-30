/**
 * 消息 Envelope 编解码（文档 7.1 节）
 *
 * 负责：构建 Envelope、序列化/反序列化、签名域计算、转发字段修改。
 */
import { v4 as uuidv4 } from 'uuid';
import {
  DEFAULT_TTL,
  PROTOCOL_VERSION,
  TTL_CACHE_MS,
  type EncryptionType,
  type MessageType,
  type Priority,
} from './constants.js';
import type {
  EncryptionInfo,
  MessageEnvelope,
  MessagePayload,
} from '../models/message.js';

/** 构建 Envelope 的参数 */
export interface BuildEnvelopeOptions {
  sourceId: string;
  destinationId?: string;
  groupId?: string;
  messageType: MessageType;
  priority?: Priority;
  payload: MessagePayload;
  ttl?: number;
  /** 自定义过期时间，默认按消息类型取 TTL_CACHE_MS */
  expiresAt?: number;
  createdAt?: number;
  encryption?: EncryptionInfo;
  messageId?: string;
  hopCount?: number;
}

/**
 * 构造一条消息 Envelope（不含签名，签名由 crypto 模块附加）。
 */
export function buildEnvelope(opts: BuildEnvelopeOptions): MessageEnvelope {
  const now = opts.createdAt ?? Date.now();
  const messageType = opts.messageType;
  const ttl = opts.ttl ?? DEFAULT_TTL;
  const expiresAt =
    opts.expiresAt ?? now + (TTL_CACHE_MS[messageType] ?? TTL_CACHE_MS.text);

  return {
    version: PROTOCOL_VERSION,
    messageId: opts.messageId ?? uuidv4(),
    sourceId: opts.sourceId,
    destinationId: opts.destinationId ?? 'broadcast',
    groupId: opts.groupId,
    messageType,
    priority: opts.priority ?? defaultPriorityFor(messageType),
    createdAt: now,
    expiresAt,
    ttl,
    hopCount: opts.hopCount ?? 0,
    encryption: opts.encryption ?? { type: 'none' as EncryptionType },
    payload: JSON.stringify(opts.payload),
  };
}

/** 文档 7.2 节建议的默认优先级 */
export function defaultPriorityFor(type: MessageType): Priority {
  switch (type) {
    case 'sos':
    case 'sos_voice':
      return 'critical';
    case 'safe':
    case 'location':
    case 'system':
    case 'key_exchange':
    case 'nfc_invite':
      return 'high';
    case 'ack':
      return 'low';
    default:
      return 'normal';
  }
}

/**
 * 序列化为传输用 JSON 字符串。
 */
export function serializeEnvelope(env: MessageEnvelope): string {
  return JSON.stringify(env);
}

/**
 * 反序列化。
 */
export function deserializeEnvelope(raw: string): MessageEnvelope {
  const obj = JSON.parse(raw) as MessageEnvelope;
  if (obj.version !== PROTOCOL_VERSION) {
    throw new Error(`unsupported protocol version: ${obj.version}`);
  }
  return obj;
}

/**
 * 解析 payload 字段为结构化对象。
 */
export function parsePayload(env: MessageEnvelope): MessagePayload {
  return JSON.parse(env.payload) as MessagePayload;
}

/**
 * 计算签名域 - 排除转发时会变化的字段，保证签名跨跳稳定（文档 7.3 节）。
 *
 * 排除项：
 *   - signature：签名本身
 *   - ttl / hopCount：每跳递减/递增，属于中继 metadata
 * 其余字段（messageId/sourceId/payload/createdAt/expiresAt/...）均不可变。
 */
export function canonicalSigningInput(env: MessageEnvelope): string {
  const { signature: _s, ttl: _t, hopCount: _h, ...rest } = env;
  return stableStringify(rest);
}

/** 稳定 JSON 序列化（按 key 排序） */
export function stableStringify(value: unknown): string {
  return JSON.stringify(sortKeys(value));
}

function sortKeys(value: unknown): unknown {
  if (Array.isArray(value)) {
    return value.map(sortKeys);
  }
  if (value && typeof value === 'object') {
    const obj = value as Record<string, unknown>;
    const out: Record<string, unknown> = {};
    for (const k of Object.keys(obj).sort()) {
      out[k] = sortKeys(obj[k]);
    }
    return out;
  }
  return value;
}

/**
 * 转发时构造下一跳 Envelope（文档 7.3 节）。
 * - ttl - 1
 * - hopCount + 1
 * - 原始 payload 与 signature 不变
 */
export function envelopeForRelay(env: MessageEnvelope): MessageEnvelope {
  return {
    ...env,
    ttl: Math.max(0, env.ttl - 1),
    hopCount: env.hopCount + 1,
  };
}

/** 消息是否已过期 */
export function isExpired(env: MessageEnvelope, now = Date.now()): boolean {
  return env.expiresAt < now;
}

/** 消息是否发往本设备 */
export function isForMe(env: MessageEnvelope, myDeviceId: string): boolean {
  if (env.destinationId === 'broadcast') return true;
  if (env.destinationId === myDeviceId) return true;
  if (env.groupId && env.destinationId === env.groupId) return true;
  return false;
}
