import { describe, it, expect } from 'vitest';
import {
  confirmJoin,
  createInvite,
  decodeInvite,
  encodeInvite,
  processNfcJoin,
  validateInvite,
} from '../src/nfc/invite.js';
import { generateKeyPair, toBase64 } from '../src/identity/crypto.js';

describe('NFC 入群（文档 4.7 / 8.5 节）', () => {
  const pub = toBase64(generateKeyPair().publicKey);

  it('创建邀请包含必要字段且未过期', () => {
    const inv = createInvite({
      groupName: '家庭应急组',
      groupType: 'family',
      creatorPublicKey: pub,
    });
    expect(inv.type).toBe('meshlink_nfc_invite');
    expect(inv.groupType).toBe('family');
    expect(inv.inviteToken).toBeTruthy();
    expect(inv.creatorPublicKey).toBe(pub);
    expect(validateInvite(inv).valid).toBe(true);
  });

  it('编码/解码往返一致', () => {
    const inv = createInvite({
      groupName: '户外队',
      groupType: 'outdoor',
      creatorPublicKey: pub,
    });
    const raw = encodeInvite(inv);
    const back = decodeInvite(raw);
    expect(back).toEqual(inv);
  });

  it('过期邀请 valid=false 且 expired=true', () => {
    const inv = createInvite({
      groupName: '活动组',
      groupType: 'event',
      creatorPublicKey: pub,
      ttlMs: 1000,
      now: 1000,
    });
    const v = validateInvite(inv, 5000);
    expect(v.valid).toBe(false);
    expect(v.expired).toBe(true);
  });

  it('processNfcJoin 过期返回 expired，有效返回 pending_confirmation', () => {
    const inv = createInvite({
      groupName: '救援组',
      groupType: 'rescue',
      creatorPublicKey: pub,
      ttlMs: 1000,
      now: 1000,
    });
    const expired = processNfcJoin(encodeInvite(inv), 5000);
    expect(expired.result.status).toBe('expired');

    const fresh = createInvite({
      groupName: '救援组',
      groupType: 'rescue',
      creatorPublicKey: pub,
    });
    const pending = processNfcJoin(encodeInvite(fresh));
    expect(pending.result.status).toBe('pending_confirmation');
    expect(pending.result.groupName).toBe('救援组');
    expect(confirmJoin(fresh).status).toBe('joined');
  });

  it('非法 payload 返回 failed', () => {
    const r = processNfcJoin('not-json');
    expect(r.result.status).toBe('failed');
    expect(r.invite).toBeNull();
  });

  it('缺少 token 视为无效', () => {
    const inv = createInvite({
      groupName: 'x',
      groupType: 'family',
      creatorPublicKey: pub,
    });
    const bad = { ...inv, inviteToken: '' };
    expect(validateInvite(bad).valid).toBe(false);
  });
});
