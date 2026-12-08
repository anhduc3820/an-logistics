import { type DriverBootstrapData } from '../api/driverApi.js';
import { type TmsDriverDb } from '../db/driverDb.js';
import { dropPushSubscription } from '../pwa/pushRegistration.js';
import { clearAckedVersions, clearLocalTrips } from '../trips/tripStore.js';

const SESSION_KEY = 'session';
const OWNER_KEY = 'tripsOwner';

export interface CachedSession {
  driverName: string;
  bootstrap: DriverBootstrapData;
}

/** Phiên lần gần nhất, để mở lại ứng dụng lúc mất sóng vẫn xem được chuyến (tab 5). */
export async function saveCachedSession(db: TmsDriverDb, session: CachedSession): Promise<void> {
  await db.meta.put({ key: SESSION_KEY, value: JSON.stringify(session) });
}

export async function loadCachedSession(db: TmsDriverDb): Promise<CachedSession | null> {
  const entry = await db.meta.get(SESSION_KEY);
  return entry ? (JSON.parse(entry.value) as CachedSession) : null;
}

export async function clearCachedSession(db: TmsDriverDb): Promise<void> {
  await db.meta.delete(SESSION_KEY);
}

/** Hết phiên hoặc đăng xuất: bỏ phiên, chuyến và người liên hệ; hàng chờ gửi giữ nguyên. */
export async function forgetSession(db: TmsDriverDb): Promise<void> {
  await clearCachedSession(db);
  await clearLocalTrips(db);
  await dropPushSubscription();
}

/** Người khác đăng nhập trên cùng máy: bỏ chuyến và người liên hệ của người trước (BR-19). */
export async function claimLocalTrips(db: TmsDriverDb, userId: string): Promise<void> {
  const owner = (await db.meta.get(OWNER_KEY))?.value;
  if (owner !== userId) {
    await clearLocalTrips(db);
    await clearAckedVersions(db);
    await db.meta.put({ key: OWNER_KEY, value: userId });
  }
}
