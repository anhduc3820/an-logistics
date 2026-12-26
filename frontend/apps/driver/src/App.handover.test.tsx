import 'fake-indexeddb/auto';
import {
  configure,
  act,
  cleanup,
  fireEvent,
  render,
  screen,
  waitFor,
} from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { type DriverMeData } from './api/driverApi.js';
import { App } from './App.js';
import { driverDb, recordDriverAction } from './db/driverDb.js';
import { claimLocalTrips, forgetSession, saveCachedSession } from './session/sessionCache.js';
import { readSosRetryAt } from './sync/syncRetry.js';
import { raiseSos } from './trips/exceptionActions.js';
import { LOCAL_SHIFT_KEY } from './trips/localEffects.js';
import { vi } from './vi.js';

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });

const bootstrap = {
  openShift: { id: 's', startedAt: '2026-12-23T01:00:00Z', lastActivityAt: '2026-12-23T01:00:00Z' },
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
  serverTime: '2026-12-23T03:00:00Z',
};

interface SentEvent {
  eventId: string;
  type: string;
  reasonCode?: string;
}

// Mặc định 1 giây không đủ khi máy chạy nhiều bộ test cùng lúc
configure({ asyncUtilTimeout: 5000 });
vitest.setConfig({ testTimeout: 20_000 });

describe('Bàn giao và đăng xuất trong ứng dụng (EP-004-T03)', () => {
  let batch: (events: SentEvent[]) => Response;
  let boot: () => Response;
  let batches: string[][];
  let reports: string[][];

  const answer = (events: SentEvent[], result: string, status = 200, reasonCode?: string) =>
    json(
      {
        results: events.map((e) => ({ eventId: e.eventId, result, flags: [], reasonCode })),
        serverTime: '',
      },
      status,
    );
  const call = () => screen.queryByRole('link', { name: vi.emergency.call });
  const logout = async () => {
    fireEvent.click(await screen.findByRole('button', { name: vi.nav.shift }));
    fireEvent.click(screen.getByRole('button', { name: vi.home.logout }));
  };

  beforeEach(async () => {
    await Promise.all(driverDb.tables.map((table) => table.clear()));
    batches = [];
    reports = [];
    batch = (events) => answer(events, 'APPLIED');
    boot = () => json(bootstrap);
    vitest.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = input instanceof Request ? input.url : String(input);
      const events = () => (JSON.parse(init?.body as string) as { events: SentEvent[] }).events;
      if (url.endsWith('/api/v1/me')) {
        const me = {
          id: 'driver-1',
          companyId: 'c',
          fullName: 'Tài xế Thử',
          phone: '',
          mustChangePassword: false,
        } satisfies DriverMeData;
        return Promise.resolve(json(me));
      }
      if (url.includes('/driver/bootstrap')) return Promise.resolve(boot());
      if (url.includes('events:batch')) {
        batches.push(events().map((e) => e.eventId));
        return Promise.resolve().then(() => batch(events()));
      }
      if (url.includes('events/undeliverable')) {
        reports.push(events().map((e) => `${e.eventId}=${e.reasonCode ?? ''}`));
        return Promise.resolve(json({ accepted: events().map((e) => e.eventId) }));
      }
      return Promise.resolve(json({}, url.endsWith('/auth/logout') ? 200 : 404));
    });
    await claimLocalTrips(driverDb, 'driver-1');
  });

  afterEach(() => {
    cleanup();
    vitest.useRealTimers();
    vitest.restoreAllMocks();
  });

  it('TC-103-U2 việc bị từ chối được chuyển cho văn phòng, rồi đăng xuất được', async () => {
    await recordDriverAction(driverDb, { eventId: 'ev-1', type: 'STOP_ARRIVED' });
    batch = (events) => answer(events, 'REJECTED', 200, 'BAD');
    render(<App />);
    expect(await screen.findByText(vi.home.handedOver(1))).toBeInTheDocument();
    await logout();
    expect(await screen.findByText(vi.login.title)).toBeInTheDocument();
    expect(reports).toEqual([['ev-1=BAD']]);
    expect(await driverDb.outbox.count()).toBe(0);
  });

  it('TC-103-U2 mất mạng thì chưa đăng xuất được và nói rõ vì sao', async () => {
    await recordDriverAction(driverDb, { eventId: 'ev-1', type: 'STOP_ARRIVED' });
    batch = () => {
      throw new TypeError('Failed to fetch');
    };
    render(<App />);
    await logout();
    expect(await screen.findByText(vi.home.logoutBlockedPending)).toBeInTheDocument();
    expect(await driverDb.outbox.count()).toBe(1);
  });

  it('TC-103-U5 kết ca bị từ chối vẫn được báo dù sự kiện đã rời máy', async () => {
    batch = (events) => answer(events, 'REJECTED', 200, 'TRIP_IN_PROGRESS');
    render(<App />);
    fireEvent.click(await screen.findByRole('button', { name: vi.nav.shift }));
    fireEvent.click(screen.getByRole('button', { name: vi.home.endShift }));
    expect(await screen.findByText(vi.home.endShiftRejected)).toBeInTheDocument();
    expect(await driverDb.outbox.count()).toBe(0);
  });

  it('TC-014-U3 máy chủ đã đóng ca: vẫn gửi được SOS, máy không đọc vị trí (BR-28)', async () => {
    const getCurrentPosition = vitest.fn();
    Object.defineProperty(navigator, 'geolocation', {
      configurable: true,
      value: { getCurrentPosition, watchPosition: vitest.fn(), clearWatch: vitest.fn() },
    });
    await driverDb.meta.put({ key: LOCAL_SHIFT_KEY, value: '2026-12-23T01:00:00Z' });
    boot = () =>
      json({ ...bootstrap, openShift: null, consent: { ...bootstrap.consent, active: true } });
    render(<App />);

    fireEvent.pointerDown(await screen.findByRole('button', { name: vi.emergency.sos }));
    expect(
      await screen.findByText(vi.emergency.received, undefined, { timeout: 5000 }),
    ).toBeInTheDocument();
    expect(batches).toHaveLength(1);
    expect(getCurrentPosition).not.toHaveBeenCalled();
    Reflect.deleteProperty(navigator, 'geolocation');
  });

  it('TC-103-U13 bootstrap trả 426, SOS còn chờ: có số trực, chỉ SOS được gửi, 503 thì 20 giây sau thử lại', async () => {
    await saveCachedSession(driverDb, { driverName: 'Tài xế Thử', bootstrap });
    await recordDriverAction(driverDb, { eventId: 'ev-1', type: 'STOP_ARRIVED' });
    await raiseSos(driverDb, null);
    // Phiên trước đã hết: số trực và quyền gửi phải trở lại chỉ nhờ /me
    await forgetSession(driverDb);
    boot = () => json({ code: 'APP_VERSION_UNSUPPORTED', status: 426 }, 426);
    batch = () => json({ status: 503 }, 503);
    vitest.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] });
    render(<App />);

    expect(await screen.findByText(vi.upgrade.title)).toBeInTheDocument();
    expect(await screen.findByText(vi.emergency.offline)).toBeInTheDocument();
    expect(call()).toHaveAttribute('href', 'tel:19001000');
    // setInterval đang giả, waitFor của testing-library không chạy được
    // Đợi lượt đầu ghi xong giờ thử lại: còn giữ khoá SOS thì nhịp 20 giây kế tiếp bị bỏ qua (EP-004-R08)
    await vitest.waitFor(async () => {
      expect(await readSosRetryAt(driverDb)).toBeGreaterThan(0);
    });
    expect(batches).toHaveLength(1);

    batch = (events) => answer(events, 'REJECTED', 426, 'SHIFT_REQUIRED');
    act(() => {
      vitest.advanceTimersByTime(20_000);
    });
    expect(await screen.findByText(vi.emergency.received)).toBeInTheDocument();
    act(() => {
      vitest.advanceTimersByTime(60_000);
    });
    expect(batches).toHaveLength(2);
    expect(batches.flat()).not.toContain('ev-1');
    expect(reports).toHaveLength(1);
    expect(call()).toBeInTheDocument();
    expect(await driverDb.outbox.count()).toBe(2);
  });

  it('TC-103-U13 máy chủ nhận SOS của bản cũ: màn hình cập nhật vẫn có số trực tới khi bấm Đã hiểu', async () => {
    await saveCachedSession(driverDb, { driverName: 'Tài xế Thử', bootstrap });
    await raiseSos(driverDb, null);
    batch = (events) => answer(events, 'APPLIED', 426);
    render(<App />);
    expect(await screen.findByText(vi.upgrade.title)).toBeInTheDocument();
    expect(await screen.findByText(vi.emergency.received)).toBeInTheDocument();
    expect(call()).toBeInTheDocument();
    fireEvent.click(await screen.findByRole('button', { name: vi.actions.dismiss }));
    await waitFor(() => {
      expect(call()).toBeNull();
    });
  });
});
