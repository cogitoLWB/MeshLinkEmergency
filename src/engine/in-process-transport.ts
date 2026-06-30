/**
 * InProcessTransport - 进程内模拟链路层
 *
 * 用于在没有真实 BLE/Nearby 的环境（如沙箱、单元测试）中验证 Mesh 逻辑。
 * 多个 MeshEngine 注册到同一个 InProcessTransportHub 即可互相发现与转发。
 *
 * 真实环境由原生层实现 MeshTransport（BLE/Nearby/Multipeer/LAN）。
 */
import type { MeshTransport } from './mesh-engine.js';
import type { DeviceAdvertisement } from '../models/identity.js';
import type { PeerInfo } from '../models/peer.js';

/**
 * Hub 维护一组注册的 endpoint。每个 endpoint 对应一个 MeshEngine。
 * 发现基于 hub 内的广告广播：当某 endpoint 开始 advertising，
 * 其它 scanning 中的 endpoint 会收到 peerFound。
 */
export class InProcessTransportHub {
  private endpoints = new Map<string, InProcessEndpoint>();
  /** 当前正在广播的端点及其广告 */
  private advertisers = new Map<string, { ep: InProcessEndpoint; ad: DeviceAdvertisement }>();

  register(ep: InProcessEndpoint): void {
    this.endpoints.set(ep.id, ep);
  }

  unregister(id: string): void {
    this.endpoints.delete(id);
    this.advertisers.delete(id);
  }

  get(id: string): InProcessEndpoint | undefined {
    return this.endpoints.get(id);
  }

  /** 某端点开始广播：登记并通知所有扫描中的端点 */
  announceAdvertising(advertiser: InProcessEndpoint, ad: DeviceAdvertisement): void {
    this.advertisers.set(advertiser.id, { ep: advertiser, ad });
    for (const ep of this.endpoints.values()) {
      if (ep.id === advertiser.id) continue;
      if (!ep.scanning) continue;
      ep.notifyFound(advertiser, ad);
    }
  }

  /** 某端点停止广播：通知所有扫描中的端点 lost */
  announceStopAdvertising(advertiser: InProcessEndpoint): void {
    this.advertisers.delete(advertiser.id);
    for (const ep of this.endpoints.values()) {
      if (ep.id === advertiser.id) continue;
      if (!ep.scanning) continue;
      ep.notifyLost(advertiser.id);
    }
  }

  /** 返回当前所有正在广播的端点（供新扫描者发现既有广告） */
  listAdvertisers(excludeId?: string): Array<{ ep: InProcessEndpoint; ad: DeviceAdvertisement }> {
    const out: Array<{ ep: InProcessEndpoint; ad: DeviceAdvertisement }> = [];
    for (const [id, v] of this.advertisers) {
      if (id === excludeId) continue;
      out.push(v);
    }
    return out;
  }

  /** 直接投递一条消息给目标端点 */
  deliver(toId: string, fromId: string, raw: string): void {
    const ep = this.endpoints.get(toId);
    if (ep) ep.notifyReceive(fromId, raw);
  }

  get size(): number {
    return this.endpoints.size;
  }
}

let epSeq = 0;

export class InProcessEndpoint implements MeshTransport {
  readonly id: string;
  private hub: InProcessTransportHub;
  private advertising = false;
  scanning = false;

  private onFoundCb: ((peer: PeerInfo) => void) | null = null;
  private onLostCb: ((peerId: string) => void) | null = null;
  private onReceiveCb: ((fromPeerId: string, raw: string) => void) | null = null;

  /** 已知 peer 广告缓存（peerId -> {ad, advertiserId}） */
  knownPeers = new Map<string, { ad: DeviceAdvertisement; advertiserId: string }>();

  constructor(hub: InProcessTransportHub, id?: string) {
    this.id = id ?? `ep-${++epSeq}`;
    this.hub = hub;
    this.hub.register(this);
  }

  startAdvertising(ad: DeviceAdvertisement): void {
    this.advertising = true;
    this.hub.announceAdvertising(this, ad);
  }

  stopAdvertising(): void {
    if (!this.advertising) return;
    this.advertising = false;
    this.hub.announceStopAdvertising(this);
  }

  startScanning(
    onFound: (peer: PeerInfo) => void,
    onLost: (peerId: string) => void,
  ): void {
    this.scanning = true;
    this.onFoundCb = onFound;
    this.onLostCb = onLost;
    // 扫描启动时，发现所有当前正在广播的端点（含先于本机开始广播的设备）
    for (const { ep, ad } of this.hub.listAdvertisers(this.id)) {
      this.knownPeers.set(ep.id, { ad, advertiserId: ep.id });
      this.emitFound(ep.id, ad);
    }
  }

  stopScanning(): void {
    this.scanning = false;
  }

  send(peerId: string, raw: string): void {
    // 通过 hub 投递到目标端点
    this.hub.deliver(peerId, this.id, raw);
  }

  onReceive(cb: (fromPeerId: string, raw: string) => void): void {
    this.onReceiveCb = cb;
  }

  /* ---- hub 回调 ---- */

  notifyFound(advertiser: InProcessEndpoint, ad: DeviceAdvertisement): void {
    this.knownPeers.set(advertiser.id, { ad, advertiserId: advertiser.id });
    if (this.scanning && this.onFoundCb) {
      this.emitFound(advertiser.id, ad);
    }
  }

  notifyLost(advertiserId: string): void {
    this.knownPeers.delete(advertiserId);
    if (this.scanning && this.onLostCb) {
      this.onLostCb(advertiserId);
    }
  }

  notifyReceive(fromPeerId: string, raw: string): void {
    if (this.onReceiveCb) this.onReceiveCb(fromPeerId, raw);
  }

  private emitFound(peerId: string, ad: DeviceAdvertisement): void {
    if (!this.onFoundCb) return;
    const peer: PeerInfo = {
      peerId,
      ephemeralId: ad.deviceEphemeralId,
      connectionType: 'lan',
      signalStrength: -55,
      batteryLevel: ad.batteryLevel,
      capabilities: ad.capability,
      lastSeenAt: Date.now(),
      trustLevel: 'unknown',
      canRelay: ad.capability.includes('relay'),
    };
    this.onFoundCb(peer);
  }
}
