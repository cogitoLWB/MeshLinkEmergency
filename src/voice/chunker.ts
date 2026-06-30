/**
 * 语音分片与组装（文档 4.5.4 / 6.5 节）
 *
 * 将 base64 音频按固定大小切片，每片带 sha256 校验。
 * 接收端收齐后合成，超时标记不完整。
 */
import { sha256 } from '@noble/hashes/sha256';
import { v4 as uuidv4 } from 'uuid';
import { VOICE_DEFAULT_CHUNK_BYTES } from '../protocol/constants.js';
import type { VoiceChunk } from '../models/voice.js';

export interface ChunkResult {
  messageId: string;
  chunks: VoiceChunk[];
  chunkCount: number;
  totalSize: number;
  checksum: string; // 整体 sha256
}

/**
 * 对 base64 音频做分片。
 * @param audioBase64 完整音频的 base64 字符串
 * @param chunkSize 每片字节数，默认 1024
 */
export function chunkVoice(
  audioBase64: string,
  opts: { messageId?: string; chunkSize?: number; createdAt?: number } = {},
): ChunkResult {
  const messageId = opts.messageId ?? uuidv4();
  const chunkSize = opts.chunkSize ?? VOICE_DEFAULT_CHUNK_BYTES;
  const createdAt = opts.createdAt ?? Date.now();

  const bytes = Buffer.from(audioBase64, 'base64');
  const totalSize = bytes.length;
  const chunkCount = Math.max(1, Math.ceil(totalSize / chunkSize));
  const chunks: VoiceChunk[] = [];

  for (let i = 0; i < chunkCount; i++) {
    const start = i * chunkSize;
    const end = Math.min(start + chunkSize, totalSize);
    const slice = bytes.subarray(start, end);
    chunks.push({
      id: uuidv4(),
      messageId,
      chunkIndex: i,
      chunkCount,
      chunkSize: slice.length,
      payload: Buffer.from(slice).toString('base64'),
      checksum: toHex(sha256(slice)),
      received: true,
      createdAt,
    });
  }

  return {
    messageId,
    chunks,
    chunkCount,
    totalSize,
    checksum: toHex(sha256(bytes)),
  };
}

/**
 * 组装分片为完整 base64 音频。
 * @returns 完整 base64 与校验结果
 */
export function assembleChunks(chunks: VoiceChunk[]): {
  audioBase64: string;
  complete: boolean;
  checksum: string;
  missing: number[];
} {
  const sorted = [...chunks].sort((a, b) => a.chunkIndex - b.chunkIndex);
  const chunkCount = sorted[0]?.chunkCount ?? 0;
  const missing: number[] = [];

  const byIndex = new Map<number, VoiceChunk>();
  for (const c of sorted) byIndex.set(c.chunkIndex, c);
  for (let i = 0; i < chunkCount; i++) {
    if (!byIndex.has(i)) missing.push(i);
  }

  const complete = missing.length === 0;
  const parts: Buffer[] = [];
  for (let i = 0; i < chunkCount; i++) {
    const c = byIndex.get(i);
    if (c) parts.push(Buffer.from(c.payload, 'base64'));
  }
  const buf = Buffer.concat(parts);
  return {
    audioBase64: buf.toString('base64'),
    complete,
    checksum: toHex(sha256(new Uint8Array(buf))),
    missing,
  };
}

/** 校验单片完整性 */
export function verifyChunk(chunk: VoiceChunk): boolean {
  if (!chunk.checksum) return true; // 无校验则跳过
  const bytes = Buffer.from(chunk.payload, 'base64');
  return toHex(sha256(new Uint8Array(bytes))) === chunk.checksum;
}

function toHex(bytes: Uint8Array): string {
  return Array.from(bytes)
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}
