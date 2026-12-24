import 'fake-indexeddb/auto';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { recordDriverAction, TmsDriverDb } from '../db/driverDb.js';
import { LOCAL_SHIFT_KEY } from '../trips/localEffects.js';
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
});
