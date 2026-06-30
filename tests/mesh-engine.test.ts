import { describe, it, expect } from 'vitest';
import { MeshEngine } from '../src/engine/mesh-engine.js';
import {
  InProcessEndpoint,
  InProcessTransportHub,
} from '../src/engine/in-process-transport.js';

/**
 * 用 InProcessTransport 构造一个小型 Mesh 拓扑，验证：
 *   - 设备互相发现
 *   - 直连点对点消息
 *   - 多跳转发 A -> B -> C（A 与 C 不直连）
 *   - TTL 跨跳递减
 *   - 去重避免环路
 *   - SOS 在低电量/关闭中继时仍转发
 */

interface Node {
  id: string;
  engine: MeshEngine;
  received: any[];
}

function createNode(hub: InProcessTransportHub, id: string): Node {
  const transport = new InProcessEndpoint(hub, id);
  const engine = new MeshEngine({
    deviceId: id,
    transport,
    relayEnabled: true,
    batteryLevel: 90,
  });
  const received: any[] = [];
  engine.onMessage((env) => received.push(env));
  return { id, engine, received };
}

/** 双向连接两个节点（模拟已建立 P2P 连接） */
function link(a: Node, b: Node) {
  a.engine.connect(b.id);
  b.engine.connect(a.id);
}

describe('MeshEngine 端到端：设备发现', () => {
  it('扫描中的设备互相发现', () => {
    const hub = new InProcessTransportHub();
    const a = createNode(hub, 'A');
    const b = createNode(hub, 'B');

    const foundByA: string[] = [];
    const foundByB: string[] = [];
    a.engine.onPeerFound((p) => foundByA.push(p.peerId));
    b.engine.onPeerFound((p) => foundByB.push(p.peerId));

    a.engine.startScanning();
    b.engine.startScanning();

    // 双向对称发现（即使 A 先于 B 开始广播）
    expect(foundByA).toContain('B');
    expect(foundByB).toContain('A');
    a.engine.close();
    b.engine.close();
  });

  it('停止扫描后 peer lost', () => {
    const hub = new InProcessTransportHub();
    const a = createNode(hub, 'A');
    const b = createNode(hub, 'B');
    const lost: string[] = [];
    a.engine.onPeerLost((id) => lost.push(id));
    a.engine.startScanning();
    b.engine.startScanning();
    b.engine.stopScanning(); // B 停止广播 -> A 收到 lost
    expect(lost).toContain('B');
    a.engine.close();
    b.engine.close();
  });
});

describe('MeshEngine 端到端：直连消息', () => {
  it('A 向广播频道发文字，B 收到', async () => {
    const hub = new InProcessTransportHub();
    const a = createNode(hub, 'A');
    const b = createNode(hub, 'B');
    a.engine.trustPublicKey('B', b.engine.publicKeyB64);
    b.engine.trustPublicKey('A', a.engine.publicKeyB64);

    a.engine.startScanning();
    b.engine.startScanning();
    link(a, b);

    const res = await a.engine.sendMessage({
      type: 'text',
      content: '我在3号门附近',
    });
    expect(res.status).toBe('sent');
    expect(b.received).toHaveLength(1);
    expect(JSON.parse(b.received[0].payload).content).toBe('我在3号门附近');
    // A 不应收到自己的广播
    expect(a.received).toHaveLength(0);
    a.engine.close();
    b.engine.close();
  });

  it('未连接时状态为 queued', async () => {
    const hub = new InProcessTransportHub();
    const a = createNode(hub, 'A');
    a.engine.startScanning();
    const res = await a.engine.sendMessage({ type: 'text', content: 'x' });
    expect(res.status).toBe('queued');
    expect(res.sentPeers).toEqual([]);
    a.engine.close();
  });
});

describe('MeshEngine 端到端：多跳转发', () => {
  it('A -> B -> C：C 不与 A 直连也能收到', async () => {
    const hub = new InProcessTransportHub();
    const a = createNode(hub, 'A');
    const b = createNode(hub, 'B');
    const c = createNode(hub, 'C');

    // 互相信任公钥
    for (const n of [a, b, c]) {
      for (const other of [a, b, c]) {
        if (n !== other) n.engine.trustPublicKey(other.id, other.engine.publicKeyB64);
      }
    }

    a.engine.startScanning();
    b.engine.startScanning();
    c.engine.startScanning();

    // 拓扑：A—B—C （A 与 C 不直连）
    link(a, b);
    link(b, c);

    await a.engine.sendMessage({
      type: 'text',
      content: 'multi-hop hello',
    });

    // B 与 C 都应收到
    expect(b.received).toHaveLength(1);
    expect(c.received).toHaveLength(1);
    expect(JSON.parse(c.received[0].payload).content).toBe('multi-hop hello');
    // A 不收到自己
    expect(a.received).toHaveLength(0);
    a.engine.close();
    b.engine.close();
    c.engine.close();
  });

  it('TTL 跨跳递减：C 收到的 hopCount=1', async () => {
    const hub = new InProcessTransportHub();
    const a = createNode(hub, 'A');
    const b = createNode(hub, 'B');
    const c = createNode(hub, 'C');
    for (const n of [a, b, c])
      for (const o of [a, b, c])
        if (n !== o) n.engine.trustPublicKey(o.id, o.engine.publicKeyB64);

    a.engine.startScanning();
    b.engine.startScanning();
    c.engine.startScanning();
    link(a, b);
    link(b, c);

    await a.engine.sendMessage({ type: 'text', content: 'x' });
    expect(c.received[0].hopCount).toBe(1);
    expect(c.received[0].ttl).toBe(5); // 6 -> 5 after one relay
    a.engine.close();
    b.engine.close();
    c.engine.close();
  });

  it('去重防止消息环路重复送达', async () => {
    const hub = new InProcessTransportHub();
    const a = createNode(hub, 'A');
    const b = createNode(hub, 'B');
    for (const n of [a, b])
      for (const o of [a, b])
        if (n !== o) n.engine.trustPublicKey(o.id, o.engine.publicKeyB64);

    a.engine.startScanning();
    b.engine.startScanning();
    link(a, b);

    await a.engine.sendMessage({ type: 'text', content: 'once' });
    // 即使 B 转发回 A，A 也只在自己发时已标记，B 只收到 1 次
    expect(b.received).toHaveLength(1);
    a.engine.close();
    b.engine.close();
  });
});

describe('MeshEngine 端到端：SOS 优先与低电量策略', () => {
  it('B 关闭中继后，普通消息不转发，但 SOS 仍转发', async () => {
    const hub = new InProcessTransportHub();
    const a = createNode(hub, 'A');
    const b = createNode(hub, 'B');
    const c = createNode(hub, 'C');
    for (const n of [a, b, c])
      for (const o of [a, b, c])
        if (n !== o) n.engine.trustPublicKey(o.id, o.engine.publicKeyB64);

    a.engine.startScanning();
    b.engine.startScanning();
    c.engine.startScanning();
    link(a, b);
    link(b, c);

    // B 关闭中继
    b.engine.setRelayEnabled(false);

    // 普通消息：C 不应收到（B 不转发）
    await a.engine.sendMessage({ type: 'text', content: 'normal' });
    expect(b.received).toHaveLength(1); // B 直接收
    expect(c.received).toHaveLength(0);

    // SOS：即使 B 关闭中继也应转发（文档 7.3 / shouldRelay）
    await a.engine.sendMessage({
      type: 'sos',
      sosType: 'injured',
      content: '受伤需要帮助',
    });
    expect(c.received.some((e) => e.messageType === 'sos')).toBe(true);
    a.engine.close();
    b.engine.close();
    c.engine.close();
  });

  it('低电量(<15%)时普通语音不转发，SOS 语音转发', async () => {
    const hub = new InProcessTransportHub();
    const a = createNode(hub, 'A');
    const b = createNode(hub, 'B');
    const c = createNode(hub, 'C');
    for (const n of [a, b, c])
      for (const o of [a, b, c])
        if (n !== o) n.engine.trustPublicKey(o.id, o.engine.publicKeyB64);

    a.engine.startScanning();
    b.engine.startScanning();
    c.engine.startScanning();
    link(a, b);
    link(b, c);

    b.engine.setBatteryLevel(10); // 极限省电

    await a.engine.sendMessage({
      type: 'voice',
      audioPayload: 'AAAA',
      durationMs: 5000,
      sizeBytes: 5000,
    });
    // 普通语音不应转发到 C
    expect(c.received.some((e) => e.messageType === 'voice')).toBe(false);

    await a.engine.sendMessage({
      type: 'sos_voice',
      sosType: 'trapped',
      audioPayload: 'BBBB',
      durationMs: 8000,
      sizeBytes: 8000,
    });
    expect(c.received.some((e) => e.messageType === 'sos_voice')).toBe(true);

    a.engine.close();
    b.engine.close();
    c.engine.close();
  });
});

describe('MeshEngine 端到端：报平安与电量状态', () => {
  it('报平安消息送达，powerMode 随电量变化', async () => {
    const hub = new InProcessTransportHub();
    const a = createNode(hub, 'A');
    const b = createNode(hub, 'B');
    a.engine.trustPublicKey('B', b.engine.publicKeyB64);
    b.engine.trustPublicKey('A', a.engine.publicKeyB64);
    a.engine.startScanning();
    b.engine.startScanning();
    link(a, b);

    await a.engine.sendMessage({ type: 'safe', content: '我安全' });
    expect(b.received.some((e) => e.messageType === 'safe')).toBe(true);

    a.engine.setBatteryLevel(10);
    expect(a.engine.powerMode()).toBe('extreme');
    a.engine.setBatteryLevel(80);
    expect(a.engine.powerMode()).toBe('relay');
    a.engine.close();
    b.engine.close();
  });
});
