/**
 * 消息去重缓存（文档 4.3 / 7.3 节 seen_message_ids）
 *
 * 内存 LRU + 过期清理。SOS 与普通消息缓存时长不同。
 */
import { TTL_CACHE_MS, type MessageType } from '../protocol/constants.js';

interface SeenEntry {
  messageId: string;
  firstSeenAt: number;
  sourceId?: string;
  expiresAt: number;
}

/**
 * 去重存储。提供 has/add/cleanup，以及大小统计。
 * TTL 取该消息类型对应的 TTL_CACHE_MS。
 */
export class DedupStore {
  private store = new Map<string, SeenEntry>();
  private gcIntervalMs: number;
  private lastGc = 0;

  constructor(gcIntervalMs = 60_000) {
    this.gcIntervalMs = gcIntervalMs;
  }

  /** 是否已见过该消息 */
  has(messageId: string): boolean {
    this.maybeGc();
    const e = this.store.get(messageId);
    if (!e) return false;
    if (e.expiresAt < Date.now()) {
      this.store.delete(messageId);
      return false;
    }
    return true;
  }

  /** 记录一条已见消息 */
  add(
    messageId: string,
    messageType: MessageType,
    sourceId?: string,
    now = Date.now(),
  ): void {
    const ttl = TTL_CACHE_MS[messageType] ?? TTL_CACHE_MS.text;
    this.store.set(messageId, {
      messageId,
      firstSeenAt: now,
      sourceId,
      expiresAt: now + ttl,
    });
  }

  /** 若未见则记录并返回 true；已见返回 false */
  markSeen(
    messageId: string,
    messageType: MessageType,
    sourceId?: string,
  ): boolean {
    if (this.has(messageId)) return false;
    this.add(messageId, messageType, sourceId);
    return true;
  }

  /** 当前缓存条目数 */
  size(): number {
    return this.store.size;
  }

  /** 清理过期条目 */
  cleanup(now = Date.now()): number {
    let removed = 0;
    for (const [id, e] of this.store) {
      if (e.expiresAt < now) {
        this.store.delete(id);
        removed++;
      }
    }
    this.lastGc = now;
    return removed;
  }

  /** 按周期触发清理 */
  private maybeGc(): void {
    const now = Date.now();
    if (now - this.lastGc > this.gcIntervalMs) {
      this.cleanup(now);
    }
  }

  /** 清空（测试用） */
  clear(): void {
    this.store.clear();
  }
}
