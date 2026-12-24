import 'fake-indexeddb/auto';
import { renderHook, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { recordDriverAction, TmsDriverDb } from '../db/driverDb.js';
import { settleHandedOver } from '../sync/handover.js';
import { applyLocalEffect, LOCAL_SHIFT_KEY } from '../trips/localEffects.js';
import { applyTripsPage } from '../trips/tripStore.js';
import { useInShift } from '../trips/useInShift.js';
import { resolveSession } from './resolveSession.js';
import { claimLocalTrips } from './sessionCache.js';

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });

describe('TC-014-U3 dấu trong ca trên máy (DR-02, BR-28)', () => {
  let db: TmsDriverDb;
  let openShift: unknown;
  let bootStatus: number;

  beforeEach(async () => {
    db = new TmsDriverDb(`tms-session-${String(Math.random())}`);
    openShift = null;
    bootStatus = 200;
    vitest.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const url = input instanceof Request ? input.url : String(input);
      return Promise.resolve(
        url.includes('/driver/bootstrap')
          ? json({ openShift, consent: { active: true } }, bootStatus)
          : json({ id: 'driver-1', companyId: 'c', fullName: 'Tài xế Thử', phone: '' }),
      );
    });
    await claimLocalTrips(db, 'driver-1');
    await db.meta.put({ key: LOCAL_SHIFT_KEY, value: '2026-12-24T01:00:00Z' });
  });
  afterEach(async () => {
    vitest.restoreAllMocks();
    await db.delete();
  });
  const mark = () => db.meta.get(LOCAL_SHIFT_KEY);

  it('máy chủ báo không có ca: bỏ dấu', async () => {
    await resolveSession(db);
    expect(await mark()).toBeUndefined();
  });

  it('TRIP_STARTED còn trên máy: giữ dấu', async () => {
    await recordDriverAction(db, { type: 'TRIP_STARTED' });
    await resolveSession(db);
    expect(await mark()).toBeDefined();
  });

  it('còn ca đang mở, hoặc không hỏi được máy chủ: giữ dấu', async () => {
    openShift = { id: 's' };
    await resolveSession(db);
    expect(await mark()).toBeDefined();

    openShift = null;
    bootStatus = 503;
    await resolveSession(db);
    expect(await mark()).toBeDefined();
  });

  describe('chuyến cũ còn trên máy (EP-007-R02)', () => {
    const oldTrip = (status: string) =>
      db.trips.put({
        id: 't1',
        status,
        updatedAt: '2026-12-23T01:00:00Z',
        data: {},
        ackedWaybillVersion: 1,
        rejected: false,
      } as never);
    const settle = () => new Promise((resolve) => setTimeout(resolve, 100));

    it.each(['IN_PROGRESS', 'TRANSFERRED'])(
      '%s: máy chủ báo không có ca thì không còn tính là trong ca',
      async (status) => {
        await oldTrip(status);
        await resolveSession(db);
        const { result } = renderHook(() => useInShift(db, false));
        await settle();
        expect(result.current).toBe(false);
      },
    );

    it('không hỏi được máy chủ: chuyến đang chạy vẫn tính là trong ca', async () => {
      await oldTrip('IN_PROGRESS');
      await db.meta.delete(LOCAL_SHIFT_KEY);
      bootStatus = 503;
      await resolveSession(db);
      const { result } = renderHook(() => useInShift(db, false));
      await waitFor(() => {
        expect(result.current).toBe(true);
      });
    });

    it('đã tải lại chuyến: chuyến đang chạy lại tính là trong ca', async () => {
      await oldTrip('IN_PROGRESS');
      await resolveSession(db);
      const { result } = renderHook(() => useInShift(db, false));
      await settle();
      expect(result.current).toBe(false);
      await applyTripsPage(db, { trips: [], visibleTripIds: ['t1'], nextCursor: 'c' });
      await waitFor(() => {
        expect(result.current).toBe(true);
      });
    });

    it('bắt đầu chuyến trước khi tải lại: trong ca ngay', async () => {
      await oldTrip('ACCEPTED');
      await resolveSession(db);
      await applyLocalEffect(db, {
        type: 'TRIP_STARTED',
        tripId: 't1',
        stopId: null,
        stopTaskId: null,
        deviceTime: '2026-12-24T02:00:00Z',
        payload: {},
      });
      const { result } = renderHook(() => useInShift(db, false));
      await waitFor(() => {
        expect(result.current).toBe(true);
      });
    });

    describe('bắt đầu chuyến đã bàn giao cho văn phòng (EP-007-R09)', () => {
      const pageWith = (status: string) =>
        ({
          trips: [{ id: 't1', status, waybillVersion: 1, stops: [] }],
          visibleTripIds: ['t1'],
          nextCursor: 'c',
        }) as never;
      const start = () => recordDriverAction(db, { type: 'TRIP_STARTED', tripId: 't1' });

      it.each([
        ['ACCEPTED', false],
        ['COMPLETED', false],
        ['IN_PROGRESS', true],
      ])('tải lại chuyến %s: theo máy chủ, trong ca = %s', async (status, inShift) => {
        const { eventId } = await start();
        await db.outbox.update(eventId, { status: 'QUARANTINED' });
        await settleHandedOver(db, await db.outbox.toArray(), false, 1);
        expect(await db.handedOver.count()).toBe(1);

        await resolveSession(db);
        await applyTripsPage(db, pageWith(status));

        const { result } = renderHook(() => useInShift(db, false));
        await settle();
        expect(result.current).toBe(inShift);
        expect(await mark()).toBeUndefined();
      });

      it('còn chờ gửi thì tải lại chuyến vẫn là trong ca', async () => {
        await start();
        await db.meta.delete(LOCAL_SHIFT_KEY);
        await resolveSession(db);
        await applyTripsPage(db, pageWith('ACCEPTED'));

        const { result } = renderHook(() => useInShift(db, false));
        await waitFor(() => {
          expect(result.current).toBe(true);
        });
        expect(await mark()).toBeDefined();
      });
    });
  });
});
