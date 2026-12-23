import { type DriverBootstrapData } from '../api/driverApi.js';
import {
  adoptOwnerlessEvents,
  NO_SESSION_KEY,
  OWNER_KEY,
  type TmsDriverDb,
} from '../db/driverDb.js';
import { dropPushSubscription } from '../pwa/pushRegistration.js';
import { clearRetryState, clearSosRetryAt } from '../sync/syncRetry.js';
import { LOCAL_SHIFT_KEY } from '../trips/localEffects.js';
import { saveSosHotline } from '../trips/sosNotice.js';
import { clearAckedVersions, clearLocalTrips } from '../trips/tripStore.js';

const SESSION_KEY = 'session';

export interface CachedSession {
  driverName: string;
  bootstrap: DriverBootstrapData;
}

/** Phiên lần gần nhất, để mở lại ứng dụng lúc mất sóng vẫn xem được chuyến (tab 5). */
export async function saveCachedSession(db: TmsDriverDb, session: CachedSession): Promise<void> {
  await db.meta.put({ key: SESSION_KEY, value: JSON.stringify(session) });
  await saveSosHotline(db, session.bootstrap.settings.sosHotline);
}

export async function loadCachedSession(db: TmsDriverDb): Promise<CachedSession | null> {
  const entry = await db.meta.get(SESSION_KEY);
  return entry ? (JSON.parse(entry.value) as CachedSession) : null;
}

export async function clearCachedSession(db: TmsDriverDb): Promise<void> {
  await db.meta.delete(SESSION_KEY);
}

/**
 * Hết phiên hoặc đăng xuất: bỏ phiên, chuyến và người liên hệ; hàng chờ gửi giữ nguyên. Từ đây không tab nào được gửi,
 * vì cookie có thể đã là của người khác trong khi máy còn ghi tên người cũ.
 */
export async function forgetSession(db: TmsDriverDb): Promise<void> {
  await db.meta.put({ key: NO_SESSION_KEY, value: '1' });
  await clearCachedSession(db);
  await clearLocalTrips(db);
  await dropPushSubscription();
}

/** Tài xế tự đăng xuất: bỏ thêm dấu vết của việc đã bàn giao. Hết phiên thì giữ, để đăng nhập lại không thấy việc cũ như chưa làm. */
export async function endSession(db: TmsDriverDb): Promise<void> {
  await forgetSession(db);
  await db.handedOver.clear();
}

/**
 * Đã biết ai đăng nhập. Người khác đăng nhập trên cùng máy: bỏ chuyến và người liên hệ của người trước (BR-19), cùng
 * thời gian chờ gửi lại và ca của họ. Việc chưa gửi của người trước nằm lại dưới tên họ.
 */
export async function claimLocalTrips(db: TmsDriverDb, userId: string): Promise<void> {
  await db.transaction(
    'rw',
    [db.trips, db.stops, db.tasks, db.meta, db.outbox, db.handedOver],
    async () => {
      await adoptOwnerlessEvents(db);
      const owner = (await db.meta.get(OWNER_KEY))?.value;
      if (owner !== userId) {
        await clearLocalTrips(db);
        await clearAckedVersions(db);
        await clearRetryState(db);
        await clearSosRetryAt(db);
        await db.meta.delete(LOCAL_SHIFT_KEY);
        // Chưa tải được phiên mới mà mất sóng thì không được mở lại phiên của người trước
        await clearCachedSession(db);
        await db.handedOver.clear();
        await db.meta.put({ key: OWNER_KEY, value: userId });
      }
      await db.meta.delete(NO_SESSION_KEY);
    },
  );
}
