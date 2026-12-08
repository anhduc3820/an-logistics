import type { components } from '@tms/api-client';

export type TripDetail = components['schemas']['TripDetailView'];

/** Đơn đang có việc hiệu lực trên chuyến, theo thứ tự xuất hiện. */
export function activeOrderIds(trip: TripDetail): string[] {
  const ids = (trip.stops ?? []).flatMap((stop) =>
    (stop.tasks ?? [])
      .filter((task) => task.status !== 'CANCELLED' && task.status !== 'TRANSFERRED')
      .map((task) => task.orderId ?? ''),
  );
  return [...new Set(ids.filter(Boolean))];
}

/** Đổi chỗ một điểm với điểm liền trước (`-1`) hoặc liền sau (`1`); ra ngoài danh sách thì giữ nguyên. */
export function moveStop(sequence: readonly string[], index: number, step: -1 | 1): string[] {
  const next = [...sequence];
  const target = index + step;
  const moved = next[index];
  const other = next[target];
  if (moved === undefined || other === undefined) {
    return next;
  }
  next[index] = other;
  next[target] = moved;
  return next;
}
