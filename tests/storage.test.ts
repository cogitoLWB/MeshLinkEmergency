import { describe, it, expect } from 'vitest';
import { MeshDatabase } from '../src/storage/database.js';
import {
  GroupRepository,
  IdentityRepository,
  MessageRepository,
  PeerRepository,
  SeenMessageRepository,
  VoiceRepository,
} from '../src/storage/repository.js';
import { buildEnvelope } from '../src/protocol/envelope.js';
import { SCHEMA_VERSION } from '../src/storage/schema.js';
import { v4 as uuidv4 } from 'uuid';

describe('SQLite schema 与 repository（文档第 6 节）', () => {
  it('初始化所有 9 张表', () => {
    const db = new MeshDatabase(':memory:');
    db.init();
    expect(db.version()).toBe(SCHEMA_VERSION);
    const tables = db
      .prepare(
        "SELECT name FROM sqlite_master WHERE type='table' ORDER BY name",
      )
      .all() as { name: string }[];
    const names = tables.map((t) => t.name);
    expect(names).toContain('device_identity');
    expect(names).toContain('peers');
    expect(names).toContain('messages');
    expect(names).toContain('voice_attachments');
    expect(names).toContain('voice_chunks');
    expect(names).toContain('seen_messages');
    expect(names).toContain('groups');
    expect(names).toContain('group_members');
    expect(names).toContain('relay_logs');
    db.close();
  });

  it('device_identity upsert/get', () => {
    const db = new MeshDatabase();
    db.init();
    const repo = new IdentityRepository(db);
    const now = Date.now();
    repo.upsert({
      id: 'dev-1',
      device_name: '我的手机',
      long_term_public_key: 'pk',
      long_term_private_key_encrypted: 'sk',
      created_at: now,
      updated_at: now,
    });
    expect(repo.get('dev-1')?.device_name).toBe('我的手机');
    repo.upsert({
      id: 'dev-1',
      device_name: '改名',
      long_term_public_key: 'pk',
      long_term_private_key_encrypted: 'sk',
      created_at: now,
      updated_at: now,
    });
    expect(repo.get('dev-1')?.device_name).toBe('改名');
    db.close();
  });

  it('peers upsert/list/delete', () => {
    const db = new MeshDatabase();
    db.init();
    const repo = new PeerRepository(db);
    repo.upsertFromPeer({
      peerId: 'p1',
      ephemeralId: 'abc',
      connectionType: 'ble',
      signalStrength: -60,
      batteryLevel: 70,
      capabilities: ['ble', 'relay'],
      lastSeenAt: 1000,
      trustLevel: 'unknown',
    });
    expect(repo.list()).toHaveLength(1);
    repo.delete('p1');
    expect(repo.list()).toHaveLength(0);
    db.close();
  });

  it('messages 插入与按频道查询', () => {
    const db = new MeshDatabase();
    db.init();
    const repo = new MessageRepository(db);
    const env = buildEnvelope({
      sourceId: 'a',
      groupId: 'g1',
      messageType: 'text',
      payload: { type: 'text', content: 'hi', timestamp: 0 },
    });
    repo.insert(env, 'sent');
    expect(repo.get(env.messageId)?.message_type).toBe('text');
    expect(repo.listByGroup('g1')).toHaveLength(1);
    db.close();
  });

  it('seen_messages 过期清理', () => {
    const db = new MeshDatabase();
    db.init();
    const repo = new SeenMessageRepository(db);
    repo.add({
      message_id: 'm1',
      first_seen_at: 0,
      source_id: 's',
      expires_at: 100,
    });
    expect(repo.has('m1', 50)).toBe(true);
    expect(repo.has('m1', 200)).toBe(false); // 触发删除
    db.close();
  });

  it('groups 与 members', () => {
    const db = new MeshDatabase();
    db.init();
    const repo = new GroupRepository(db);
    const now = Date.now();
    repo.upsert({
      id: 'grp-1',
      name: '家庭应急组',
      groupType: 'family',
      joinMethods: ['qr', 'nfc'],
      createdAt: now,
      updatedAt: now,
    });
    expect(repo.get('grp-1')?.name).toBe('家庭应急组');
    repo.addMember({
      id: uuidv4(),
      groupId: 'grp-1',
      memberPublicKey: 'pk',
      displayName: '妈妈',
      role: 'member',
      trusted: true,
      createdAt: now,
    });
    expect(repo.listMembers('grp-1')).toHaveLength(1);
    db.close();
  });

  it('voice_chunks 存取', () => {
    const db = new MeshDatabase();
    db.init();
    const repo = new VoiceRepository(db);
    const now = Date.now();
    repo.insertAttachment({
      id: 'va-1',
      messageId: 'msg-1',
      codec: 'opus',
      durationMs: 8000,
      sizeBytes: 8000,
      createdAt: now,
    });
    repo.upsertChunk({
      id: 'c0',
      messageId: 'msg-1',
      chunkIndex: 0,
      chunkCount: 2,
      chunkSize: 1024,
      payload: 'AAA',
      received: true,
      createdAt: now,
    });
    repo.upsertChunk({
      id: 'c1',
      messageId: 'msg-1',
      chunkIndex: 1,
      chunkCount: 2,
      chunkSize: 1024,
      payload: 'BBB',
      received: true,
      createdAt: now,
    });
    expect(repo.getChunks('msg-1')).toHaveLength(2);
    db.close();
  });
});
