import { type DriverTrip, type DriverTripsPage } from '../api/driverApi.js';
import { type TmsDriverDb } from '../db/driverDb.js';

export const TRIPS_CURSOR_KEY = 'tripsCursor';

async function removeTripRows(db: TmsDriverDb, tripId: string): Promise<void> {
  await db.stops.where('tripId').equals(tripId).delete();
  await db.tasks.where('tripId').equals(tripId).delete();
}

/** Ghi đè bản sao của một chuyến bằng dữ liệu máy chủ (tab 5, mục đồng bộ). */
async function putTrip(db: TmsDriverDb, trip: DriverTrip, nowIso: string): Promise<void> {
  const { stops, ...header } = trip;
  await removeTripRows(db, trip.id);
  await db.trips.put({ id: trip.id, status: trip.status, updatedAt: nowIso, data: header });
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
}

/**
 * Áp một trang chuyến vào máy. Chuyến không còn trong visibleTripIds bị xoá cùng người liên hệ
 * (BR-19, Đ-37). Trả về true khi máy chủ cho thấy một chuyến mà máy chưa có: cần kéo lại toàn bộ.
 */
export async function applyTripsPage(
  db: TmsDriverDb,
  page: DriverTripsPage,
  isStale: () => boolean = () => false,
): Promise<boolean> {
  return db.transaction('rw', [db.trips, db.stops, db.tasks, db.meta], async () => {
    // Kiểm trong giao dịch: trang về sau khi đã đăng xuất thì không được ghi lại (BR-19)
    if (isStale()) {
      return false;
    }
    const nowIso = new Date().toISOString();
    for (const trip of page.trips) {
      await putTrip(db, trip, nowIso);
    }

    const visible = new Set(page.visibleTripIds);
    const localIds = (await db.trips.toCollection().primaryKeys()).map(String);
    for (const id of localIds.filter((id) => !visible.has(id))) {
      await db.trips.delete(id);
      await removeTripRows(db, id);
    }

    const local = new Set(localIds);
    page.trips.forEach((trip) => local.add(trip.id));
    const missing = page.visibleTripIds.some((id) => !local.has(id));
    if (missing) {
      await db.meta.delete(TRIPS_CURSOR_KEY);
    } else {
      await db.meta.put({ key: TRIPS_CURSOR_KEY, value: page.nextCursor });
    }
    return missing;
  });
}

/** Đăng xuất: không để chuyến và người liên hệ nằm lại trên máy. */
export async function clearLocalTrips(db: TmsDriverDb): Promise<void> {
  await db.transaction('rw', [db.trips, db.stops, db.tasks, db.meta], async () => {
    await Promise.all([db.trips.clear(), db.stops.clear(), db.tasks.clear()]);
    await db.meta.delete(TRIPS_CURSOR_KEY);
  });
}
