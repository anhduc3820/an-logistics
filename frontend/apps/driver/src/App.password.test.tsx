import 'fake-indexeddb/auto';
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { type DriverMeData } from './api/driverApi.js';
import { App } from './App.js';
import { driverDb, recordDriverAction } from './db/driverDb.js';
import { claimLocalTrips, loadCachedSession, saveCachedSession } from './session/sessionCache.js';
import { DriverSyncEngine, SYNC_INTERVAL_MS } from './sync/syncEngine.js';
import { raiseSos } from './trips/exceptionActions.js';
import { vi } from './vi.js';

const json = (body: unknown, status = 200) =>
  new Response(status === 204 ? null : JSON.stringify(body), { status });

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
  serverTime: '2026-12-24T03:00:00Z',
};

describe('Buộc đổi mật khẩu trước khi dùng ứng dụng (ENG-201)', () => {
  let mustChange: boolean;
  let batchStatus: number;
  let refuseTrips: boolean;
  let calls: string[];
  let sent: string[];
  let syncRuns: () => Promise<unknown>[];

  beforeEach(async () => {
    await Promise.all(driverDb.tables.map((table) => table.clear()));
    mustChange = true;
    batchStatus = 200;
    refuseTrips = false;
    calls = [];
    sent = [];
    vitest.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = input instanceof Request ? input.url : String(input);
      calls.push(url);
      if (url.endsWith('/api/v1/me')) {
        const me = {
          id: 'driver-1',
          companyId: 'c',
          fullName: 'Tài xế Thử',
          phone: '',
          mustChangePassword: mustChange,
        } satisfies DriverMeData;
        return Promise.resolve(json(me));
      }
      if (url.endsWith('/me/password')) {
        mustChange = false;
        return Promise.resolve(json(null, 204));
      }
      if (url.includes('/driver/bootstrap')) return Promise.resolve(json(bootstrap));
      if (url.includes('events:batch')) {
        const { events } = JSON.parse(init?.body as string) as { events: { eventId: string }[] };
        sent.push(...events.map((e) => e.eventId));
        return Promise.resolve(
          json(
            {
              results: events.map((e) => ({ eventId: e.eventId, result: 'APPLIED', flags: [] })),
              serverTime: '',
            },
            batchStatus,
          ),
        );
      }
      if (url.includes('/driver/trips') && refuseTrips && mustChange) {
        return Promise.resolve(json({ status: 403, code: 'PASSWORD_CHANGE_REQUIRED' }, 403));
      }
      if (url.includes('events/undeliverable')) {
        const { events } = JSON.parse(init?.body as string) as { events: { eventId: string }[] };
        return Promise.resolve(json({ accepted: events.map((e) => e.eventId) }));
      }
      return Promise.resolve(json({}, url.endsWith('/auth/logout') ? 200 : 404));
    });
    const syncNow = vitest.spyOn(DriverSyncEngine.prototype, 'syncNow');
    const sendWaitingSos = vitest.spyOn(DriverSyncEngine.prototype, 'sendWaitingSos');
    syncRuns = () =>
      [...syncNow.mock.results, ...sendWaitingSos.mock.results].map(
        (run) => run.value as Promise<unknown>,
      );
    await claimLocalTrips(driverDb, 'driver-1');
  });
  afterEach(async () => {
    cleanup();
    vitest.useRealTimers();
    // Lượt gửi còn dở dùng chung `driverDb`: không đợi thì nó gửi luôn việc của kiểm thử sau
    await Promise.allSettled(syncRuns());
    vitest.restoreAllMocks();
  });

  const change = () => {
    fireEvent.change(screen.getByLabelText(vi.password.current), { target: { value: 'tam-1234' } });
    for (const label of [vi.password.next, vi.password.confirm]) {
      fireEvent.change(screen.getByLabelText(label), { target: { value: 'Moi!2026#a' } });
    }
    fireEvent.click(screen.getByRole('button', { name: vi.password.submit }));
  };

  it('TC-201-U1 đổi xong vào thẳng trang chủ, không đăng nhập lại', async () => {
    render(<App />);
    expect(await screen.findByText(vi.password.forcedTitle)).toBeInTheDocument();
    expect(screen.queryByText(vi.trips.empty)).not.toBeInTheDocument();
    change();
    expect(await screen.findByText(vi.trips.empty)).toBeInTheDocument();
    expect(calls.some((url) => url.includes('/auth/login'))).toBe(false);
  });

  it('TC-201-U3 SOS đang chờ được gửi lại tới khi có người nhận; việc khác đi sau khi đổi', async () => {
    // `vitest.waitFor` dùng đồng hồ thật; `waitFor` của testing-library đứng yên khi setInterval bị thay
    vitest.useFakeTimers({ toFake: ['setInterval', 'clearInterval'] });
    await recordDriverAction(driverDb, { eventId: 'ev-1', type: 'STOP_ARRIVED', tripId: 't' });
    await raiseSos(driverDb, null);
    const sosId = (await driverDb.outbox.toArray()).find((e) => e.type === 'SOS_RAISED')?.eventId;
    batchStatus = 503;
    render(<App />);
    await vitest.waitFor(() => {
      expect(sent).toEqual([sosId]);
    });
    expect(screen.getByText(vi.password.forcedTitle)).toBeInTheDocument();
    expect(await screen.findByRole('alert')).toBeInTheDocument();

    batchStatus = 200;
    await act(async () => {
      // `sent` có trước khi lượt gửi đầu nhả khoá; hẹn giờ chạy lúc đó thì lượt sau bị bỏ qua
      await Promise.allSettled(syncRuns());
      await vitest.advanceTimersByTimeAsync(SYNC_INTERVAL_MS);
    });
    await vitest.waitFor(() => {
      expect(sent).toEqual([sosId, sosId]);
    });
    expect(await driverDb.outbox.get('ev-1')).toMatchObject({ status: 'PENDING' });

    change();
    await vitest.waitFor(() => {
      expect(sent).toContain('ev-1');
    });
  });

  it('TC-201-U2 mở lại lúc mất sóng thì không vào được chuyến', async () => {
    await saveCachedSession(driverDb, { driverName: 'Tài xế Thử', bootstrap });
    render(<App />);
    await screen.findByText(vi.password.forcedTitle);
    expect(await loadCachedSession(driverDb)).toBeNull();
    cleanup();

    vitest.spyOn(globalThis, 'fetch').mockRejectedValue(new TypeError('Failed to fetch'));
    render(<App />);
    expect(await screen.findByText(vi.login.title)).toBeInTheDocument();
  });

  it('đăng xuất được, kể cả khi phải trả lời về ảnh không gửi được (EP-008-V14)', async () => {
    await driverDb.blobs.put({
      blobId: 'b1',
      eventId: 'ev-2',
      ownerUserId: 'driver-1',
      status: 'FAILED',
    } as never);
    await recordDriverAction(driverDb, { eventId: 'ev-2', type: 'TASK_COMPLETED', tripId: 't' });
    await driverDb.outbox.update('ev-2', { status: 'QUARANTINED', lastError: 'PHOTO_REFUSED' });
    render(<App />);
    await screen.findByText(vi.password.forcedTitle);
    fireEvent.click(screen.getByRole('button', { name: vi.home.logout }));
    fireEvent.click(await screen.findByRole('button', { name: vi.home.logoutDropPhotos }));
    expect(await screen.findByText(vi.login.title)).toBeInTheDocument();
    expect(calls).toContain('/api/v1/auth/logout');
  });

  it('TC-501-U3 đang ở trang chủ mà máy chủ đòi đổi mật khẩu: mở màn hình đổi, giữ hàng chờ', async () => {
    mustChange = false;
    refuseTrips = true;
    render(<App />);
    await screen.findByText(vi.trips.empty);
    mustChange = true;
    await recordDriverAction(driverDb, { eventId: 'ev-3', type: 'STOP_ARRIVED', tripId: 't' });
    fireEvent(window, new Event('online'));
    expect(await screen.findByText(vi.password.forcedTitle)).toBeInTheDocument();
    expect(await loadCachedSession(driverDb)).toBeNull();
    expect(sent).toContain('ev-3');
  });

  it('tự đổi mật khẩu ở mục Ca của tôi', async () => {
    mustChange = false;
    render(<App />);
    fireEvent.click(await screen.findByRole('button', { name: vi.nav.shift }));
    fireEvent.click(screen.getByRole('button', { name: vi.password.open }));
    change();
    expect(await screen.findByText(vi.password.changed)).toBeInTheDocument();
    expect(screen.queryByLabelText(vi.password.current)).not.toBeInTheDocument();
  });
});
