import { useLiveQuery } from 'dexie-react-hooks';
import { type TmsDriverDb } from '../db/driverDb.js';
import { LOCAL_SHIFT_KEY, TRIPS_OUTDATED_KEY } from './localEffects.js';

/** Máy chủ chưa ghi nhận bắt đầu: chuyến chỉ chạy trên máy, có ca hay không là theo `LOCAL_SHIFT_KEY`. */
const NOT_STARTED = new Set(['DISPATCHED', 'ACCEPTED']);

/** Trong ca: theo lần tải phiên gần nhất, hoặc theo việc đã làm trên máy từ đó tới nay (BR-27). */
export function useInShift(db: TmsDriverDb, hasOpenShift: boolean): boolean {
  const local = useLiveQuery(async () => {
    const opened = await db.meta.get(LOCAL_SHIFT_KEY);
    if (opened === undefined && (await db.meta.get(TRIPS_OUTDATED_KEY)) !== undefined) {
      return false;
    }
    const running = await db.trips
      .filter(
        (t) =>
          (t.status === 'IN_PROGRESS' || t.status === 'TRANSFERRED') &&
          !NOT_STARTED.has(t.data.status),
      )
      .count();
    return opened !== undefined || running > 0;
  }, [db]);
  return hasOpenShift || local === true;
}
