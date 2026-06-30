/**
 * 群组与群成员模型（文档 4.6 / 4.8 / 6.7 / 6.8 节）
 */
import type { GroupType } from '../protocol/constants.js';

export type JoinMethod = 'qr' | 'nfc' | 'short_code' | 'invite' | 'key_import';
export type MemberRole = 'member' | 'admin' | 'rescue';

export interface GroupMember {
  id: string;
  groupId: string;
  memberPublicKey: string;
  displayName?: string;
  role: MemberRole;
  trusted: boolean;
  createdAt: number;
}

export interface Group {
  id: string;
  name: string;
  groupType: GroupType;
  /** 加密后的群组共享密钥 */
  sharedKeyEncrypted?: string;
  joinMethods: JoinMethod[];
  createdAt: number;
  updatedAt: number;
  members?: GroupMember[];
}
