import 'fake-indexeddb/auto';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { TmsDriverDb } from '../db/driverDb.js';
import { vi } from '../vi.js';
import { EmergencyBar, IncidentReport, SOS_HOLD_MS } from './EmergencyBar.js';
import { raiseSos } from '../trips/exceptionActions.js';
import { SOS_ANSWER_WAIT_MS } from '../trips/sosNotice.js';
import { claimLocalTrips } from '../session/sessionCache.js';

describe('Nút SOS (DRV-08, Đ-19)', () => {
  let db: TmsDriverDb;

  beforeEach(async () => {
    db = new TmsDriverDb(`tms-sos-${String(Math.random())}`);
    await claimLocalTrips(db, 'driver-1');
  });
  afterEach(async () => {
    cleanup();
    await db.delete();
  });

  const show = ({ isOnline = false, hotline = '0900000000' } = {}) => {
    render(
      <EmergencyBar
        db={db}
        hotline={hotline}
        isOnline={isOnline}
        captureLocation={() => Promise.resolve(null)}
        onQueued={() => undefined}
      />,
    );
  };
  const sosButton = () => screen.getByRole('button', { name: vi.emergency.sos });
  const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms));

  it('bấm nhả sớm thì không gửi', async () => {
    show();
    fireEvent.pointerDown(sosButton());
    fireEvent.pointerUp(sosButton());
    await wait(SOS_HOLD_MS + 200);

    expect(await db.outbox.count()).toBe(0);
  }, 10_000);

  it('giữ 2 giây: ghi SOS_RAISED, báo chưa gửi được và có nút gọi số trực', async () => {
    show();
    fireEvent.pointerDown(sosButton());

    await waitFor(
      async () => {
        expect(await db.outbox.count()).toBe(1);
      },
      { timeout: SOS_HOLD_MS + 2000 },
    );
    expect((await screen.findByRole('alert')).textContent).toBe(vi.emergency.offline);
    expect(screen.getByRole('link', { name: vi.emergency.call }).getAttribute('href')).toBe(
      'tel:0900000000',
    );
  }, 10_000);

  it('trạng thái ca đổi trong lúc giữ nút: theo trạng thái lúc gửi, không theo lúc nhấn (BR-28)', async () => {
    const calls: string[] = [];
    const bar = (name: string) => (
      <EmergencyBar
        db={db}
        hotline=""
        isOnline={false}
        captureLocation={() => {
          calls.push(name);
          return Promise.resolve(null);
        }}
        onQueued={() => undefined}
      />
    );
    const { rerender } = render(bar('lúc nhấn'));
    fireEvent.pointerDown(sosButton());
    rerender(bar('lúc gửi'));
    await waitFor(
      () => {
        expect(calls).toEqual(['lúc gửi']);
      },
      { timeout: SOS_HOLD_MS + 2000 },
    );
  }, 10_000);

  it('Đ-19 lời nhắc gọi số trực còn sau khi mở lại ứng dụng và khi đã hết ca, tới khi bấm Đã hiểu', async () => {
    await raiseSos(db, null);
    await db.outbox.clear();
    show();

    expect(await screen.findByRole('link', { name: vi.emergency.call })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: vi.actions.dismiss }));
    await waitFor(() => {
      expect(screen.queryByRole('link', { name: vi.emergency.call })).toBeNull();
    });
  });

  it('TC-014-U1 ngoài ca vẫn có nút SOS, không có biểu mẫu sự cố', async () => {
    show();
    render(
      <IncidentReport
        db={db}
        hasOpenShift={false}
        reasons={[]}
        captureLocation={() => Promise.resolve(null)}
        onQueued={() => undefined}
      />,
    );

    expect(sosButton()).toBeInTheDocument();
    await wait(50);
    expect(screen.queryByRole('button', { name: vi.emergency.report })).toBeNull();
  });

  describe('TC-014-U2 lời báo theo kết quả thật', () => {
    const alertText = async (text: string) => {
      await waitFor(() => {
        expect(screen.getByRole('alert').textContent).toBe(text);
      });
    };
    const call = () => screen.queryByRole('link', { name: vi.emergency.call });
    const change = (patch: Record<string, unknown>) => db.outbox.toCollection().modify(patch);

    it('đang gửi: chưa cho bấm Đã hiểu, để không bỏ lỡ lời từ chối', async () => {
      await raiseSos(db, null);
      show({ isOnline: true });
      await alertText(vi.emergency.sent);
      expect(call()).toBeInTheDocument();
      expect(screen.queryByRole('button', { name: vi.actions.dismiss })).toBeNull();
    });

    it('máy chủ nhận: đã tới văn phòng, vẫn có nút gọi', async () => {
      await raiseSos(db, null);
      show({ isOnline: true });
      await alertText(vi.emergency.sent);
      await db.outbox.clear();
      await alertText(vi.emergency.received);
      expect(call()).toBeInTheDocument();
    });

    it('bị từ chối: chưa tới; văn phòng xác nhận thì là đã tới (EP-007-V09)', async () => {
      await raiseSos(db, null);
      await change({ status: 'REJECTED', retryCount: 1 });
      show({ isOnline: true });
      await alertText(vi.emergency.offline);
      await change({ reportedAt: Date.now() });
      await alertText(vi.emergency.received);
      expect(call()).toBeInTheDocument();
    });

    it('quá 30 giây không ai trả lời, tính từ lúc bấm kể cả khi mở lại ứng dụng', async () => {
      await raiseSos(db, null);
      await change({ createdAt: Date.now() - SOS_ANSWER_WAIT_MS + 500 });
      show({ isOnline: true });
      await alertText(vi.emergency.sent);
      await alertText(vi.emergency.offline);
    });

    it('mở lại khi mất mạng: chưa tới, có số gọi ngay', async () => {
      await raiseSos(db, null);
      show({ isOnline: false });
      await alertText(vi.emergency.offline);
      expect(call()).toBeInTheDocument();
    });

    it('chưa khai số trực: nhắc gọi văn phòng, không có nút gọi', async () => {
      await raiseSos(db, null);
      show({ isOnline: false, hotline: '' });
      await alertText(vi.emergency.noHotline.offline);
      expect(call()).toBeNull();
    });
  });
});
