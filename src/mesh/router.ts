/**
 * Mesh 路由 / 转发逻辑（文档 7.3 节）
 *
 * 实现文档中给出的伪代码：
 *   def handle_incoming_message(message, from_peer):
 *       if message.message_id in seen_messages: return
 *       save_to_seen_messages(message.message_id)
 *       if not verify_signature(message): mark_as_untrusted(message)
 *       if is_for_me(message): deliver_to_user(message)
 *       if should_relay(message): relay_message(message, exclude_peer=from_peer)
 */
import type { MessageEnvelope } from '../models/message.js';
import { isExpired, isForMe } from '../protocol/envelope.js';
import {
  BATTERY_RELAY_LOW,
  type Priority,
} from '../protocol/constants.js';
import { DedupStore } from './dedup.js';

/** 转发上下文：本机状态 */
export interface RelayContext {
  /** 本设备 ID */
  myDeviceId: string;
  /** 当前电量百分比 */
  batteryLevel: number;
  /** 用户是否开启中继 */
  relayEnabled: boolean;
  /** 网络是否拥塞/弱连接 */
  networkPoor: boolean;
  /** 去重存储 */
  dedup: DedupStore;
  /** 当前时间（便于测试注入） */
  now?: number;
}

/** 入站消息处理结果 */
export interface IncomingResult {
  /** 是否为重复消息（已被忽略） */
  duplicate: boolean;
  /** 是否送达本机用户 */
  delivered: boolean;
  /** 是否需要转发 */
  shouldRelay: boolean;
  /** 签名是否可信 */
  trusted: boolean;
  /** 已过期 */
  expired: boolean;
}

/**
 * should_relay 规则（文档 7.3 节伪代码逐条实现）
 */
export function shouldRelay(
  env: MessageEnvelope,
  ctx: RelayContext,
): boolean {
  const now = ctx.now ?? Date.now();

  // ttl <= 0 不转发
  if (env.ttl <= 0) return false;

  // 已过期不转发
  if (env.expiresAt < now) return false;

  // 电量低于 15% 且非 critical 不转发
  if (ctx.batteryLevel < BATTERY_RELAY_LOW && env.priority !== 'critical') {
    return false;
  }

  // SOS / SOS 语音始终转发
  if (env.messageType === 'sos' || env.messageType === 'sos_voice') {
    return true;
  }

  // 普通语音在弱连接下不转发
  if (env.messageType === 'voice' && ctx.networkPoor) {
    return false;
  }

  // 用户设置中继开关
  if (ctx.relayEnabled) return true;

  return false;
}

/**
 * 处理入站消息（文档 7.3 节 handle_incoming_message）。
 *
 * @param verifySignature 验签函数，返回 boolean
 * @returns 处理结果
 */
export function handleIncomingMessage(
  env: MessageEnvelope,
  fromPeerId: string | undefined,
  ctx: RelayContext,
  verifySignature: (env: MessageEnvelope) => boolean,
): IncomingResult {
  // fromPeerId 用于上层转发时排除来源 peer，本函数仅做语义保留（文档 7.3 节）。
  void fromPeerId;
  const now = ctx.now ?? Date.now();

  // 重复消息直接丢弃
  if (ctx.dedup.has(env.messageId)) {
    return {
      duplicate: true,
      delivered: false,
      shouldRelay: false,
      trusted: false,
      expired: false,
    };
  }

  // 记录已见
  ctx.dedup.add(env.messageId, env.messageType, env.sourceId);

  const expired = isExpired(env, now);
  const trusted = verifySignature(env);

  let delivered = false;
  if (!expired && trusted && isForMe(env, ctx.myDeviceId)) {
    delivered = true;
  }

  // 过期消息不再送达也不转发
  if (expired) {
    return {
      duplicate: false,
      delivered: false,
      shouldRelay: false,
      trusted,
      expired: true,
    };
  }

  const relay = trusted && shouldRelay(env, ctx);

  return {
    duplicate: false,
    delivered,
    shouldRelay: relay,
    trusted,
    expired: false,
  };
}

/** 给中继上下文设置电量与优先级阈值的便捷工厂 */
export function makeRelayContext(
  myDeviceId: string,
  opts: {
    batteryLevel: number;
    relayEnabled: boolean;
    networkPoor?: boolean;
    dedup?: DedupStore;
  },
): RelayContext {
  return {
    myDeviceId,
    batteryLevel: opts.batteryLevel,
    relayEnabled: opts.relayEnabled,
    networkPoor: opts.networkPoor ?? false,
    dedup: opts.dedup ?? new DedupStore(),
  };
}

/** 文档 4.5.6 节语音优先级排序键（用于扩展比较） */
export function voicePriorityKey(env: MessageEnvelope): number {
  const order: Record<string, number> = {
    sos_voice: 0,
    sos: 1,
    safe: 2,
    group: 3,
    text: 4,
    voice: 5,
  };
  return order[env.messageType] ?? 9;
}

/** 排除发送方后选择转发目标 */
export function selectRelayTargets(
  connectedPeers: string[],
  excludePeerId?: string,
): string[] {
  return connectedPeers.filter((p) => p !== excludePeerId);
}

export type { Priority };
