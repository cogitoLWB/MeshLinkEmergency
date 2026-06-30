/**
 * MeshLink Emergency - 多跳 Mesh 演示
 *
 * 模拟文档场景：A 与 C 不在直连范围内，通过中继节点 B 转发消息。
 * 拓扑：  A ── B ── C
 *
 * 运行： npm run build && node dist/demo/multi-hop.js
 */
import { MeshEngine } from '../engine/mesh-engine.js';
import {
  InProcessEndpoint,
  InProcessTransportHub,
} from '../engine/in-process-transport.js';

function createNode(hub: InProcessTransportHub, name: string) {
  const transport = new InProcessEndpoint(hub, name);
  const engine = new MeshEngine({
    deviceId: name,
    transport,
    relayEnabled: true,
    batteryLevel: 85,
  });
  engine.onMessage((env) => {
    const payload = JSON.parse(env.payload);
    console.log(
      `  [${name}] 收到 ${env.messageType} ` +
        `(来自 ${env.sourceId}, hop=${env.hopCount}, ttl=${env.ttl}): ` +
        `"${payload.content ?? payload.sosType ?? ''}"`,
    );
  });
  return engine;
}

function link(a: MeshEngine, b: MeshEngine) {
  const an = (a as any).deviceId as string;
  const bn = (b as any).deviceId as string;
  a.connect(bn);
  b.connect(an);
}

async function main() {
  const hub = new InProcessTransportHub();
  const A = createNode(hub, 'A');
  const B = createNode(hub, 'B');
  const C = createNode(hub, 'C');

  // 互信公钥（TOFU）
  for (const x of [A, B, C]) {
    for (const y of [A, B, C]) {
      if (x !== y) x.trustPublicKey((y as any).deviceId, y.publicKeyB64);
    }
  }

  A.startScanning();
  B.startScanning();
  C.startScanning();
  link(A, B);
  link(B, C);

  console.log('\n=== 场景 1：A 发送广播文字，经 B 中继到 C ===');
  await A.sendMessage({ type: 'text', content: '我在3号门附近，有人吗？' });

  console.log('\n=== 场景 2：A 发送 SOS 求助（critical，全网转发）===');
  await A.sendMessage({
    type: 'sos',
    sosType: 'injured',
    content: '有人受伤，需要帮助',
    location: { lat: 31.2304, lng: 121.4737, accuracy: 30 },
  });

  console.log('\n=== 场景 3：C 报平安，经 B 中继到 A ===');
  await C.sendMessage({ type: 'safe', content: '我安全' });

  console.log('\n=== 场景 4：B 电量降到 10% 后，普通语音不再转发，SOS 语音仍转发 ===');
  B.setBatteryLevel(10);
  await A.sendMessage({
    type: 'voice',
    audioPayload: 'AAAA',
    durationMs: 5000,
    sizeBytes: 5000,
  });
  console.log('  (普通语音不应到达 C)');
  await A.sendMessage({
    type: 'sos_voice',
    sosType: 'trapped',
    audioPayload: 'BBBB',
    durationMs: 8000,
    sizeBytes: 8000,
  });

  console.log('\n=== 状态 ===');
  console.log('  A powerMode:', A.powerMode());
  console.log('  B powerMode:', B.powerMode(), '(电量10%)');
  console.log('  C 已连接 peers:', C.listConnectedPeers());

  A.close();
  B.close();
  C.close();
}

main().catch((e) => {
  console.error(e);
  process.exit(1);
});
