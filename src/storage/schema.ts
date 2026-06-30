/**
 * SQLite Schema（文档第 6 节核心数据模型）
 *
 * 共 9 张表：
 *   device_identity / peers / messages / voice_attachments / voice_chunks
 *   seen_messages / groups / group_members / relay_logs
 */
export const SCHEMA_SQL = `
CREATE TABLE IF NOT EXISTS device_identity (
    id TEXT PRIMARY KEY,
    device_name TEXT,
    long_term_public_key TEXT NOT NULL,
    long_term_private_key_encrypted TEXT NOT NULL,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS peers (
    id TEXT PRIMARY KEY,
    ephemeral_id TEXT,
    public_key TEXT,
    display_name TEXT,
    last_seen_at INTEGER,
    connection_type TEXT,
    signal_strength INTEGER,
    battery_level INTEGER,
    capabilities TEXT,
    trust_level TEXT DEFAULT 'unknown'
);

CREATE TABLE IF NOT EXISTS messages (
    id TEXT PRIMARY KEY,
    source_id TEXT NOT NULL,
    destination_id TEXT,
    group_id TEXT,
    message_type TEXT NOT NULL,
    priority TEXT DEFAULT 'normal',
    payload_encrypted TEXT,
    payload_plain TEXT,
    signature TEXT,
    ttl INTEGER DEFAULT 6,
    hop_count INTEGER DEFAULT 0,
    status TEXT DEFAULT 'pending',
    created_at INTEGER NOT NULL,
    received_at INTEGER,
    expires_at INTEGER
);

CREATE TABLE IF NOT EXISTS voice_attachments (
    id TEXT PRIMARY KEY,
    message_id TEXT NOT NULL,
    codec TEXT DEFAULT 'opus',
    duration_ms INTEGER,
    size_bytes INTEGER,
    local_path TEXT,
    transcript TEXT,
    checksum TEXT,
    created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS voice_chunks (
    id TEXT PRIMARY KEY,
    message_id TEXT NOT NULL,
    chunk_index INTEGER NOT NULL,
    chunk_count INTEGER NOT NULL,
    payload_path TEXT,
    checksum TEXT,
    received BOOLEAN DEFAULT FALSE,
    created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS seen_messages (
    message_id TEXT PRIMARY KEY,
    first_seen_at INTEGER NOT NULL,
    source_id TEXT,
    expires_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS groups (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    group_type TEXT,
    shared_key_encrypted TEXT,
    join_methods TEXT,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS group_members (
    id TEXT PRIMARY KEY,
    group_id TEXT NOT NULL,
    member_public_key TEXT NOT NULL,
    display_name TEXT,
    role TEXT DEFAULT 'member',
    trusted BOOLEAN DEFAULT FALSE,
    created_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS relay_logs (
    id TEXT PRIMARY KEY,
    message_id TEXT NOT NULL,
    from_peer_id TEXT,
    to_peer_id TEXT,
    relay_status TEXT,
    relay_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_messages_created_at ON messages(created_at);
CREATE INDEX IF NOT EXISTS idx_messages_type ON messages(message_type);
CREATE INDEX IF NOT EXISTS idx_messages_group ON messages(group_id);
CREATE INDEX IF NOT EXISTS idx_peers_last_seen ON peers(last_seen_at);
CREATE INDEX IF NOT EXISTS idx_seen_expires ON seen_messages(expires_at);
CREATE INDEX IF NOT EXISTS idx_voice_chunks_msg ON voice_chunks(message_id);
CREATE INDEX IF NOT EXISTS idx_group_members_group ON group_members(group_id);
`;

/** 索引名常量，便于维护 */
export const SCHEMA_VERSION = 1;
