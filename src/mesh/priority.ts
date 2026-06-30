/**
 * 消息优先级队列（文档 7.2 节）
 *
 * 优先级顺序：critical > high > normal > low
 * 同优先级按 createdAt 升序（先到先发）。
 *
 * 文档 4.5.6 节语音优先级：
 *   SOS 语音 > SOS 文字 > 报平安 > 家庭文字 > 普通文字 > 普通语音
 */
import { PRIORITY_WEIGHT, type Priority } from '../protocol/constants.js';
import type { MessageEnvelope } from '../models/message.js';

export function priorityWeight(p: Priority): number {
  return PRIORITY_WEIGHT[p];
}

/**
 * 比较两条消息的发送先后。
 * 返回负数表示 a 先发。
 */
export function comparePriority(
  a: MessageEnvelope,
  b: MessageEnvelope,
): number {
  const w = priorityWeight(a.priority) - priorityWeight(b.priority);
  if (w !== 0) return w;
  return a.createdAt - b.createdAt;
}

/**
 * 简单优先级队列：入队时保持按 comparePriority 排序。
 * 适合 MVP 队列规模不大的场景。
 */
export class PrioritySendQueue {
  private items: MessageEnvelope[] = [];

  enqueue(env: MessageEnvelope): void {
    // 插入排序保持顺序
    let i = 0;
    while (
      i < this.items.length &&
      comparePriority(this.items[i], env) <= 0
    ) {
      i++;
    }
    this.items.splice(i, 0, env);
  }

  dequeue(): MessageEnvelope | undefined {
    return this.items.shift();
  }

  peek(): MessageEnvelope | undefined {
    return this.items[0];
  }

  get length(): number {
    return this.items.length;
  }

  toArray(): MessageEnvelope[] {
    return [...this.items];
  }

  clear(): void {
    this.items = [];
  }
}
