import { describe, it, expect } from 'vitest';
import {
  buildEnvelope,
  envelopeForRelay,
} from '../src/protocol/envelope.js';
import {
  handleIncomingMessage,
  makeRelayContext,
  selectRelayTargets,
  shouldRelay,
} from '../src/mesh/router.js';
import { DedupStore } from '../src/mesh/dedup.js';
import { DEFAULT_TTL } from '../src/protocol/constants.js';

function mkEnv(opts: {
  type?: any;
  ttl?: number;
  priority?: any;
  destinationId?: string;
  createdAt?: number;
  expiresAt?: number;
  sourceId?: string;
}) {
  return buildEnvelope({
    sourceId: opts.sourceId ?? 'src',
    destinationId: opts.destinationId,
    messageType: opts.type ?? 'text',
    priority: opts.priority,
    ttl: opts.ttl ?? DEFAULT_TTL,
    createdAt: opts.createdAt,
    expiresAt: opts.expiresAt,
    payload: { type: 'text', content: 'x', timestamp: 0 },
  });
}

const trustAll = () => true;

describe('shouldRelay 规则（文档 7.3 节）', () => {
  it('ttl<=0 不转发', () => {
    const ctx = makeRelayContext('me', { batteryLevel: 80, relayEnabled: true });
    const env = mkEnv({ ttl: 0 });
    expect(shouldRelay(env, ctx)).toBe(false);
  });

  it('已过期不转发', () => {
    const ctx = makeRelayContext('me', { batteryLevel: 80, relayEnabled: true });
    const env = mkEnv({ expiresAt: Date.now() - 1000 });
    expect(shouldRelay(env, ctx)).toBe(false);
  });

  it('电量<15% 且非 critical 不转发', () => {
    const ctx = makeRelayContext('me', { batteryLevel: 10, relayEnabled: true });
    expect(shouldRelay(mkEnv({ type: 'text' }), ctx)).toBe(false);
    // SOS 即使低电量也转发
    expect(shouldRelay(mkEnv({ type: 'sos' }), ctx)).toBe(true);
  });

  it('SOS 始终转发，即使 relayEnabled=false', () => {
    const ctx = makeRelayContext('me', { batteryLevel: 80, relayEnabled: false });
    expect(shouldRelay(mkEnv({ type: 'sos' }), ctx)).toBe(true);
    expect(shouldRelay(mkEnv({ type: 'sos_voice' }), ctx)).toBe(true);
  });

  it('普通语音在弱连接下不转发', () => {
    const ctx = makeRelayContext('me', {
      batteryLevel: 80,
      relayEnabled: true,
      networkPoor: true,
    });
    expect(shouldRelay(mkEnv({ type: 'voice' }), ctx)).toBe(false);
    expect(shouldRelay(mkEnv({ type: 'text' }), ctx)).toBe(true);
  });

  it('relayEnabled=false 时普通消息不转发', () => {
    const ctx = makeRelayContext('me', { batteryLevel: 80, relayEnabled: false });
    expect(shouldRelay(mkEnv({ type: 'text' }), ctx)).toBe(false);
  });
});

describe('handleIncomingMessage（文档 7.3 节伪代码）', () => {
  it('重复消息被丢弃', () => {
    const dedup = new DedupStore();
    const ctx = makeRelayContext('me', {
      batteryLevel: 80,
      relayEnabled: true,
      dedup,
    });
    const env = mkEnv({ destinationId: 'me' });
    const r1 = handleIncomingMessage(env, 'peer', ctx, trustAll);
    const r2 = handleIncomingMessage(env, 'peer', ctx, trustAll);
    expect(r1.duplicate).toBe(false);
    expect(r1.delivered).toBe(true);
    expect(r2.duplicate).toBe(true);
    expect(r2.delivered).toBe(false);
  });

  it('签名不可信时不送达也不转发', () => {
    const ctx = makeRelayContext('me', { batteryLevel: 80, relayEnabled: true });
    const env = mkEnv({ destinationId: 'me' });
    const r = handleIncomingMessage(env, 'peer', ctx, () => false);
    expect(r.trusted).toBe(false);
    expect(r.delivered).toBe(false);
    expect(r.shouldRelay).toBe(false);
  });

  it('广播消息发给我则送达，且符合转发条件则转发', () => {
    const ctx = makeRelayContext('me', { batteryLevel: 80, relayEnabled: true });
    const env = mkEnv({}); // broadcast
    const r = handleIncomingMessage(env, 'peer', ctx, trustAll);
    expect(r.delivered).toBe(true);
    expect(r.shouldRelay).toBe(true);
  });

  it('过期消息不送达不转发', () => {
    const ctx = makeRelayContext('me', { batteryLevel: 80, relayEnabled: true });
    const env = mkEnv({
      destinationId: 'me',
      createdAt: Date.now() - 10000,
      expiresAt: Date.now() - 1000,
    });
    const r = handleIncomingMessage(env, 'peer', ctx, trustAll);
    expect(r.expired).toBe(true);
    expect(r.delivered).toBe(false);
    expect(r.shouldRelay).toBe(false);
  });
});

describe('selectRelayTargets', () => {
  it('排除来源 peer', () => {
    const peers = ['a', 'b', 'c'];
    expect(selectRelayTargets(peers, 'b')).toEqual(['a', 'c']);
    expect(selectRelayTargets(peers, undefined)).toEqual(['a', 'b', 'c']);
  });
});

describe('DedupStore', () => {
  it('不同类型 TTL 不同（SOS 比 text 久）', () => {
    const d = new DedupStore();
    d.add('m1', 'text', 'src');
    d.add('m2', 'sos', 'src');
    expect(d.has('m1')).toBe(true);
    expect(d.has('m2')).toBe(true);
    // 手动过期 text
    expect(d.cleanup(Date.now() + 31 * 60 * 1000)).toBeGreaterThanOrEqual(1);
    // SOS 仍存在
    expect(d.has('m2')).toBe(true);
  });

  it('markSeen 幂等', () => {
    const d = new DedupStore();
    expect(d.markSeen('x', 'text', 's')).toBe(true);
    expect(d.markSeen('x', 'text', 's')).toBe(false);
  });
});

describe('转发链：ttl 逐跳递减', () => {
  it('每跳 ttl-1 hopCount+1', () => {
    let env = mkEnv({ ttl: 6 });
    for (let i = 0; i < 6; i++) {
      env = envelopeForRelay(env);
    }
    expect(env.ttl).toBe(0);
    expect(env.hopCount).toBe(6);
  });
});
