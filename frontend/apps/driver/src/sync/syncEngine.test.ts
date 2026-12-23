import 'fake-indexeddb/auto';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { type DriverEventItemPayload, type DriverEventsBatchOutcome } from '../api/driverApi.js';
import {
  hasPendingOutbox,
  isPendingOverdue,
  recordDriverAction,
  TmsDriverDb,
} from '../db/driverDb.js';
import { DriverSyncEngine, type SyncTransport } from './syncEngine.js';
import { claimLocalTrips } from '../session/sessionCache.js';

describe('DriverSyncEngine & Dexie offline outbox (P07-T05)', () => {
  let dbName: string;
  let db: TmsDriverDb;

  beforeEach(async () => {
    dbName = `tms-driver-test-${String(Date.now())}-${String(Math.random())}`;
    db = new TmsDriverDb(dbName);
    await claimLocalTrips(db, 'driver-1');
  });

  afterEach(async () => {
    await db.delete();
  });

  it('gửi theo đúng thứ tự deviceTime và xoá hàng chờ cho APPLIED/DUPLICATE/CONFLICT', async () => {
    await recordDriverAction(db, {
      eventId: 'ev-2',
      type: 'SHIFT_ENDED',
      deviceTime: '2026-12-06T03:02:00Z',
    });
    await recordDriverAction(db, {
      eventId: 'ev-1',
      type: 'SHIFT_ENDED',
      deviceTime: '2026-12-06T03:01:00Z',
    });
    await recordDriverAction(db, {
      eventId: 'ev-3',
      type: 'SHIFT_ENDED',
      deviceTime: '2026-12-06T03:03:00Z',
    });

    const receivedOrders: string[] = [];
    const conflicts: string[] = [];
    const transport: SyncTransport = {
      sendEventsBatch: vitest.fn(
        (
          _deviceId: string,
          events: DriverEventItemPayload[],
        ): Promise<DriverEventsBatchOutcome> => {
          receivedOrders.push(...events.map((e) => e.eventId));
          return Promise.resolve({
            results: [
              { eventId: 'ev-1', result: 'APPLIED', flags: [] },
              { eventId: 'ev-2', result: 'DUPLICATE', flags: [] },
              { eventId: 'ev-3', result: 'CONFLICT', flags: [] },
            ],
            serverTime: '2026-12-06T03:05:00Z',
            upgradeRequired: false,
          });
        },
      ),
      sendClientLogs: vitest.fn(() => Promise.resolve()),
      fetchDriverTrips: vitest.fn(() => Promise.resolve(null)),
    };

    const engine = new DriverSyncEngine(db, transport, {
      onConflict: (id) => conflicts.push(id),
    });
    const summary = await engine.syncNow();

    expect(receivedOrders).toEqual(['ev-1', 'ev-2', 'ev-3']);
    expect(summary.sentCount).toBe(3);
    expect(summary.removedCount).toBe(3);
    expect(conflicts).toEqual(['ev-3']);
    expect(await hasPendingOutbox(db)).toBe(false);
  });

  it('giữ hàng chờ khi lỗi mạng, giữ bền sau khi đóng/mở lại DB, và gửi thành công ở lần thử lại', async () => {
    await recordDriverAction(db, {
      eventId: 'ev-offline-1',
      type: 'SHIFT_ENDED',
      deviceTime: '2026-12-06T03:00:00Z',
    });

    let failNetwork = true;
    const transport: SyncTransport = {
      sendEventsBatch: vitest.fn((): Promise<DriverEventsBatchOutcome> => {
        if (failNetwork) {
          return Promise.reject(new Error('Network offline'));
        }
        return Promise.resolve({
          results: [{ eventId: 'ev-offline-1', result: 'APPLIED', flags: [] }],
          serverTime: '2026-12-06T03:05:00Z',
          upgradeRequired: false,
        });
      }),
      sendClientLogs: vitest.fn(() => Promise.resolve()),
      fetchDriverTrips: vitest.fn(() => Promise.resolve(null)),
    };

    const engine1 = new DriverSyncEngine(db, transport);
    await engine1.syncNow();
    expect(await hasPendingOutbox(db)).toBe(true);

    // Đóng và mở lại ứng dụng (re-open IndexedDB)
    db.close();
    db = new TmsDriverDb(dbName);
    const persisted = await db.outbox.get('ev-offline-1');
    expect(persisted?.status).toBe('PENDING');
    expect(persisted?.retryCount).toBe(1);

    // Có mạng lại → thử lại thành công
    failNetwork = false;
    const engine2 = new DriverSyncEngine(db, transport);
    const summary = await engine2.syncNow('manual');
    expect(summary.removedCount).toBe(1);
    expect(await hasPendingOutbox(db)).toBe(false);
  });

  it('giữ lại sự kiện REJECTED, đánh dấu lỗi và gửi log qua /driver/client-logs', async () => {
    await recordDriverAction(db, {
      eventId: 'ev-bad-1',
      type: 'UNKNOWN_EVENT',
      deviceTime: '2026-12-06T03:00:00Z',
    });

    const sendLogsMock = vitest.fn(() => Promise.resolve());
    const transport: SyncTransport = {
      sendEventsBatch: vitest.fn((): Promise<DriverEventsBatchOutcome> =>
        Promise.resolve({
          results: [{ eventId: 'ev-bad-1', result: 'REJECTED', flags: [] }],
          serverTime: '2026-12-06T03:05:00Z',
          upgradeRequired: false,
        }),
      ),
      sendClientLogs: sendLogsMock,
      fetchDriverTrips: vitest.fn(() => Promise.resolve(null)),
    };

    const engine = new DriverSyncEngine(db, transport);
    const summary = await engine.syncNow();

    expect(summary.rejectedCount).toBe(1);
    expect(sendLogsMock).toHaveBeenCalledTimes(1);
    const kept = await db.outbox.get('ev-bad-1');
    expect(kept?.status).toBe('REJECTED');
    expect(await hasPendingOutbox(db)).toBe(true);
  });

  it('khi nhận 426 vẫn dọn hàng chờ theo results[] rồi kích hoạt upgradeRequired (Đ-03)', async () => {
    await recordDriverAction(db, {
      eventId: 'ev-426-1',
      type: 'SHIFT_ENDED',
      deviceTime: '2026-12-06T03:00:00Z',
    });

    const onUpgradeRequired = vitest.fn();
    const transport: SyncTransport = {
      sendEventsBatch: vitest.fn((): Promise<DriverEventsBatchOutcome> =>
        Promise.resolve({
          results: [{ eventId: 'ev-426-1', result: 'APPLIED', flags: [] }],
          serverTime: '2026-12-06T03:05:00Z',
          upgradeRequired: true,
        }),
      ),
      sendClientLogs: vitest.fn(() => Promise.resolve()),
      fetchDriverTrips: vitest.fn(() => Promise.resolve(null)),
    };

    const engine = new DriverSyncEngine(db, transport, { onUpgradeRequired });
    const summary = await engine.syncNow();

    expect(summary.upgradeRequired).toBe(true);
    expect(onUpgradeRequired).toHaveBeenCalledTimes(1);
    expect(await hasPendingOutbox(db)).toBe(false);
  });

  it('cảnh báo khi hàng chờ vượt quá sync.pending_warn_min', async () => {
    const baseMs = Date.parse('2026-12-06T03:00:00Z');
    await recordDriverAction(db, {
      eventId: 'ev-old-1',
      type: 'SHIFT_ENDED',
      nowMs: baseMs,
    });

    expect(await isPendingOverdue(db, 30, baseMs + 29 * 60_000)).toBe(false);
    expect(await isPendingOverdue(db, 30, baseMs + 30 * 60_000)).toBe(true);
  });
});
