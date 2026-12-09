import { describe, expect, it } from 'vitest';
import {
  buildLocalBlob,
  buildProofKey,
  MAX_EDGE_PX,
  scaleToMaxEdge,
  sha256Hex,
  stampText,
} from './photoCapture.js';

const COMPANY = '0193a6d1-7c2e-7b10-9f3e-2b8c1d4e5f60';
// Cùng mẫu với DriverUploadKeyPolicy ở máy chủ (Đ-39)
const KEY_PATTERN = new RegExp(
  String.raw`^proofs/${COMPANY}/\d{4}/(0[1-9]|1[0-2])/[0-9a-f-]{36}\.(jpg|png)$`,
);

describe('Xử lý ảnh bằng chứng (DRV-05)', () => {
  it('thu cạnh dài về 1.600 px, giữ tỉ lệ; ảnh nhỏ giữ nguyên', () => {
    expect(scaleToMaxEdge(4000, 3000)).toEqual({ width: MAX_EDGE_PX, height: 1200 });
    expect(scaleToMaxEdge(3000, 4000)).toEqual({ width: 1200, height: MAX_EDGE_PX });
    expect(scaleToMaxEdge(800, 600)).toEqual({ width: 800, height: 600 });
  });

  it('khoá S3 định sẵn đúng mẫu máy chủ, tháng theo UTC', () => {
    const id = '0193a6d2-19f0-7c41-8a55-3e9d2f0b7a11';
    const key = buildProofKey(COMPANY, new Date('2026-12-31T23:30:00Z'), id, 'jpg');
    expect(key).toBe(`proofs/${COMPANY}/2026/12/${id}.jpg`);
    expect(key).toMatch(KEY_PATTERN);
    expect(buildProofKey(COMPANY, new Date('2027-01-01T00:00:00Z'), id, 'png')).toMatch(
      KEY_PATTERN,
    );
  });

  it('dòng đóng dấu có giờ Việt Nam, toạ độ và mã chuyến', () => {
    const text = stampText({
      at: new Date('2026-12-09T20:05:00Z'),
      location: { lat: 10.77689, lon: 106.70089 },
      tripCode: 'CH-2612-0001',
    });
    expect(text).toBe('10/12/2026 03:05 · 10.77689, 106.70089 · CH-2612-0001');
    expect(stampText({ at: new Date(0), location: null, tripCode: 'X' })).toContain('—');
  });

  it('SHA-256 dạng hex 64 ký tự đúng véc-tơ chuẩn', async () => {
    const digest = await sha256Hex(new Blob(['abc']));
    expect(digest).toBe('ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad');
  });

  it('bản ghi blobs mang khoá định sẵn, SHA-256 và cờ captureFallback', async () => {
    const blob = await buildLocalBlob({
      data: new Blob(['abc'], { type: 'image/jpeg' }),
      mimeType: 'image/jpeg',
      eventId: 'e1',
      companyId: COMPANY,
      captureFallback: true,
      now: new Date('2026-12-09T01:00:00Z'),
    });
    expect(blob.status).toBe('PENDING');
    expect(blob.s3Key).toMatch(KEY_PATTERN);
    expect(blob.sha256).toHaveLength(64);
    expect(blob.captureFallback).toBe(true);
    expect(blob.eventId).toBe('e1');
  });
});
