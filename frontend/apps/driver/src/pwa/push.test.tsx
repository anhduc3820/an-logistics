import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi as vitest } from 'vitest';
import { TmsDriverDb } from '../db/driverDb.js';
import { PushOptIn } from '../screens/PushOptIn.js';
import { forgetSession } from '../session/sessionCache.js';
import { vi } from '../vi.js';
import { readPushMessage, tripIdFromUrl } from './pushMessage.js';
import { subscribeToPush } from './pushRegistration.js';

describe('Thông báo đẩy (P09-T05c, PLT-03)', () => {
  afterEach(() => {
    cleanup();
    vitest.unstubAllGlobals();
  });

  it('bấm thông báo mở đúng chuyến', () => {
    const message = readPushMessage(
      JSON.stringify({ type: 'TRIP_DISPATCHED', tripId: 'abc-1', title: 'Bạn có chuyến mới' }),
    );

    expect(message).toEqual({
      title: 'Bạn có chuyến mới',
      tripId: 'abc-1',
      url: '/driver/?trip=abc-1',
    });
    expect(tripIdFromUrl('?trip=abc-1')).toBe('abc-1');
    expect(tripIdFromUrl('')).toBeNull();
  });

  it('nội dung hỏng vẫn hiện được thông báo chung', () => {
    expect(readPushMessage('không phải json')).toEqual({
      title: null,
      tripId: null,
      url: '/driver/',
    });
  });

  it('chỉ xin quyền sau khi tài xế bấm nút', async () => {
    const requestPermission = vitest.fn(() => Promise.resolve('denied'));
    vitest.stubGlobal('Notification', { permission: 'default', requestPermission });
    render(<PushOptIn publicKey="BKey" />);

    expect(requestPermission).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: vi.push.enable }));

    await waitFor(() => {
      expect(requestPermission).toHaveBeenCalled();
    });
  });

  it('đăng xuất hoặc hết phiên thì gỡ đăng ký đẩy trên máy, kể cả khi mất sóng', async () => {
    const unsubscribe = vitest.fn(() => Promise.resolve(true));
    Object.defineProperty(navigator, 'serviceWorker', {
      configurable: true,
      value: {
        getRegistration: () =>
          Promise.resolve({
            pushManager: { getSubscription: () => Promise.resolve({ unsubscribe }) },
          }),
      },
    });
    const db = new TmsDriverDb(`tms-driver-push-${String(Math.random())}`);

    await forgetSession(db);

    expect(unsubscribe).toHaveBeenCalled();
    await db.delete();
    Reflect.deleteProperty(navigator, 'serviceWorker');
  });

  it('đổi khoá VAPID thì gỡ đăng ký cũ rồi mới đăng ký lại', async () => {
    const unsubscribe = vitest.fn(() => Promise.resolve(true));
    const subscribe = vitest.fn(() => Promise.resolve({ toJSON: () => ({}) }));
    const old = { unsubscribe, options: { applicationServerKey: new Uint8Array([9]).buffer } };
    const getSubscription = vitest.fn(() => Promise.resolve(old));
    Object.defineProperty(navigator, 'serviceWorker', {
      configurable: true,
      value: { ready: Promise.resolve({ pushManager: { getSubscription, subscribe } }) },
    });

    await subscribeToPush('BKey');

    expect(unsubscribe).toHaveBeenCalled();
    expect(subscribe).toHaveBeenCalled();
    Reflect.deleteProperty(navigator, 'serviceWorker');
  });

  it('chưa cấu hình khoá thì không hiện nút', () => {
    vitest.stubGlobal('Notification', { permission: 'default', requestPermission: vitest.fn() });
    render(<PushOptIn publicKey={null} />);

    expect(screen.queryByRole('button', { name: vi.push.enable })).not.toBeInTheDocument();
  });
});
