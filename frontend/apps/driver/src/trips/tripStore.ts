import { type DriverTrip, type DriverTripsPage } from '../api/driverApi.js';
import { localEffectEvents, readOwner, type TmsDriverDb } from '../db/driverDb.js';
import { replayPendingEffects, TRIPS_OUTDATED_KEY } from './localEffects.js';

export const TRIPS_CURSOR_KEY = 'tripsCursor';

/**
 * Phiên bản đã xem nằm ở meta để sống qua đăng xuất và hết phiên: không chứa dữ liệu cá nhân, và thay đổi
 * chưa bấm "Đã xem" không được tự biến mất (tab 5).
 */
const ACKED_PREFIX = 'acked:';

export async function saveAckedVersion(
  db: TmsDriverDb,
  tripId: string,
  version: number,
): Promise<void> {
  await db.meta.put({ key: `${ACKED_PREFIX}${tripId}`, value: String(version) });
}

export async function clearAckedVersions(db: TmsDriverDb): Promise<void> {
  await db.meta.where('key').startsWith(ACKED_PREFIX).delete();
}

async function removeTripRows(db: TmsDriverDb, tripId: string): Promise<void> {
  await db.stops.where('tripId').equals(tripId).delete();
  await db.tasks.where('tripId').equals(tripId).delete();
}

/** Ghi đè bản sao của một chuyến bằng dữ liệu máy chủ (tab 5, mục đồng bộ). */
async function putTrip(db: TmsDriverDb, trip: DriverTrip, nowIso: string): Promise<void> {
  const { stops, ...header } = trip;
  const stored = await db.meta.get(`${ACKED_PREFIX}${trip.id}`);
  const acked = stored ? Number(stored.value) : trip.waybillVersion;
  await saveAckedVersion(db, trip.id, acked);
  // Thao tác còn trong hàng chờ chưa tới máy chủ: giữ kết quả của nó trên máy
  const pending = new Set(
    (await localEffectEvents(db, await readOwner(db)))
      .filter((event) => event.tripId === trip.id)
      .map((event) => event.type),
  );
  const accepted = trip.status === 'DISPATCHED' && pending.has('TRIP_ACCEPTED');
  await removeTripRows(db, trip.id);
  await db.trips.put({
    id: trip.id,
    status: accepted ? 'ACCEPTED' : trip.status,
    updatedAt: nowIso,
    data: header,
    ackedWaybillVersion: acked,
    rejected: pending.has('TRIP_REJECTED'),
  });
  for (const { tasks, ...stop } of stops) {
    await db.stops.put({
      id: stop.id,
      tripId: trip.id,
      seq: stop.seq,
      status: stop.status,
      data: stop,
    });
    for (const task of tasks) {
      await db.tasks.put({
        id: task.id,
        stopId: stop.id,
        tripId: trip.id,
        status: task.status,
        data: task,
      });
    }
  }
  // Thao tác còn chờ gửi (kể cả chờ ảnh lên S3) phải còn hiện trên máy sau khi ghi đè bằng bản máy chủ
  await replayPendingEffects(db, trip.id);
}

/**
 * Áp một trang chuyến vào máy. Chuyến không còn trong visibleTripIds bị xoá cùng người liên hệ
 * (BR-19, Đ-37). Trả về true khi máy chủ cho thấy một chuyến mà máy chưa có: cần kéo lại toàn bộ.
 */
export async function applyTripsPage(
  db: TmsDriverDb,
  page: DriverTripsPage,
  isStale: () => boolean | Promise<boolean> = () => false,
): Promise<boolean> {
  return db.transaction(
    'rw',
    [db.trips, db.stops, db.tasks, db.meta, db.outbox, db.handedOver],
    async () => {
      // Kiểm trong giao dịch: trang về sau khi đã đăng xuất hoặc đổi người thì không được ghi lại (BR-19)
      if (await isStale()) {
        return false;
      }
      await db.meta.delete(TRIPS_OUTDATED_KEY);
      const nowIso = new Date().toISOString();
      for (const trip of page.trips) {
        await putTrip(db, trip, nowIso);
      }

      const visible = new Set(page.visibleTripIds);
      const localIds = (await db.trips.toCollection().primaryKeys()).map(String);
      for (const id of localIds.filter((id) => !visible.has(id))) {
        await db.trips.delete(id);
        await removeTripRows(db, id);
        await db.meta.delete(`${ACKED_PREFIX}${id}`);
      }

      await db.handedOver.filter((ev) => ev.tripId !== null && !visible.has(ev.tripId)).delete();

      const local = new Set(localIds);
      page.trips.forEach((trip) => local.add(trip.id));
      const missing = page.visibleTripIds.some((id) => !local.has(id));
      if (missing) {
        await db.meta.delete(TRIPS_CURSOR_KEY);
      } else {
        await db.meta.put({ key: TRIPS_CURSOR_KEY, value: page.nextCursor });
      }
      return missing;
    },
  );
}

/** Đăng xuất: không để chuyến và người liên hệ nằm lại trên máy. */
export async function clearLocalTrips(db: TmsDriverDb): Promise<void> {
  await db.transaction('rw', [db.trips, db.stops, db.tasks, db.meta], async () => {
    await Promise.all([db.trips.clear(), db.stops.clear(), db.tasks.clear()]);
    await db.meta.delete(TRIPS_CURSOR_KEY);
  });
}
