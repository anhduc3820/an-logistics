import { ApiError } from '@tms/api-client';
import { type DriverBootstrapData, fetchBootstrap, fetchMe } from '../api/driverApi.js';
import { eventsOf, type TmsDriverDb } from '../db/driverDb.js';
import { PASSWORD_CHANGE_REQUIRED } from '../sync/syncRetry.js';
import { LOCAL_SHIFT_KEY, TRIPS_OUTDATED_KEY } from '../trips/localEffects.js';
import {
  claimLocalTrips,
  clearCachedSession,
  forgetSession,
  loadCachedSession,
} from './sessionCache.js';

export const COMPANY_ID_KEY = 'companyId';

export type SessionOutcome =
  | { screen: 'home' | 'consent'; driverName: string; bootstrap: DriverBootstrapData }
  | { screen: 'login' | 'upgrade-required' | 'change-password' };

function screenFor(bootstrap: DriverBootstrapData): 'home' | 'consent' {
  const { active, grantedAt, withdrawnAt } = bootstrap.consent;
  return !active && !grantedAt && !withdrawnAt ? 'consent' : 'home';
}

/**
 * Máy chủ báo không có ca (ca tự đóng, BR-27): bỏ dấu "trong ca" trên máy để không đọc vị trí ngoài ca (BR-28), và
 * chưa tin chuyến đang chạy trên máy cho tới khi tải lại chuyến. Còn `TRIP_STARTED` trên máy thì ca sẽ mở khi nó tới
 * máy chủ, nên giữ dấu.
 */
async function dropClosedShift(db: TmsDriverDb, userId: string): Promise<void> {
  if (!(await eventsOf(db, userId)).some((ev) => ev.type === 'TRIP_STARTED')) {
    await db.meta.delete(LOCAL_SHIFT_KEY);
    await db.meta.put({ key: TRIPS_OUTDATED_KEY, value: '1' });
  }
}

/** Bỏ phiên đã lưu để mở lại lúc mất sóng không vào được chuyến; chuyến và hàng chờ trên máy giữ nguyên. */
async function requirePasswordChange(db: TmsDriverDb): Promise<SessionOutcome> {
  await clearCachedSession(db);
  return { screen: 'change-password' };
}

export async function resolveSession(db: TmsDriverDb): Promise<SessionOutcome> {
  try {
    // Chưa đăng nhập thì dừng ở /me, khỏi gọi thêm bootstrap để nhận 401 nữa
    const me = await fetchMe();
    // Trước bootstrap: bản cũ nhận 426 ở đó, mà SOS vẫn phải gửi được dưới đúng tên (EP-004-V26)
    await claimLocalTrips(db, me.id);
    await db.meta.put({ key: COMPANY_ID_KEY, value: me.companyId });
    // Trước bootstrap: máy chủ từ chối bootstrap khi còn cờ này
    if (me.mustChangePassword) {
      return await requirePasswordChange(db);
    }
    const bootstrap = await fetchBootstrap();
    if (!bootstrap.openShift) {
      await dropClosedShift(db, me.id);
    }
    return { screen: screenFor(bootstrap), driverName: me.fullName, bootstrap };
  } catch (err) {
    if (err instanceof ApiError && err.status === 426) {
      return { screen: 'upgrade-required' };
    }
    if (err instanceof ApiError && err.code === PASSWORD_CHANGE_REQUIRED) {
      return requirePasswordChange(db);
    }
    if (err instanceof ApiError && (err.status === 401 || err.status === 403)) {
      await forgetSession(db);
      return { screen: 'login' };
    }
    // Mất sóng hoặc máy chủ lỗi: dùng phiên đã lưu nếu có
    const cached = await loadCachedSession(db);
    return cached ? { screen: screenFor(cached.bootstrap), ...cached } : { screen: 'login' };
  }
}
