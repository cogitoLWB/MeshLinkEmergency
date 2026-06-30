import { describe, it, expect } from 'vitest';
import {
  assembleChunks,
  chunkVoice,
  verifyChunk,
} from '../src/voice/chunker.js';
import { VOICE_DEFAULT_CHUNK_BYTES } from '../src/protocol/constants.js';

describe('语音分片（文档 4.5.4 节）', () => {
  it('按 1024 字节分片，校验和正确', () => {
    // 生成 2500 字节音频 -> base64
    const audio = Buffer.alloc(2500, 7);
    const b64 = audio.toString('base64');
    const result = chunkVoice(b64);
    expect(result.chunkCount).toBe(Math.ceil(2500 / VOICE_DEFAULT_CHUNK_BYTES));
    expect(result.chunks).toHaveLength(result.chunkCount);
    expect(result.totalSize).toBe(2500);
    // 每片校验通过
    for (const c of result.chunks) {
      expect(verifyChunk(c)).toBe(true);
    }
  });

  it('组装还原与原始一致', () => {
    const audio = Buffer.from('hello-meshlink-voice-payload-1234567890', 'utf8');
    const b64 = audio.toString('base64');
    const result = chunkVoice(b64);
    const back = assembleChunks(result.chunks);
    expect(back.complete).toBe(true);
    expect(back.missing).toEqual([]);
    expect(back.checksum).toBe(result.checksum);
    expect(Buffer.from(back.audioBase64, 'base64').toString('utf8')).toBe(
      audio.toString('utf8'),
    );
  });

  it('缺片时 complete=false 并报告缺失索引', () => {
    const audio = Buffer.alloc(3000, 9);
    const result = chunkVoice(audio.toString('base64'));
    const partial = result.chunks.filter((c) => c.chunkIndex !== 1);
    const back = assembleChunks(partial);
    expect(back.complete).toBe(false);
    expect(back.missing).toEqual([1]);
  });

  it('自定义分片大小', () => {
    const audio = Buffer.alloc(100, 1);
    const result = chunkVoice(audio.toString('base64'), { chunkSize: 30 });
    expect(result.chunkCount).toBe(4); // 30+30+30+10
    expect(result.chunks[3].chunkSize).toBe(10);
  });

  it('篡改分片后校验失败', () => {
    const audio = Buffer.alloc(500, 3);
    const result = chunkVoice(audio.toString('base64'));
    const tampered = { ...result.chunks[0], payload: Buffer.alloc(100, 9).toString('base64') };
    expect(verifyChunk(tampered)).toBe(false);
  });
});
