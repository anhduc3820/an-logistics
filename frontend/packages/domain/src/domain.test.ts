import { describe, expect, it } from 'vitest';
import {
  errorMessageOf,
  formatDate,
  formatDateTime,
  formatNumber,
  formatVolumeM3,
  formatWeightKg,
  fromVietnamInput,
  getStatusMeta,
  previewNextPeriods,
  toVietnamInput,
  TRIP_STATUS,
} from './index.js';

describe('@tms/domain', () => {
  it('formats UTC timestamps in Asia/Ho_Chi_Minh as dd/MM/yyyy HH:mm', () => {
    expect(formatDateTime('2026-12-05T17:30:00Z')).toBe('06/12/2026 00:30');
    expect(formatDate('2026-02-28')).toBe('28/02/2026');
    expect(formatDateTime(null)).toBe('—');
  });

  it('round-trips datetime-local values in Vietnam time', () => {
    expect(toVietnamInput('2026-12-07T17:30:00Z')).toBe('2026-12-08T00:30');
    expect(fromVietnamInput('2026-12-08T00:30')).toBe('2026-12-07T17:30:00.000Z');
    expect(fromVietnamInput('')).toBeNull();
  });

  it('formats numbers, weights, and volumes using vi-VN locale', () => {
    expect(formatNumber(8450.5)).toBe('8.450,5');
    expect(formatWeightKg(8450.5)).toBe('8.450,5 kg');
    expect(formatVolumeM3(12.25)).toBe('12,25 m³');
    expect(formatWeightKg(null)).toBe('—');
  });

  it('maps error codes and status metadata to Vietnamese labels', () => {
    expect(errorMessageOf('VERSION_CONFLICT')).toContain('tải lại');
    expect(errorMessageOf('SESSION_REVOKED')).toContain('thu hồi');
    expect(errorMessageOf('UNKNOWN_CODE', 'Lỗi riêng')).toBe('Lỗi riêng');
    expect(getStatusMeta(TRIP_STATUS, 'IN_PROGRESS')).toEqual({
      label: 'Đang chạy',
      color: 'blue',
    });
    expect(getStatusMeta(TRIP_STATUS, null).label).toBe('—');
  });

  it('previews 3 consecutive settlement periods without gaps or overlaps', () => {
    const monthly26 = previewNextPeriods('MONTH', 26, '2026-01-26', 3);
    expect(monthly26).toEqual([
      { from: '2026-01-26', to: '2026-02-25' },
      { from: '2026-02-26', to: '2026-03-25' },
      { from: '2026-03-26', to: '2026-04-25' },
    ]);

    const semiMonth = previewNextPeriods('SEMI_MONTH', 1, '2024-02-10', 3);
    expect(semiMonth).toEqual([
      { from: '2024-02-01', to: '2024-02-15' },
      { from: '2024-02-16', to: '2024-02-29' }, // năm nhuận
      { from: '2024-03-01', to: '2024-03-15' },
    ]);
  });
});
