import 'fake-indexeddb/auto';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { type DriverMeData } from './api/driverApi.js';
import { App } from './App.js';
import { driverDb, recordDriverAction } from './db/driverDb.js';
import { claimLocalTrips, loadCachedSession, saveCachedSession } from './session/sessionCache.js';
import { vi } from './vi.js';

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

describe('Driver PWA shell (P07-T04)', () => {
  const originalUserAgent = navigator.userAgent;

  beforeEach(async () => {
    window.localStorage.clear();
    await driverDb.meta.clear();
  });

  afterEach(() => {
    cleanup();
    vitest.restoreAllMocks();
    Object.defineProperty(window.navigator, 'userAgent', {
      configurable: true,
      value: originalUserAgent,
    });
  });

  it('hiển thị màn hình đăng nhập khi chưa có phiên', async () => {
    vitest
      .spyOn(globalThis, 'fetch')
      .mockResolvedValue(jsonResponse({ code: 'UNAUTHENTICATED' }, 401));
    render(<App />);
    await waitFor(() => {
      expect(screen.getByText(vi.login.title)).toBeInTheDocument();
    });
  });

  it('chặn đăng nhập trên iPhone khi chưa mở từ Màn hình chính (standalone)', () => {
    Object.defineProperty(window.navigator, 'userAgent', {
      configurable: true,
      value: 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15',
    });
    render(<App />);
    expect(screen.getByText(vi.install.title)).toBeInTheDocument();
    expect(screen.getByText(vi.install.iosBlockedNotice)).toBeInTheDocument();
    expect(screen.queryByText(vi.install.continueToLogin)).not.toBeInTheDocument();
  });

  it('hiện màn hình đồng ý vị trí trước khi dùng GPS khi tài xế chưa từng đồng ý', async () => {
    const geoSpy = vitest.fn();
    Object.defineProperty(window.navigator, 'geolocation', {
      configurable: true,
      value: { getCurrentPosition: geoSpy, watchPosition: geoSpy },
    });

    vitest.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url =
        typeof input === 'string' ? input : input instanceof Request ? input.url : String(input);
      if (url.includes('/api/v1/me')) {
        return Promise.resolve(
          jsonResponse({ id: 'u1', fullName: 'Nguyễn Văn Tài', phone: '+84901000005' }),
        );
      }
      if (url.includes('/api/v1/driver/bootstrap')) {
        return Promise.resolve(
          jsonResponse({
            openShift: null,
            settings: {
              syncPendingWarnMin: 30,
              driverMinAppVersion: '1.0.0',
              sosHotline: '19001000',
              driverHistoryDays: 7,
              shiftAutoCloseIdleH: 2,
            },
            reasonCodes: [],
            consent: { active: false, policyVersion: null, grantedAt: null, withdrawnAt: null },
            serverTime: '2026-12-06T03:00:00Z',
          }),
        );
      }
      return Promise.resolve(jsonResponse({}, 404));
    });

    render(<App />);
    await waitFor(() => {
      expect(screen.getByText(vi.consent.title)).toBeInTheDocument();
    });
    expect(geoSpy).not.toHaveBeenCalled();
  });

  const bootstrap = {
    openShift: null,
    settings: {
      syncPendingWarnMin: 30,
      driverMinAppVersion: '1.0.0',
      sosHotline: '19001000',
      driverHistoryDays: 7,
      shiftAutoCloseIdleH: 2,
    },
    reasonCodes: [],
    consent: {
      active: false,
      policyVersion: null,
      grantedAt: '2026-12-01T00:00:00Z',
      withdrawnAt: null,
    },
    serverTime: '2026-12-06T03:00:00Z',
  };

  it('mở lại khi mất sóng vẫn vào được màn hình chính bằng phiên đã lưu', async () => {
    await saveCachedSession(driverDb, { driverName: 'Tài xế Thử', bootstrap });
    vitest.spyOn(globalThis, 'fetch').mockRejectedValue(new TypeError('Failed to fetch'));

    render(<App />);

    await waitFor(() => {
      expect(screen.getByText('Tài xế Thử')).toBeInTheDocument();
    });
  });

  it('phiên hết hạn (401) thì về đăng nhập và bỏ phiên đã lưu', async () => {
    await saveCachedSession(driverDb, { driverName: 'Tài xế Thử', bootstrap });
    vitest
      .spyOn(globalThis, 'fetch')
      .mockImplementation(() => Promise.resolve(jsonResponse({ code: 'UNAUTHENTICATED' }, 401)));

    render(<App />);

    await waitFor(() => {
      expect(screen.getByText(vi.login.title)).toBeInTheDocument();
    });
    expect(await loadCachedSession(driverDb)).toBeNull();
  });

  it('TC-101-U5 tài xế B đăng xuất được khi việc của A còn trên máy, việc của A nằm lại', async () => {
    await claimLocalTrips(driverDb, 'driver-a');
    await recordDriverAction(driverDb, { eventId: 'ev-a', type: 'STOP_ARRIVED', tripId: 't' });
    const calls: string[] = [];
    vitest.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = input instanceof Request ? input.url : String(input);
      calls.push(url);
      if (url.endsWith('/api/v1/me')) {
        const me = {
          id: 'driver-b',
          companyId: 'c',
          fullName: 'Tài xế B',
          phone: '',
          mustChangePassword: false,
        } satisfies DriverMeData;
        return Promise.resolve(jsonResponse(me));
      }
      return Promise.resolve(
        url.includes('/driver/bootstrap')
          ? jsonResponse(bootstrap)
          : jsonResponse({}, url.endsWith('/auth/logout') ? 200 : 404),
      );
    });
    render(<App />);
    expect(await screen.findByText(vi.home.foreignEvents(1))).toBeInTheDocument();
    expect(screen.getByText(vi.home.allSynced)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: vi.nav.shift }));
    fireEvent.click(screen.getByRole('button', { name: vi.home.logout }));

    expect(await screen.findByText(vi.login.title)).toBeInTheDocument();
    expect(calls).toContain('/api/v1/auth/logout');
    expect(calls.some((url) => url.includes('events:batch'))).toBe(false);
    expect(await driverDb.outbox.get('ev-a')).toMatchObject({
      ownerUserId: 'driver-a',
      status: 'PENDING',
    });
    await driverDb.outbox.clear();
  });

  it('không mở được dữ liệu trên máy (ví dụ hết bộ nhớ) thì báo rõ, không treo ở màn hình tải', async () => {
    vitest
      .spyOn(globalThis, 'fetch')
      .mockImplementation(() => Promise.resolve(jsonResponse({ code: 'UNAUTHENTICATED' }, 401)));
    vitest.spyOn(driverDb.meta, 'put').mockRejectedValue(new Error('QuotaExceededError'));
    render(<App />);
    expect(await screen.findByRole('alert')).toHaveTextContent(vi.storageError);
  });
});
