import { describe, expect, it } from 'vitest';
import { missingProofs, palletPayload, parsePalletCount } from './stopActions.js';
import { taskFixture } from './fixtures.js';

const DRAFT = { recipientName: 'A', photoCount: 2, hasSignature: true, documentPhotoCount: 0 };

describe('BR-33 số pallet giao và vỏ thu về', () => {
  it('BR33_thiếu số thì chặn hoàn thành', () => {
    const task = taskFixture({ palletReturnRequired: true });
    expect(missingProofs(task, DRAFT)).toEqual(['PALLETS']);
    expect(missingProofs(task, { ...DRAFT, palletsDelivered: 10, palletsReturned: null })).toEqual([
      'PALLETS',
    ]);
  });

  it('BR33_thu về 0 hợp lệ', () => {
    const task = taskFixture({ palletReturnRequired: true });
    expect(missingProofs(task, { ...DRAFT, palletsDelivered: 10, palletsReturned: 0 })).toEqual([]);
  });

  it('BR33_khách không bật cờ thì không hỏi', () => {
    expect(missingProofs(taskFixture(), DRAFT)).toEqual([]);
  });

  it('BR33_chỉ nhận số nguyên không âm', () => {
    expect(parsePalletCount('12')).toBe(12);
    expect(parsePalletCount(' 0 ')).toBe(0);
    expect(parsePalletCount('-1')).toBeNull();
    expect(parsePalletCount('1,5')).toBeNull();
    expect(parsePalletCount('')).toBeNull();
  });

  it('BR33_payload chỉ có trường đã nhập', () => {
    expect(palletPayload(12, 0)).toEqual({ palletsDelivered: 12, palletsReturned: 0 });
    expect(palletPayload(null, undefined)).toEqual({});
  });
});
