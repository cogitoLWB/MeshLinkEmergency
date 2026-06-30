/**
 * NFC 入群与近场配对模型（文档 4.7 / 8.5 节）
 */
import type { GroupType } from '../protocol/constants.js';

/** NFC 入群邀请 payload（文档 8.5 节 NfcInvitePayload） */
export interface NfcInvitePayload {
  type: 'meshlink_nfc_invite';
  version: string;
  groupId: string;
  groupName: string;
  groupType: GroupType;
  inviteToken: string;
  creatorPublicKey: string;
  /** 密钥交换提示，如 x25519 */
  keyExchangeHint?: string;
  expiresAt: number;
}

/** NFC 入群结果（文档 8.5 节 NfcJoinResult） */
export interface NfcJoinResult {
  groupId: string;
  status: 'joined' | 'pending_confirmation' | 'expired' | 'failed';
  groupName?: string;
  error?: string;
}

/** 邀请验证结果 */
export interface InviteValidation {
  valid: boolean;
  expired: boolean;
  reason?: string;
}
