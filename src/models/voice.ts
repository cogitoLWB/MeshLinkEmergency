/**
 * 语音附件与分片模型（文档 4.5 / 6.4 / 6.5 节）
 */
import type { VoicePayload } from './message.js';

/** 语音附件元数据（文档 6.4 节） */
export interface VoiceAttachment {
  id: string;
  messageId: string;
  codec: 'opus';
  durationMs: number;
  sizeBytes: number;
  localPath?: string;
  transcript?: string;
  checksum?: string;
  createdAt: number;
}

/** 语音分片（文档 4.5.4 / 6.5 节） */
export interface VoiceChunk {
  id: string;
  messageId: string;
  chunkIndex: number;
  chunkCount: number;
  /** 分片大小（字节） */
  chunkSize: number;
  /** base64 分片内容或文件路径引用 */
  payload: string;
  checksum?: string;
  received: boolean;
  createdAt: number;
}

/** 语音录制结果（文档 8.6 节 VoiceRecordingResult） */
export interface VoiceRecordingResult {
  filePath: string;
  codec: 'opus';
  durationMs: number;
  sizeBytes: number;
  transcript?: string;
}

/** 语音转文字可选摘要 */
export type VoiceTranscript = Pick<VoicePayload, 'transcript'>;
