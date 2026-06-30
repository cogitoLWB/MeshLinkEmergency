/**
 * NFC 入群邀请编解码（文档 4.7 / 8.5 节）
 *
 * NFC 不传大量数据，只传：群组邀请信息、群组 ID、临时入群 token、
 * 公钥摘要、密钥交换提示。真正的群组密钥通过 ECDH 派生或加密下发。
 */
import { v4 as uuidv4 } from 'uuid';
import { PROTOCOL_VERSION, type GroupType } from '../protocol/constants.js';
import type {
  InviteValidation,
  NfcInvitePayload,
  NfcJoinResult,
} from '../models/nfc.js';

export interface CreateInviteOptions {
  groupId?: string;
  groupName: string;
  groupType: GroupType;
  creatorPublicKey: string; // base64
  /** 邀请有效期，默认 1 小时 */
  ttlMs?: number;
  now?: number;
}

/**
 * 生成一条 NFC 入群邀请（文档 4.7.2 节数据结构）。
 */
export function createInvite(opts: CreateInviteOptions): NfcInvitePayload {
  const now = opts.now ?? Date.now();
  const ttlMs = opts.ttlMs ?? 60 * 60 * 1000;
  return {
    type: 'meshlink_nfc_invite',
    version: PROTOCOL_VERSION,
    groupId: opts.groupId ?? uuidv4(),
    groupName: opts.groupName,
    groupType: opts.groupType,
    inviteToken: uuidv4(),
    creatorPublicKey: opts.creatorPublicKey,
    keyExchangeHint: 'x25519',
    expiresAt: now + ttlMs,
  };
}

/**
 * 编码为传输字符串（模拟 NDEF payload）。
 */
export function encodeInvite(invite: NfcInvitePayload): string {
  return JSON.stringify(invite);
}

/**
 * 解码并校验类型。
 */
export function decodeInvite(raw: string): NfcInvitePayload {
  const obj = JSON.parse(raw) as NfcInvitePayload;
  if (obj.type !== 'meshlink_nfc_invite') {
    throw new Error(`not a meshlink nfc invite: ${obj.type}`);
  }
  return obj;
}

/**
 * 校验邀请是否有效（文档 4.7.3 节安全策略）。
 * - token 必须存在
 * - 未过期
 * - 公钥存在
 */
export function validateInvite(
  invite: NfcInvitePayload,
  now = Date.now(),
): InviteValidation {
  if (!invite.inviteToken) {
    return { valid: false, expired: false, reason: 'missing invite token' };
  }
  if (!invite.creatorPublicKey) {
    return { valid: false, expired: false, reason: 'missing creator public key' };
  }
  if (invite.expiresAt < now) {
    return { valid: false, expired: true, reason: 'invite expired' };
  }
  return { valid: true, expired: false };
}

/**
 * 处理一次 NFC 入群（文档 4.7.1 / 8.5 节流程）。
 *
 * 注意：文档要求"用户必须手动确认加入"，因此这里返回 pending_confirmation
 * 由上层 UI 弹出确认。已过期/无效返回 expired/failed。
 */
export function processNfcJoin(
  raw: string,
  now = Date.now(),
): { invite: NfcInvitePayload | null; result: NfcJoinResult } {
  let invite: NfcInvitePayload;
  try {
    invite = decodeInvite(raw);
  } catch (e) {
    return {
      invite: null,
      result: {
        groupId: '',
        status: 'failed',
        error: e instanceof Error ? e.message : 'invalid payload',
      },
    };
  }

  const v = validateInvite(invite, now);
  if (!v.valid) {
    return {
      invite,
      result: {
        groupId: invite.groupId,
        status: v.expired ? 'expired' : 'failed',
        groupName: invite.groupName,
        error: v.reason,
      },
    };
  }

  // 需要用户确认
  return {
    invite,
    result: {
      groupId: invite.groupId,
      status: 'pending_confirmation',
      groupName: invite.groupName,
    },
  };
}

/** 用户确认后调用，标记真正加入 */
export function confirmJoin(invite: NfcInvitePayload): NfcJoinResult {
  return {
    groupId: invite.groupId,
    status: 'joined',
    groupName: invite.groupName,
  };
}
