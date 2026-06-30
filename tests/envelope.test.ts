import { describe, it, expect } from 'vitest';
import {
  buildEnvelope,
  canonicalSigningInput,
  defaultPriorityFor,
  envelopeForRelay,
  isExpired,
  isForMe,
  serializeEnvelope,
  deserializeEnvelope,
} from '../src/protocol/envelope.js';
import {
  DEFAULT_TTL,
  PROTOCOL_VERSION,
  TTL_CACHE_MS,
} from '../src/protocol/constants.js';
import {
  generateKeyPair,
  sign,
  verify,
  toBase64,
} from '../src/identity/crypto.js';

describe('envelope 构建', () => {
  it('默认 TTL=6，广播目的地，无 group', () => {
    const env = buildEnvelope({
      sourceId: 'dev-a',
      messageType: 'text',
      payload: { type: 'text', content: 'hi', timestamp: 0 },
    });
    expect(env.version).toBe(PROTOCOL_VERSION);
    expect(env.ttl).toBe(DEFAULT_TTL);
    expect(env.hopCount).toBe(0);
    expect(env.destinationId).toBe('broadcast');
    expect(env.groupId).toBeUndefined();
    expect(env.priority).toBe(defaultPriorityFor('text'));
  });

  it('SOS 默认优先级 critical', () => {
    const env = buildEnvelope({
      sourceId: 'dev-a',
      messageType: 'sos',
      payload: {
        type: 'sos',
        sosType: 'injured',
        content: '受伤',
        timestamp: 0,
      },
    });
    expect(env.priority).toBe('critical');
    expect(env.expiresAt - env.createdAt).toBe(TTL_CACHE_MS.sos);
  });

  it('序列化/反序列化往返一致', () => {
    const env = buildEnvelope({
      sourceId: 'dev-a',
      messageType: 'safe',
      payload: { type: 'safe', content: '我安全', locationSharing: 'approximate', timestamp: 0 },
    });
    const raw = serializeEnvelope(env);
    const back = deserializeEnvelope(raw);
    expect(back.messageId).toBe(env.messageId);
    expect(back.payload).toBe(env.payload);
  });

  it('转发后 ttl-1, hopCount+1，payload/signature 不变', () => {
    const env = buildEnvelope({
      sourceId: 'dev-a',
      messageType: 'text',
      ttl: 6,
      payload: { type: 'text', content: 'x', timestamp: 0 },
    });
    env.signature = 'sig';
    const relayed = envelopeForRelay(env);
    expect(relayed.ttl).toBe(5);
    expect(relayed.hopCount).toBe(1);
    expect(relayed.payload).toBe(env.payload);
    expect(relayed.signature).toBe('sig');
    expect(env.messageId).toBe(relayed.messageId); // 原始字段不变
  });

  it('ttl 降到 0 时不再为负', () => {
    const env = buildEnvelope({
      sourceId: 'dev-a',
      messageType: 'text',
      ttl: 0,
      payload: { type: 'text', content: 'x', timestamp: 0 },
    });
    expect(envelopeForRelay(env).ttl).toBe(0);
  });

  it('isExpired / isForMe', () => {
    const now = 1_000_000;
    const env = buildEnvelope({
      sourceId: 'a',
      messageType: 'text',
      createdAt: now - 1000,
      expiresAt: now - 1,
      payload: { type: 'text', content: 'x', timestamp: now },
    });
    expect(isExpired(env, now)).toBe(true);

    const fresh = buildEnvelope({
      sourceId: 'a',
      destinationId: 'dev-b',
      messageType: 'text',
      payload: { type: 'text', content: 'x', timestamp: now },
    });
    expect(isForMe(fresh, 'dev-b')).toBe(true);
    expect(isForMe(fresh, 'dev-c')).toBe(false);

    const broadcast = buildEnvelope({
      sourceId: 'a',
      messageType: 'text',
      payload: { type: 'text', content: 'x', timestamp: now },
    });
    expect(isForMe(broadcast, 'anyone')).toBe(true);
  });
});

describe('Ed25519 签名', () => {
  it('签名可验证，篡改后失败', () => {
    const kp = generateKeyPair();
    const pubB64 = toBase64(kp.publicKey);
    const env = buildEnvelope({
      sourceId: 'dev-a',
      messageType: 'sos',
      payload: { type: 'sos', sosType: 'trapped', content: '被困', timestamp: 0 },
    });
    const sig = sign(canonicalSigningInput(env), kp.secretKey);
    env.signature = sig;
    expect(verify(canonicalSigningInput(env), sig, pubB64)).toBe(true);

    // 篡改 payload
    const tampered = { ...env, payload: JSON.stringify({ type: 'sos', sosType: 'other', content: 'fake', timestamp: 0 }) };
    expect(verify(canonicalSigningInput(tampered), sig, pubB64)).toBe(false);
  });

  it('签名域稳定（key 排序）', () => {
    const env1 = buildEnvelope({
      sourceId: 'a',
      messageType: 'text',
      createdAt: 100,
      payload: { type: 'text', content: 'x', timestamp: 100 },
    });
    // 手动构造同内容但 key 顺序不同的对象
    const env2 = {
      ttl: env1.ttl,
      version: env1.version,
      messageId: env1.messageId,
      sourceId: env1.sourceId,
      destinationId: env1.destinationId,
      messageType: env1.messageType,
      priority: env1.priority,
      createdAt: env1.createdAt,
      expiresAt: env1.expiresAt,
      hopCount: env1.hopCount,
      encryption: env1.encryption,
      payload: env1.payload,
    } as typeof env1;
    expect(canonicalSigningInput(env1)).toBe(canonicalSigningInput(env2));
  });
});
