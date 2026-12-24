import {
  localEffectEvents,
  type LocalStop,
  type LocalTask,
  readOwner,
  type TmsDriverDb,
} from '../db/driverDb.js';

/** Một sự kiện tài xế vừa ghi hoặc còn trong hàng chờ; chỉ các trường cần để dựng lại kết quả trên máy. */
export interface EffectEvent {
  type: string;
  tripId: string | null;
  stopId: string | null;
  stopTaskId: string | null;
  deviceTime: string;
  payload: Record<string, unknown>;
}

/** Có khi máy này đã bắt đầu chuyến mà chưa kết thúc ca (BR-27). */
export const LOCAL_SHIFT_KEY = 'localShiftOpenedAt';
/** Máy chủ vừa báo không có ca: chuyến trên máy có thể đã cũ, chưa tính là trong ca tới khi tải lại chuyến (BR-28). */
export const TRIPS_OUTDATED_KEY = 'tripsOutdated';

/** Thứ hạng trạng thái điểm: chỉ tiến, không lùi (BR-11: đến muộn không kéo điểm về trạng thái cũ). */
const STOP_RANK: Record<string, number> = {
  PENDING: 0,
  EN_ROUTE: 1,
  SKIPPED: 1.5,
  ARRIVED: 2,
  IN_SERVICE: 3,
  DONE: 4,
  DONE_WITH_ISSUES: 4,
  FAILED: 4,
};

const ACTIVE = new Set(['EN_ROUTE', 'ARRIVED', 'IN_SERVICE']);
const FINISHED_TASK = new Set(['DONE', 'DONE_WITH_ISSUES', 'FAILED']);
const IGNORED_TASK = new Set(['CANCELLED', 'TRANSFERRED']);

export function effectiveSeq(stop: Pick<LocalStop, 'seq' | 'data'>): number {
  return stop.data.actualSeq ?? stop.seq;
}

export function visibleStops<T extends Pick<LocalStop, 'status'>>(stops: T[]): T[] {
  // Điểm của đơn đã gỡ hay huỷ: không còn gì để làm, không hiện và không tính vào tiến độ
  return stops.filter((stop) => stop.status !== 'CANCELLED');
}

export function sortStopsForRoute<T extends Pick<LocalStop, 'seq' | 'data'>>(stops: T[]): T[] {
  return [...stops].sort((a, b) => effectiveSeq(a) - effectiveSeq(b) || a.seq - b.seq);
}

async function setStop(
  db: TmsDriverDb,
  stopId: string,
  status: string | null,
  patch: Partial<LocalStop['data']>,
): Promise<void> {
  const stop = await db.stops.get(stopId);
  if (!stop) {
    return;
  }
  const nextStatus = status ?? stop.status;
  await db.stops.update(stopId, {
    status: nextStatus,
    data: { ...stop.data, ...patch, status: nextStatus },
  });
}

async function advanceStop(
  db: TmsDriverDb,
  stopId: string,
  status: string,
  patch: Partial<LocalStop['data']>,
): Promise<void> {
  const stop = await db.stops.get(stopId);
  if (!stop) {
    return;
  }
  const forward = (STOP_RANK[status] ?? 0) > (STOP_RANK[stop.status] ?? 0);
  // Điểm đã qua mốc này (sự kiện sai thứ tự): giữ trạng thái, vẫn ghi mốc giờ còn thiếu
  await setStop(db, stopId, forward ? status : null, patch);
}

/** Điểm PENDING đầu tiên theo thứ tự thực tế sang EN_ROUTE khi chưa có điểm nào đang đi/đến/làm (Đ-39). */
async function promoteNextStop(db: TmsDriverDb, tripId: string): Promise<void> {
  const stops = sortStopsForRoute(await db.stops.where('tripId').equals(tripId).toArray());
  if (stops.some((s) => ACTIVE.has(s.status))) {
    return;
  }
  const next = stops.find((s) => s.status === 'PENDING');
  if (next) {
    await setStop(db, next.id, 'EN_ROUTE', {});
  }
}

function text(payload: Record<string, unknown>, key: string): string | null {
  const value = payload[key];
  return typeof value === 'string' && value.length > 0 ? value : null;
}

/** Điểm xong khi mọi việc còn hiệu lực đã kết thúc (bỏ qua việc đã huỷ hoặc chuyển xe, tab 2). */
async function recomputeStopDone(db: TmsDriverDb, stopId: string): Promise<void> {
  const tasks = (await db.tasks.where('stopId').equals(stopId).toArray()).filter(
    (t) => !IGNORED_TASK.has(t.status),
  );
  if (tasks.length > 0 && tasks.every((t) => FINISHED_TASK.has(t.status))) {
    // cùng quy tắc với máy chủ: toàn bộ thất bại là FAILED, có việc lỗi là xong có ngoại lệ
    const status = tasks.every((t) => t.status === 'FAILED')
      ? 'FAILED'
      : tasks.every((t) => t.status === 'DONE')
        ? 'DONE'
        : 'DONE_WITH_ISSUES';
    await advanceStop(db, stopId, status, {});
  }
}

/**
 * Đ-63: đơn không lấy được hàng thì ẩn các điểm giao còn chờ của đơn đó, trừ khi điểm lấy khác đã có hàng hoặc còn
 * chờ (cùng quy tắc với máy chủ).
 */
async function releaseDeliveries(db: TmsDriverDb, pickup: LocalTask): Promise<void> {
  const tasks = (await db.tasks.where('tripId').equals(pickup.tripId).toArray()).filter(
    (t) => t.data.orderId === pickup.data.orderId,
  );
  const open = new Set(['PENDING', 'DONE', 'DONE_WITH_ISSUES']);
  if (tasks.some((t) => t.data.type === 'PICKUP' && open.has(t.status))) {
    return;
  }
  for (const task of tasks.filter((t) => t.data.type === 'DELIVERY' && t.status === 'PENDING')) {
    await db.tasks.update(task.id, {
      status: 'CANCELLED',
      data: { ...task.data, status: 'CANCELLED' },
    });
    const rest = await db.tasks.where('stopId').equals(task.stopId).toArray();
    if (rest.every((t) => IGNORED_TASK.has(t.status))) {
      await setStop(db, task.stopId, 'CANCELLED', {});
    } else {
      await recomputeStopDone(db, task.stopId);
    }
  }
}

/**
 * Áp kết quả của một sự kiện lên bản sao trên máy. Dùng cả khi tài xế vừa bấm lẫn khi kéo chuyến từ máy
 * chủ về mà sự kiện còn trong hàng chờ, để màn hình không lùi về trạng thái cũ (tab 5 § đồng bộ).
 */
export async function applyLocalEffect(
  db: TmsDriverDb,
  ev: EffectEvent,
  opensShift = true,
): Promise<void> {
  const { tripId, stopId } = ev;
  switch (ev.type) {
    case 'TRIP_STARTED': {
      if (!tripId) {
        return;
      }
      const trip = await db.trips.get(tripId);
      if (trip && (trip.status === 'ACCEPTED' || trip.status === 'DISPATCHED')) {
        await db.trips.update(tripId, { status: 'IN_PROGRESS' });
      }
      // Km đầu để kiểm km cuối ngay trên máy; cờ ca để còn nút SOS khi chưa tải lại phiên
      const startKm = ev.payload['odometerKm'];
      if (trip && typeof startKm === 'number') {
        await db.trips.update(tripId, { data: { ...trip.data, odometerStartKm: startKm } });
      }
      if (opensShift) {
        await db.meta.put({ key: LOCAL_SHIFT_KEY, value: ev.deviceTime });
        await db.meta.delete(TRIPS_OUTDATED_KEY);
      }
      await promoteNextStop(db, tripId);
      return;
    }
    case 'STOP_ARRIVED':
      if (stopId) {
        await advanceStop(db, stopId, 'ARRIVED', { arrivedAt: ev.deviceTime });
      }
      return;
    case 'STOP_WORK_STARTED':
      if (stopId) {
        await advanceStop(db, stopId, 'IN_SERVICE', {
          workStartedAt: ev.deviceTime,
          handledBy: text(ev.payload, 'handledBy'),
        });
      }
      return;
    case 'TASK_COMPLETED': {
      if (ev.stopTaskId) {
        const task = await db.tasks.get(ev.stopTaskId);
        if (task && !FINISHED_TASK.has(task.status)) {
          await db.tasks.update(ev.stopTaskId, {
            status: 'DONE',
            data: { ...task.data, status: 'DONE' },
          });
        }
      }
      if (stopId) {
        await recomputeStopDone(db, stopId);
      }
      return;
    }
    case 'TASK_ISSUE_REPORTED':
    case 'TASK_FAILED': {
      // Đ-63: hàng chưa sẵn sàng là lấy hàng thất bại
      const failed = ev.type === 'TASK_FAILED' || ev.payload['issueType'] === 'NOT_READY';
      const status = failed ? 'FAILED' : 'DONE_WITH_ISSUES';
      if (ev.stopTaskId) {
        const task = await db.tasks.get(ev.stopTaskId);
        if (task && !FINISHED_TASK.has(task.status)) {
          await db.tasks.update(ev.stopTaskId, { status, data: { ...task.data, status } });
          if (failed && task.data.type === 'PICKUP') {
            await releaseDeliveries(db, task);
          }
        }
      }
      if (stopId) {
        await recomputeStopDone(db, stopId);
      }
      return;
    }
    case 'TRIP_COMPLETED':
      if (tripId) {
        await db.trips.update(tripId, { status: 'COMPLETED' });
      }
      return;
    case 'STOP_SKIPPED':
      if (stopId) {
        await advanceStop(db, stopId, 'SKIPPED', {});
        if (tripId) {
          await promoteNextStop(db, tripId);
        }
      }
      return;
    case 'STOPS_REORDERED': {
      const ids = ev.payload['stopIds'];
      if (Array.isArray(ids)) {
        for (const [index, id] of ids.entries()) {
          if (typeof id === 'string') {
            await setStop(db, id, null, { actualSeq: index + 1 });
          }
        }
      }
      if (tripId) {
        await promoteNextStop(db, tripId);
      }
      return;
    }
    case 'STOP_DEPARTED':
      if (stopId) {
        await setStop(db, stopId, null, { departedAt: ev.deviceTime });
        if (tripId) {
          await promoteNextStop(db, tripId);
        }
      }
      return;
    default:
  }
}

/**
 * Dựng lại kết quả của mọi sự kiện còn chờ hoặc đã bàn giao của một chuyến, theo đúng thứ tự thiết bị. Sự kiện đã bàn giao
 * không tự tới máy chủ nữa nên không mở ca trên máy (BR-28).
 */
export async function replayPendingEffects(db: TmsDriverDb, tripId: string): Promise<void> {
  const pending = (await localEffectEvents(db, await readOwner(db)))
    .filter((ev) => ev.tripId === tripId)
    .sort((a, b) => a.deviceTime.localeCompare(b.deviceTime) || a.createdAt - b.createdAt);
  for (const ev of pending) {
    await applyLocalEffect(db, ev, 'status' in ev);
  }
}
