/**
 * 数据访问层（文档第 6 节）
 *
 * 为每张表提供基本 CRUD。封装 better-sqlite3 prepared statement。
 */
import type { MeshDatabase } from './database.js';
import type { Group, GroupMember } from '../models/group.js';
import type { PeerInfo } from '../models/peer.js';
import type { MessageEnvelope } from '../models/message.js';
import type { VoiceAttachment, VoiceChunk } from '../models/voice.js';

/* ----------------- device_identity ----------------- */
export interface DeviceIdentityRow {
  id: string;
  device_name: string | null;
  long_term_public_key: string;
  long_term_private_key_encrypted: string;
  created_at: number;
  updated_at: number;
}

export class IdentityRepository {
  constructor(private db: MeshDatabase) {}

  upsert(row: DeviceIdentityRow): void {
    this.db
      .prepare(
        `INSERT INTO device_identity (id, device_name, long_term_public_key, long_term_private_key_encrypted, created_at, updated_at)
         VALUES (@id, @device_name, @long_term_public_key, @long_term_private_key_encrypted, @created_at, @updated_at)
         ON CONFLICT(id) DO UPDATE SET
           device_name=excluded.device_name,
           long_term_public_key=excluded.long_term_public_key,
           long_term_private_key_encrypted=excluded.long_term_private_key_encrypted,
           updated_at=excluded.updated_at`,
      )
      .run(row);
  }

  get(id: string): DeviceIdentityRow | undefined {
    return this.db
      .prepare('SELECT * FROM device_identity WHERE id = ?')
      .get(id) as DeviceIdentityRow | undefined;
  }
}

/* ----------------- peers ----------------- */
export interface PeerRow {
  id: string;
  ephemeral_id: string | null;
  public_key: string | null;
  display_name: string | null;
  last_seen_at: number | null;
  connection_type: string | null;
  signal_strength: number | null;
  battery_level: number | null;
  capabilities: string | null;
  trust_level: string | null;
}

export class PeerRepository {
  constructor(private db: MeshDatabase) {}

  upsertFromPeer(peer: PeerInfo): void {
    const caps = peer.capabilities?.join(',') ?? null;
    this.db
      .prepare(
        `INSERT INTO peers (id, ephemeral_id, display_name, last_seen_at, connection_type, signal_strength, battery_level, capabilities, trust_level)
         VALUES (@id, @ephemeral_id, @display_name, @last_seen_at, @connection_type, @signal_strength, @battery_level, @capabilities, @trust_level)
         ON CONFLICT(id) DO UPDATE SET
           ephemeral_id=excluded.ephemeral_id,
           display_name=excluded.display_name,
           last_seen_at=excluded.last_seen_at,
           connection_type=excluded.connection_type,
           signal_strength=excluded.signal_strength,
           battery_level=excluded.battery_level,
           capabilities=excluded.capabilities,
           trust_level=excluded.trust_level`,
      )
      .run({
        id: peer.peerId,
        ephemeral_id: peer.ephemeralId ?? null,
        display_name: peer.displayName ?? null,
        last_seen_at: peer.lastSeenAt ?? null,
        connection_type: peer.connectionType ?? null,
        signal_strength: peer.signalStrength ?? null,
        battery_level: peer.batteryLevel ?? null,
        capabilities: caps,
        trust_level: peer.trustLevel ?? 'unknown',
      });
  }

  list(): PeerRow[] {
    return this.db
      .prepare('SELECT * FROM peers ORDER BY last_seen_at DESC')
      .all() as PeerRow[];
  }

  delete(id: string): void {
    this.db.prepare('DELETE FROM peers WHERE id = ?').run(id);
  }
}

/* ----------------- messages ----------------- */
export interface MessageRow {
  id: string;
  source_id: string;
  destination_id: string | null;
  group_id: string | null;
  message_type: string;
  priority: string;
  payload_encrypted: string | null;
  payload_plain: string | null;
  signature: string | null;
  ttl: number;
  hop_count: number;
  status: string;
  created_at: number;
  received_at: number | null;
  expires_at: number | null;
}

export class MessageRepository {
  constructor(private db: MeshDatabase) {}

  insert(env: MessageEnvelope, status: string, receivedAt?: number): void {
    this.db
      .prepare(
        `INSERT OR REPLACE INTO messages
         (id, source_id, destination_id, group_id, message_type, priority, payload_plain, signature, ttl, hop_count, status, created_at, received_at, expires_at)
         VALUES (@id, @source_id, @destination_id, @group_id, @message_type, @priority, @payload_plain, @signature, @ttl, @hop_count, @status, @created_at, @received_at, @expires_at)`,
      )
      .run({
        id: env.messageId,
        source_id: env.sourceId,
        destination_id: env.destinationId,
        group_id: env.groupId ?? null,
        message_type: env.messageType,
        priority: env.priority,
        payload_plain: env.payload,
        signature: env.signature ?? null,
        ttl: env.ttl,
        hop_count: env.hopCount,
        status,
        created_at: env.createdAt,
        received_at: receivedAt ?? null,
        expires_at: env.expiresAt,
      });
  }

  get(id: string): MessageRow | undefined {
    return this.db
      .prepare('SELECT * FROM messages WHERE id = ?')
      .get(id) as MessageRow | undefined;
  }

  /** 按频道/群组列出消息 */
  listByGroup(groupId: string, limit = 100): MessageRow[] {
    return this.db
      .prepare(
        'SELECT * FROM messages WHERE group_id = ? ORDER BY created_at ASC LIMIT ?',
      )
      .all(groupId, limit) as MessageRow[];
  }

  /** 附近广播频道 */
  listBroadcast(limit = 100): MessageRow[] {
    return this.db
      .prepare(
        `SELECT * FROM messages WHERE destination_id = 'broadcast' ORDER BY created_at ASC LIMIT ?`,
      )
      .all(limit) as MessageRow[];
  }

  updateStatus(id: string, status: string): void {
    this.db
      .prepare('UPDATE messages SET status = ? WHERE id = ?')
      .run(status, id);
  }

  /** 清理过期消息 */
  purgeExpired(now = Date.now()): number {
    return this.db
      .prepare('DELETE FROM messages WHERE expires_at < ?')
      .run(now).changes;
  }
}

/* ----------------- voice_attachments / chunks ----------------- */
export class VoiceRepository {
  constructor(private db: MeshDatabase) {}

  insertAttachment(a: VoiceAttachment): void {
    this.db
      .prepare(
        `INSERT OR REPLACE INTO voice_attachments
         (id, message_id, codec, duration_ms, size_bytes, local_path, transcript, checksum, created_at)
         VALUES (@id, @message_id, @codec, @duration_ms, @size_bytes, @local_path, @transcript, @checksum, @created_at)`,
      )
      .run({
        id: a.id,
        message_id: a.messageId,
        codec: a.codec,
        duration_ms: a.durationMs,
        size_bytes: a.sizeBytes,
        local_path: a.localPath ?? null,
        transcript: a.transcript ?? null,
        checksum: a.checksum ?? null,
        created_at: a.createdAt,
      });
  }

  upsertChunk(c: VoiceChunk): void {
    this.db
      .prepare(
        `INSERT OR REPLACE INTO voice_chunks
         (id, message_id, chunk_index, chunk_count, payload_path, checksum, received, created_at)
         VALUES (@id, @message_id, @chunk_index, @chunk_count, @payload_path, @checksum, @received, @created_at)`,
      )
      .run({
        id: c.id,
        message_id: c.messageId,
        chunk_index: c.chunkIndex,
        chunk_count: c.chunkCount,
        payload_path: c.payload ?? null,
        checksum: c.checksum ?? null,
        received: c.received ? 1 : 0,
        created_at: c.createdAt,
      });
  }

  getChunks(messageId: string): VoiceChunk[] {
    const rows = this.db
      .prepare(
        'SELECT * FROM voice_chunks WHERE message_id = ? ORDER BY chunk_index ASC',
      )
      .all(messageId) as Array<{
        id: string;
        message_id: string;
        chunk_index: number;
        chunk_count: number;
        payload_path: string | null;
        checksum: string | null;
        received: number;
        created_at: number;
      }>;
    return rows.map((r) => ({
      id: r.id,
      messageId: r.message_id,
      chunkIndex: r.chunk_index,
      chunkCount: r.chunk_count,
      chunkSize: 0,
      payload: r.payload_path ?? '',
      checksum: r.checksum ?? undefined,
      received: r.received === 1,
      createdAt: r.created_at,
    }));
  }
}

/* ----------------- seen_messages ----------------- */
export interface SeenRow {
  message_id: string;
  first_seen_at: number;
  source_id: string | null;
  expires_at: number;
}

export class SeenMessageRepository {
  constructor(private db: MeshDatabase) {}

  has(messageId: string, now = Date.now()): boolean {
    const row = this.db
      .prepare('SELECT expires_at FROM seen_messages WHERE message_id = ?')
      .get(messageId) as { expires_at: number } | undefined;
    if (!row) return false;
    if (row.expires_at < now) {
      this.db
        .prepare('DELETE FROM seen_messages WHERE message_id = ?')
        .run(messageId);
      return false;
    }
    return true;
  }

  add(row: SeenRow): void {
    this.db
      .prepare(
        `INSERT OR REPLACE INTO seen_messages (message_id, first_seen_at, source_id, expires_at)
         VALUES (@message_id, @first_seen_at, @source_id, @expires_at)`,
      )
      .run(row);
  }

  purgeExpired(now = Date.now()): number {
    return this.db
      .prepare('DELETE FROM seen_messages WHERE expires_at < ?')
      .run(now).changes;
  }
}

/* ----------------- groups / members ----------------- */
export class GroupRepository {
  constructor(private db: MeshDatabase) {}

  upsert(g: Group): void {
    this.db
      .prepare(
        `INSERT INTO groups (id, name, group_type, shared_key_encrypted, join_methods, created_at, updated_at)
         VALUES (@id, @name, @group_type, @shared_key_encrypted, @join_methods, @created_at, @updated_at)
         ON CONFLICT(id) DO UPDATE SET
           name=excluded.name,
           group_type=excluded.group_type,
           shared_key_encrypted=excluded.shared_key_encrypted,
           join_methods=excluded.join_methods,
           updated_at=excluded.updated_at`,
      )
      .run({
        id: g.id,
        name: g.name,
        group_type: g.groupType,
        shared_key_encrypted: g.sharedKeyEncrypted ?? null,
        join_methods: g.joinMethods.join(','),
        created_at: g.createdAt,
        updated_at: g.updatedAt,
      });
  }

  get(id: string): Group | undefined {
    const row = this.db
      .prepare('SELECT * FROM groups WHERE id = ?')
      .get(id) as
      | {
          id: string;
          name: string;
          group_type: string;
          shared_key_encrypted: string | null;
          join_methods: string;
          created_at: number;
          updated_at: number;
        }
      | undefined;
    if (!row) return undefined;
    return {
      id: row.id,
      name: row.name,
      groupType: row.group_type as Group['groupType'],
      sharedKeyEncrypted: row.shared_key_encrypted ?? undefined,
      joinMethods: row.join_methods
        ? (row.join_methods.split(',') as Group['joinMethods'])
        : [],
      createdAt: row.created_at,
      updatedAt: row.updated_at,
    };
  }

  addMember(m: GroupMember): void {
    this.db
      .prepare(
        `INSERT OR REPLACE INTO group_members (id, group_id, member_public_key, display_name, role, trusted, created_at)
         VALUES (@id, @group_id, @member_public_key, @display_name, @role, @trusted, @created_at)`,
      )
      .run({
        id: m.id,
        group_id: m.groupId,
        member_public_key: m.memberPublicKey,
        display_name: m.displayName ?? null,
        role: m.role,
        trusted: m.trusted ? 1 : 0,
        created_at: m.createdAt,
      });
  }

  listMembers(groupId: string): GroupMember[] {
    const rows = this.db
      .prepare('SELECT * FROM group_members WHERE group_id = ?')
      .all(groupId) as Array<{
        id: string;
        group_id: string;
        member_public_key: string;
        display_name: string | null;
        role: string;
        trusted: number;
        created_at: number;
      }>;
    return rows.map((r) => ({
      id: r.id,
      groupId: r.group_id,
      memberPublicKey: r.member_public_key,
      displayName: r.display_name ?? undefined,
      role: r.role as GroupMember['role'],
      trusted: r.trusted === 1,
      createdAt: r.created_at,
    }));
  }
}

/* ----------------- relay_logs ----------------- */
export interface RelayLogRow {
  id: string;
  message_id: string;
  from_peer_id: string | null;
  to_peer_id: string | null;
  relay_status: string;
  relay_at: number;
}

export class RelayLogRepository {
  constructor(private db: MeshDatabase) {}

  insert(row: RelayLogRow): void {
    this.db
      .prepare(
        `INSERT INTO relay_logs (id, message_id, from_peer_id, to_peer_id, relay_status, relay_at)
         VALUES (@id, @message_id, @from_peer_id, @to_peer_id, @relay_status, @relay_at)`,
      )
      .run(row);
  }
}
