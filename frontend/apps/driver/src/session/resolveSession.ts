import { ApiError } from '@tms/api-client';
import { type DriverBootstrapData, fetchBootstrap, fetchMe } from '../api/driverApi.js';
import { type TmsDriverDb } from '../db/driverDb.js';
import { claimLocalTrips, forgetSession, loadCachedSession } from './sessionCache.js';

export const COMPANY_ID_KEY = 'companyId';

export type SessionOutcome =
  | { screen: 'home' | 'consent'; driverName: string; bootstrap: DriverBootstrapData }
  | { screen: 'login' | 'upgrade-required' };

function screenFor(bootstrap: DriverBootstrapData): 'home' | 'consent' {
  const { active, grantedAt, withdrawnAt } = bootstrap.consent;
  return !active && !grantedAt && !withdrawnAt ? 'consent' : 'home';
}

export async function resolveSession(db: TmsDriverDb): Promise<SessionOutcome> {
  try {
    // Chưa đăng nhập thì dừng ở /me, khỏi gọi thêm bootstrap để nhận 401 nữa
    const me = await fetchMe();
    // Trước bootstrap: bản cũ nhận 426 ở đó, mà SOS vẫn phải gửi được dưới đúng tên (EP-004-V26)
    await claimLocalTrips(db, me.userId);
    await db.meta.put({ key: COMPANY_ID_KEY, value: me.companyId });
    const bootstrap = await fetchBootstrap();
    return { screen: screenFor(bootstrap), driverName: me.fullName, bootstrap };
  } catch (err) {
    if (err instanceof ApiError && err.status === 426) {
      return { screen: 'upgrade-required' };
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
