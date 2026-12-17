import type { components } from '@tms/api-client';

export type TripDetail = components['schemas']['TripDetailView'];
export type TripStop = components['schemas']['TripStopView'];

/** Đơn đang có việc hiệu lực trên chuyến, theo thứ tự xuất hiện. */
export function activeOrderIds(trip: TripDetail): string[] {
  const ids = (trip.stops ?? []).flatMap((stop) =>
    (stop.tasks ?? [])
      .filter((task) => task.status !== 'CANCELLED' && task.status !== 'TRANSFERRED')
      .map((task) => task.orderId ?? ''),
  );
  return [...new Set(ids.filter(Boolean))];
}

/** Đơn đã có việc bắt đầu/hoàn tất (khác `PENDING`) nên không thể gỡ khỏi chuyến (khớp `UpdateTripUseCase`). */
export function lockedOrderIds(trip: TripDetail): ReadonlySet<string> {
  const ids = (trip.stops ?? []).flatMap((stop) =>
    (stop.tasks ?? [])
      .filter(
        (task) =>
          task.status !== 'CANCELLED' && task.status !== 'TRANSFERRED' && task.status !== 'PENDING',
      )
      .map((task) => task.orderId ?? ''),
  );
  return new Set(ids.filter(Boolean));
}

/** Điểm dừng đã thực hiện hoặc đang làm thì cố định vị trí, không đổi chỗ (khớp `UpdateTripUseCase.reorder`). */
export function isFixedStop(stop: Pick<TripStop, 'status'> | undefined): boolean {
  if (!stop?.status) {
    return false;
  }
  return stop.status !== 'PENDING' && stop.status !== 'CANCELLED';
}

export function canMoveStop(
  orderedStops: readonly Pick<TripStop, 'status'>[],
  index: number,
  step: -1 | 1,
): boolean {
  const current = orderedStops[index];
  const neighbor = orderedStops[index + step];
  if (!current || !neighbor) {
    return false;
  }
  return !isFixedStop(current) && !isFixedStop(neighbor);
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
