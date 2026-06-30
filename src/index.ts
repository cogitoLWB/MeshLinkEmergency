/**
 * MeshLink Emergency - 核心库入口
 *
 * 平台无关的离线 Mesh 应急通信核心：协议、路由、存储、加密、语音、NFC、引擎。
 */

// 协议常量
export * from './protocol/constants.js';
// 协议层
export {
  buildEnvelope,
  canonicalSigningInput,
  defaultPriorityFor,
  deserializeEnvelope,
  envelopeForRelay,
  isExpired,
  isForMe,
  parsePayload,
  serializeEnvelope,
  stableStringify,
  type BuildEnvelopeOptions,
} from './protocol/envelope.js';

// 数据模型
export * from './models/message.js';
export * from './models/peer.js';
export * from './models/group.js';
export * from './models/identity.js';
export * from './models/voice.js';
export * from './models/nfc.js';

// 加密身份
export {
  buildAdvertisement,
  deriveSharedKey,
  fromBase64,
  generateEphemeralId,
  generateKeyPair,
  publicKeyHash,
  rotateEphemeralIdentity,
  sign,
  signSync,
  toBase64,
  verify,
  type KeyPair,
} from './identity/crypto.js';

// Mesh 路由
export {
  handleIncomingMessage,
  makeRelayContext,
  selectRelayTargets,
  shouldRelay,
  voicePriorityKey,
  type IncomingResult,
  type RelayContext,
} from './mesh/router.js';
export { DedupStore } from './mesh/dedup.js';
export {
  PrioritySendQueue,
  comparePriority,
  priorityWeight,
} from './mesh/priority.js';

// 语音
export {
  assembleChunks,
  chunkVoice,
  verifyChunk,
  type ChunkResult,
} from './voice/chunker.js';

// NFC
export {
  confirmJoin,
  createInvite,
  decodeInvite,
  encodeInvite,
  processNfcJoin,
  validateInvite,
} from './nfc/invite.js';

// 存储
export { MeshDatabase } from './storage/database.js';
export { SCHEMA_SQL, SCHEMA_VERSION } from './storage/schema.js';
export {
  GroupRepository,
  IdentityRepository,
  MessageRepository,
  PeerRepository,
  RelayLogRepository,
  SeenMessageRepository,
  VoiceRepository,
  type DeviceIdentityRow,
  type MessageRow,
  type PeerRow,
  type RelayLogRow,
  type SeenRow,
} from './storage/repository.js';

// 引擎
export { MeshEngine, type MeshEngineOptions, type MeshTransport } from './engine/mesh-engine.js';
export {
  InProcessEndpoint,
  InProcessTransportHub,
} from './engine/in-process-transport.js';
