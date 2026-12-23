import { type DriverEventLocationInput } from '../api/driverApi.js';
import { LOCAL_EFFECT_STATUSES, recordDriverAction, type TmsDriverDb } from '../db/driverDb.js';
import { saveAckedVersion } from './tripStore.js';

type Location = DriverEventLocationInput | null;

/**
 * Gọi mỗi lần tài xế mở một chuyến DISPATCHED. Máy chủ chỉ ghi mốc xem đầu tiên, nên gửi lại là vô hại;
 * nhờ vậy chuyến bị thu hồi rồi gửi lại vẫn được báo đã xem (BR-29).
 */
export async function markTripSeen(db: TmsDriverDb, tripId: string): Promise<boolean> {
  return db.transaction(
    'rw',
    [db.outbox, db.trips, db.stops, db.tasks, db.meta, db.blobs],
    async () => {
      const queued = await db.outbox
        .where('status')
        .anyOf(LOCAL_EFFECT_STATUSES)
        .filter((event) => event.type === 'TRIP_SEEN' && event.tripId === tripId)
        .count();
      if (queued > 0) {
        return false;
      }
      await recordDriverAction(db, { type: 'TRIP_SEEN', tripId });
      return true;
    },
  );
}

export async function acceptTrip(
  db: TmsDriverDb,
  tripId: string,
  location: Location,
): Promise<void> {
  await recordDriverAction(db, { type: 'TRIP_ACCEPTED', tripId, location }, async () => {
    await db.trips.update(tripId, { status: 'ACCEPTED' });
  });
}

export async function rejectTrip(
  db: TmsDriverDb,
  tripId: string,
  reasonCode: string,
  note: string,
  location: Location,
): Promise<void> {
  const payload = note.trim() ? { reasonCode, note: note.trim() } : { reasonCode };
  await recordDriverAction(db, { type: 'TRIP_REJECTED', tripId, location, payload }, async () => {
    await db.trips.update(tripId, { rejected: true });
  });
}

export async function acknowledgeChange(
  db: TmsDriverDb,
  tripId: string,
  waybillVersion: number,
  location: Location,
): Promise<void> {
  await recordDriverAction(
    db,
    { type: 'CHANGE_ACKNOWLEDGED', tripId, location, payload: { tripVersion: waybillVersion } },
    async () => {
      await db.trips.update(tripId, { ackedWaybillVersion: waybillVersion });
      await saveAckedVersion(db, tripId, waybillVersion);
    },
  );
}
