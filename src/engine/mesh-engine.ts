/**
 * MeshEngine - 通信引擎（文档 8.4 节 MeshEngine 接口）
 *
 * 实现能力：
 *   - startScanning / stopScanning
 *   - connect / disconnect
 *   - sendMessage（带签名、入队、TTL、转发）
 *   - onMessage / onPeerFound / onPeerLost 回调
 *   - 入站消息处理（去重、验签、送达、转发）
 *
 * 由于沙箱环境无真实 BLE/Nearby 能力，使用 InProcessTransport
 * 模拟物理链路：多个引擎实例注册到同一 transport 即可互相发现与转发，
 * 从而可对多跳 Mesh 逻辑做端到端验证。
 *
 * 该引擎是平台无关的核心层；Flutter/原生端通过 MethodChannel 桥接
 * 真实 BLE / Nearby / Multipeer / NFC 时，只需替换 transport 实现。
 */
import { v4 as uuidv4 } from 'uuid';
import {
  BATTERY_RELAY_HIGH,
  BATTERY_RELAY_LOW,
  BATTERY_RELAY_MID,
  type DeviceCapability,
} from '../protocol/constants.js';
import {
  buildEnvelope,
  canonicalSigningInput,
  envelopeForRelay,
} from '../protocol/envelope.js';
import { DedupStore } from '../mesh/dedup.js';
import {
  handleIncomingMessage,
  makeRelayContext,
  selectRelayTargets,
} from '../mesh/router.js';
import {
  buildAdvertisement,
  fromBase64,
  generateKeyPair,
  rotateEphemeralIdentity,
  sign,
  toBase64,
  verify,
  type KeyPair,
} from '../identity/crypto.js';
import type {
  DeviceAdvertisement,
  EphemeralIdentity,
} from '../models/identity.js';
import type {
  CreateMessageInput,
  MessageEnvelope,
  MessagePayload,
  SendMessageResult,
} from '../models/message.js';
import type { PeerInfo } from '../models/peer.js';
import { MeshDatabase } from '../storage/database.js';
import {
  MessageRepository,
  PeerRepository,
  RelayLogRepository,
} from '../storage/repository.js';

/* ----------------- Transport 抽象 ----------------- */

/**
 * 链路传输层抽象。真实环境由原生 BLE/Nearby 实现；
 * 测试环境用 InProcessTransport。
 */
export interface MeshTransport {
  /** 开始广播本机广告 */
  startAdvertising(ad: DeviceAdvertisement): void;
  stopAdvertising(): void;
  /** 开始扫描，发现/丢失设备时回调 */
  startScanning(
    onFound: (peer: PeerInfo) => void,
    onLost: (peerId: string) => void,
  ): void;
  stopScanning(): void;
  /** 向指定 peer 发送一条已序列化 Envelope */
  send(peerId: string, raw: string): void;
  /** 注册入站回调 */
  onReceive(cb: (fromPeerId: string, raw: string) => void): void;
}

/* ----------------- 引擎配置 ----------------- */

export interface MeshEngineOptions {
  /** 设备显示名 */
  deviceName?: string;
  /** 数据库路径，默认内存 */
  dbPath?: string | ':memory:';
  /** 传输层 */
  transport: MeshTransport;
  /** 是否开启中继，默认 true */
  relayEnabled?: boolean;
  /** 初始电量百分比 */
  batteryLevel?: number;
  /** 能力声明 */
  capabilities?: DeviceCapability[];
  /** 注入密钥对（测试用），否则自动生成 */
  keyPair?: KeyPair;
  /** 自定义设备 ID */
  deviceId?: string;
}

/* ----------------- MeshEngine ----------------- */

export class MeshEngine {
  readonly deviceId: string;
  readonly publicKeyB64: string;
  private readonly secretKey: Uint8Array;
  private readonly transport: MeshTransport;
  private readonly db: MeshDatabase;
  private readonly msgRepo: MessageRepository;
  private readonly peerRepo: PeerRepository;
  private readonly relayRepo: RelayLogRepository;
  private readonly dedup: DedupStore;

  private ephemeral: EphemeralIdentity;
  private advertisement: DeviceAdvertisement | null = null;
  private scanning = false;
  private advertising = false;

  private relayEnabled: boolean;
  private batteryLevel: number;
  private networkPoor = false;
  private readonly capabilities: DeviceCapability[];

  private messageHandlers = new Set<(env: MessageEnvelope) => void>();
  private peerFoundHandlers = new Set<(peer: PeerInfo) => void>();
  private peerLostHandlers = new Set<(peerId: string) => void>();

  /** 已连接的 peerId 集合 */
  private connectedPeers = new Set<string>();
  /** 已发现的 peer 信息缓存 */
  private peers = new Map<string, PeerInfo>();
  /** 已信任的设备公钥表（deviceId -> base64 公钥），TOFU 模型 */
  private trustedPublicKeys = new Map<string, string>();

  constructor(opts: MeshEngineOptions) {
    this.deviceId = opts.deviceId ?? uuidv4();
    const kp = opts.keyPair ?? generateKeyPair();
    this.secretKey = kp.secretKey;
    this.publicKeyB64 = toBase64(kp.publicKey);
    this.ephemeral = rotateEphemeralIdentity(kp.publicKey);

    this.transport = opts.transport;
    this.db = new MeshDatabase(opts.dbPath ?? ':memory:');
    this.db.init();
    this.msgRepo = new MessageRepository(this.db);
    this.peerRepo = new PeerRepository(this.db);
    this.relayRepo = new RelayLogRepository(this.db);

    this.dedup = new DedupStore();

    this.relayEnabled = opts.relayEnabled ?? true;
    this.batteryLevel = opts.batteryLevel ?? 100;
    this.capabilities = opts.capabilities ?? [
      'ble',
      'wifi',
      'relay',
      'voice',
      'nfc',
      'location',
    ];

    // 注册入站处理
    this.transport.onReceive((fromPeerId, raw) => {
      this.handleRawIncoming(fromPeerId, raw);
    });
  }

  /* ---------- 扫描与广播 ---------- */

  startScanning(): void {
    if (this.scanning) return;
    this.scanning = true;
    this.refreshAdvertisement();
    this.transport.startAdvertising(this.advertisement!);
    this.advertising = true;
    this.transport.startScanning(
      (peer) => this.handlePeerDiscovered(peer),
      (peerId) => this.handlePeerLost(peerId),
    );
  }

  stopScanning(): void {
    if (!this.scanning) return;
    this.scanning = false;
    this.transport.stopScanning();
    this.transport.stopAdvertising();
    this.advertising = false;
  }

  /** 轮换临时身份并刷新广播（文档 4.1 节） */
  rotateIdentity(): void {
    const pub = fromBase64(this.publicKeyB64);
    this.ephemeral = rotateEphemeralIdentity(pub);
    if (this.advertising) {
      this.refreshAdvertisement();
      this.transport.startAdvertising(this.advertisement!);
    }
  }

  private refreshAdvertisement(): void {
    this.advertisement = buildAdvertisement(
      this.ephemeral,
      this.batteryLevel,
      this.capabilities,
    );
  }

  /* ---------- 连接管理 ---------- */

  connect(peerId: string): void {
    this.connectedPeers.add(peerId);
  }

  disconnect(peerId: string): void {
    this.connectedPeers.delete(peerId);
  }

  /* ---------- 发送消息 ---------- */

  /**
   * 创建并发送一条消息（文档 8.1 / 8.2 节）。
   */
  async sendMessage(input: CreateMessageInput): Promise<SendMessageResult> {
    const env = this.createEnvelope(input);
    return this.dispatchEnvelope(env, undefined);
  }

  /** 仅构建并签名 Envelope，不发送（测试/转发用） */
  createEnvelope(input: CreateMessageInput): MessageEnvelope {
    const payload = buildPayload(input);
    const env = buildEnvelope({
      sourceId: this.deviceId,
      destinationId: input.destinationId ?? 'broadcast',
      groupId: input.groupId,
      messageType: input.type,
      priority: input.priority,
      payload,
    });
    // 签名
    const signingInput = canonicalSigningInput(env);
    env.signature = sign(signingInput, this.secretKey);
    return env;
  }

  /** 验证 Envelope 签名（公开，便于测试） */
  verifyEnvelopeSignature(env: MessageEnvelope, publicKeyB64: string): boolean {
    if (!env.signature) return true;
    return verify(canonicalSigningInput(env), env.signature, publicKeyB64);
  }

  /** 登记信任的设备公钥（TOFU，文档 4.9 节） */
  trustPublicKey(deviceId: string, publicKeyB64: string): void {
    this.trustedPublicKeys.set(deviceId, publicKeyB64);
  }

  /**
   * 将一条已签名 Envelope 发送给所有已连接 peer。
   * 返回发送状态。
   */
  private dispatchEnvelope(
    env: MessageEnvelope,
    excludePeer?: string,
  ): SendMessageResult {
    // 标记本机已见，避免环路回环时重复送达自己
    this.dedup.add(env.messageId, env.messageType, this.deviceId);
    // 本地持久化为 sent
    this.msgRepo.insert(env, 'sent');

    const targets = selectRelayTargets(
      [...this.connectedPeers],
      excludePeer,
    );
    if (targets.length === 0) {
      return { messageId: env.messageId, status: 'queued', sentPeers: [] };
    }

    const raw = JSON.stringify(env);
    let sent = 0;
    for (const peerId of targets) {
      try {
        this.transport.send(peerId, raw);
        sent++;
      } catch {
        // 单个 peer 发送失败不影响其它
      }
    }

    const status: SendMessageResult['status'] =
      sent === targets.length ? 'sent' : sent > 0 ? 'partially_sent' : 'failed';
    return { messageId: env.messageId, status, sentPeers: targets.slice(0, sent) };
  }

  /* ---------- 入站处理 ---------- */

  private handleRawIncoming(fromPeerId: string, raw: string): void {
    let env: MessageEnvelope;
    try {
      env = JSON.parse(raw) as MessageEnvelope;
    } catch {
      return;
    }
    if (env.version !== '1.0') return;

    const ctx = makeRelayContext(this.deviceId, {
      batteryLevel: this.batteryLevel,
      relayEnabled: this.relayEnabled,
      networkPoor: this.networkPoor,
      dedup: this.dedup,
    });

    const result = handleIncomingMessage(
      env,
      fromPeerId,
      ctx,
      (e) => this.verifyEnvelope(e),
    );

    if (result.duplicate || result.expired) return;

    // 记录转发日志
    this.relayRepo.insert({
      id: uuidv4(),
      message_id: env.messageId,
      from_peer_id: fromPeerId,
      to_peer_id: null,
      relay_status: result.shouldRelay ? 'will_relay' : 'no_relay',
      relay_at: Date.now(),
    });

    if (result.delivered) {
      // 持久化并通知上层
      this.msgRepo.insert(env, 'received', Date.now());
      for (const h of this.messageHandlers) {
        try {
          h(env);
        } catch {
          /* 忽略回调异常 */
        }
      }
    }

    if (result.shouldRelay) {
      const relayed = envelopeForRelay(env);
      this.dispatchEnvelope(relayed, fromPeerId);
    }
  }

  /** 验证 Envelope 签名；无签名视为匿名广播可信（文档 4.9 节） */
  private verifyEnvelope(env: MessageEnvelope): boolean {
    if (!env.signature) return true; // 匿名广播
    if (env.sourceId === this.deviceId) return true; // 自己发的
    const pub = this.trustedPublicKeys.get(env.sourceId);
    if (!pub) return false; // 未知来源签名不可信
    return verify(canonicalSigningInput(env), env.signature, pub);
  }

  /* ---------- peer 发现回调 ---------- */

  private handlePeerDiscovered(peer: PeerInfo): void {
    this.peers.set(peer.peerId, peer);
    this.peerRepo.upsertFromPeer(peer);
    for (const h of this.peerFoundHandlers) {
      try {
        h(peer);
      } catch {
        /* 忽略 */
      }
    }
  }

  private handlePeerLost(peerId: string): void {
    this.peers.delete(peerId);
    this.connectedPeers.delete(peerId);
    for (const h of this.peerLostHandlers) {
      try {
        h(peerId);
      } catch {
        /* 忽略 */
      }
    }
  }

  /* ---------- 状态查询 ---------- */

  get status(): {
    scanning: boolean;
    advertising: boolean;
    connectedCount: number;
    peerCount: number;
    batteryLevel: number;
    canRelay: boolean;
    relayEnabled: boolean;
  } {
    return {
      scanning: this.scanning,
      advertising: this.advertising,
      connectedCount: this.connectedPeers.size,
      peerCount: this.peers.size,
      batteryLevel: this.batteryLevel,
      canRelay: this.canRelayNow(),
      relayEnabled: this.relayEnabled,
    };
  }

  /** 文档 4.11 节电量策略：>60% 可中继，<15% 仅 SOS */
  canRelayNow(): boolean {
    if (!this.relayEnabled) return false;
    return this.batteryLevel >= BATTERY_RELAY_MID;
  }

  /** 当前省电模式（文档 4.11 节） */
  powerMode(): 'standard' | 'saving' | 'extreme' | 'low_battery' | 'relay' {
    if (this.batteryLevel >= BATTERY_RELAY_HIGH && this.relayEnabled)
      return 'relay';
    if (this.batteryLevel < BATTERY_RELAY_LOW) return 'extreme';
    if (this.batteryLevel < BATTERY_RELAY_MID) return 'low_battery';
    return this.relayEnabled ? 'standard' : 'saving';
  }

  setBatteryLevel(level: number): void {
    this.batteryLevel = Math.max(0, Math.min(100, level));
  }

  setRelayEnabled(enabled: boolean): void {
    this.relayEnabled = enabled;
  }

  setNetworkPoor(poor: boolean): void {
    this.networkPoor = poor;
  }

  listPeers(): PeerInfo[] {
    return [...this.peers.values()];
  }

  listConnectedPeers(): string[] {
    return [...this.connectedPeers];
  }

  /** 标记某 peer 为已连接（供 transport 发现后调用） */
  markConnected(peerId: string): void {
    this.connectedPeers.add(peerId);
  }

  /* ---------- 回调注册 ---------- */

  onMessage(cb: (env: MessageEnvelope) => void): void {
    this.messageHandlers.add(cb);
  }
  onPeerFound(cb: (peer: PeerInfo) => void): void {
    this.peerFoundHandlers.add(cb);
  }
  onPeerLost(cb: (peerId: string) => void): void {
    this.peerLostHandlers.add(cb);
  }

  /* ---------- 资源 ---------- */

  close(): void {
    this.stopScanning();
    this.db.close();
  }
}

/* ----------------- payload 构造 ----------------- */

/** 根据 CreateMessageInput 构造对应类型的 payload（文档 4.4 节） */
function buildPayload(input: CreateMessageInput): MessagePayload {
  const now = Date.now();
  switch (input.type) {
    case 'text':
      return {
        type: 'text',
        content: input.content ?? '',
        senderName: input.transcript,
        timestamp: now,
      };
    case 'voice':
      return {
        type: 'voice',
        audioCodec: 'opus' as const,
        durationMs: input.durationMs ?? 0,
        sizeBytes: input.sizeBytes ?? 0,
        audioPayload: input.audioPayload ?? '',
        transcript: input.transcript,
        timestamp: now,
      };
    case 'sos':
      return {
        type: 'sos',
        sosType: input.sosType ?? 'other',
        content: input.content ?? '',
        location: input.location,
        batteryLevel: input.batteryLevel,
        timestamp: now,
      };
    case 'sos_voice':
      return {
        type: 'sos_voice',
        sosType: input.sosType ?? 'other',
        audioCodec: 'opus' as const,
        durationMs: input.durationMs ?? 0,
        sizeBytes: input.sizeBytes ?? 0,
        audioPayload: input.audioPayload ?? '',
        location: input.location,
        batteryLevel: input.batteryLevel,
        timestamp: now,
      };
    case 'safe':
      return {
        type: 'safe',
        content: input.content ?? '我安全',
        locationSharing: input.locationSharing ?? 'approximate',
        batteryLevel: input.batteryLevel,
        location: input.location,
        timestamp: now,
      };
    case 'location':
      return {
        type: 'location',
        sharingMode: input.locationSharing ?? 'approximate',
        lat: input.location?.lat ?? 0,
        lng: input.location?.lng ?? 0,
        accuracy: input.location?.accuracy,
        source: input.location?.source,
        timestamp: now,
      };
    default:
      // system / group / ack / key_exchange / nfc_invite 等类型
      // 文档未定义独立 payload 结构，统一以最小结构承载。
      return {
        type: 'text',
        content: input.content ?? '',
        timestamp: now,
      } as MessagePayload;
  }
}
