import { describe, expect, it } from 'vitest';
import { canOpenPath } from './AppLayout';

describe('Mở thẳng địa chỉ không có quyền (PLT-02)', () => {
  const dispatcher = new Set(['order.read', 'order.write', 'trip.read', 'report.read']);

  it('chặn trang không nằm trong quyền', () => {
    for (const path of ['/users', '/roles', '/audit-log', '/corrections', '/device-mappings']) {
      expect(canOpenPath(path, dispatcher), path).toBe(false);
    }
  });

  it('cho mở trang có quyền, trang con và trang không cần quyền', () => {
    for (const path of ['/orders/abc/edit', '/reports/shift-hours', '/', '/settings']) {
      expect(canOpenPath(path, dispatcher), path).toBe(true);
    }
  });

  it('BUG-006_trang nhập và sửa đơn cần order.write, trang xem thì không', () => {
    const reader = new Set(['order.read']);
    for (const path of ['/orders/new', '/orders/abc/edit', '/recurring-orders/new']) {
      expect(canOpenPath(path, reader), path).toBe(false);
      expect(canOpenPath(path, dispatcher), path).toBe(true);
    }
    for (const path of ['/orders', '/orders/abc', '/recurring-orders/abc']) {
      expect(canOpenPath(path, reader), path).toBe(true);
    }
  });
});
