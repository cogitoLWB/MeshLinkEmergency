import { describe, it, expect } from 'vitest';
import {
  PrioritySendQueue,
  comparePriority,
} from '../src/mesh/priority.js';
import { buildEnvelope } from '../src/protocol/envelope.js';

function env(priority: any, createdAt: number) {
  return buildEnvelope({
    sourceId: 'a',
    messageType: 'text',
    priority,
    createdAt,
    payload: { type: 'text', content: 'x', timestamp: createdAt },
  });
}

describe('优先级排序（文档 7.2 / 4.5.6 节）', () => {
  it('critical > high > normal > low', () => {
    expect(
      comparePriority(env('critical', 100), env('high', 100)),
    ).toBeLessThan(0);
    expect(
      comparePriority(env('high', 100), env('normal', 100)),
    ).toBeLessThan(0);
    expect(
      comparePriority(env('normal', 100), env('low', 100)),
    ).toBeLessThan(0);
  });

  it('同优先级按 createdAt 升序', () => {
    expect(
      comparePriority(env('normal', 50), env('normal', 100)),
    ).toBeLessThan(0);
  });

  it('PrioritySendQueue 出队顺序正确', () => {
    const q = new PrioritySendQueue();
    q.enqueue(env('normal', 100));
    q.enqueue(env('critical', 200));
    q.enqueue(env('low', 50));
    q.enqueue(env('high', 150));
    q.enqueue(env('critical', 10));

    const order = q.toArray().map((e) => e.priority);
    expect(order).toEqual(['critical', 'critical', 'high', 'normal', 'low']);
    // 两条 critical 中 createdAt=10 先出
    expect(q.dequeue()?.createdAt).toBe(10);
    expect(q.dequeue()?.createdAt).toBe(200);
  });
});
