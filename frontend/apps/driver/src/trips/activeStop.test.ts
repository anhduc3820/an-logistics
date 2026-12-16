import { describe, expect, it } from 'vitest';
import { activeStop } from './stopActions.js';

const stop = (id: string, status: string, departedAt: string | null = null) => ({
  id,
  status,
  data: { departedAt },
});

describe('điểm đang làm (Đ-29)', () => {
  it('ưu tiên điểm chưa bỏ qua', () => {
    expect(activeStop([stop('a', 'SKIPPED'), stop('b', 'PENDING')])?.id).toBe('b');
  });

  it('chỉ còn điểm đã bỏ qua thì quay lại điểm đó', () => {
    const done = stop('b', 'DONE', '2026-12-16T01:00:00Z');
    expect(activeStop([stop('a', 'SKIPPED'), done])?.id).toBe('a');
  });
});
