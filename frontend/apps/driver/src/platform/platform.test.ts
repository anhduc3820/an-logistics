import { afterEach, describe, expect, it, vi as vitest } from 'vitest';
import * as driverApi from '../api/driverApi.js';
import { captureNativePhoto } from './camera.js';
import { detectPlatform } from './detectPlatform.js';
import { enableNativePush, nativePushPermission, onNativePushOpened } from './push.js';

const stamp = () => ({ at: new Date('2026-12-15T03:00:00Z'), location: null, tripCode: 'CX-1' });

function windowWith(options: { referrer?: string; capacitor?: object }) {
  return {
    document: { referrer: options.referrer ?? '' },
    ...(options.capacitor ? { Capacitor: options.capacitor } : {}),
  };
}

describe('Lớp platform (P23, DRV-01)', () => {
  afterEach(() => {
    vitest.unstubAllGlobals();
    vitest.restoreAllMocks();
  });

  describe('detectPlatform', () => {
    it('trình duyệt thường là web', () => {
      expect(detectPlatform(windowWith({}))).toBe('web');
      expect(detectPlatform(windowWith({ referrer: 'https://example.com/' }))).toBe('web');
    });

    it('TWA nhận qua referrer android-app://', () => {
      expect(detectPlatform(windowWith({ referrer: 'android-app://vn.anlogistics.driver' }))).toBe(
        'android-twa',
      );
    });

    it('vỏ Capacitor native là ios-native, Capacitor chạy trên web thì không', () => {
      const native = { isNativePlatform: () => true };
      const onWeb = { isNativePlatform: () => false };
      expect(detectPlatform(windowWith({ capacitor: native }))).toBe('ios-native');
      expect(detectPlatform(windowWith({ capacitor: onWeb }))).toBe('web');
    });
  });

  describe('camera native', () => {
    it('DRV-05: chỉ xin nguồn CAMERA, không cho chọn thư viện ảnh', async () => {
      const getPhoto = vitest.fn(() => Promise.resolve({}));
      vitest.stubGlobal('Capacitor', { Plugins: { Camera: { getPhoto } } });

      await expect(captureNativePhoto(stamp)).rejects.toThrow('CAMERA_UNAVAILABLE');

      expect(getPhoto).toHaveBeenCalledWith(
        expect.objectContaining({ source: 'CAMERA', saveToGallery: false, allowEditing: false }),
      );
    });

    it('không có plugin thì báo camera không dùng được', async () => {
      await expect(captureNativePhoto(stamp)).rejects.toThrow('CAMERA_UNAVAILABLE');
    });
  });

  describe('thông báo native', () => {
    it('không có plugin thì không hỗ trợ', async () => {
      expect(await nativePushPermission()).toBe('unsupported');
      expect(await enableNativePush()).toBe('unsupported');
    });

    it('bị từ chối quyền thì không đăng ký gì', async () => {
      const register = vitest.spyOn(driverApi, 'registerPushSubscription');
      vitest.stubGlobal('Capacitor', {
        Plugins: {
          PushNotifications: {
            requestPermissions: () => Promise.resolve({ receive: 'denied' }),
          },
        },
      });

      expect(await enableNativePush()).toBe('denied');
      expect(register).not.toHaveBeenCalled();
    });

    it('cho phép thì gửi mã APNs lên máy chủ với kênh APNS', async () => {
      const register = vitest.spyOn(driverApi, 'registerPushSubscription').mockResolvedValue();
      const token = 'ab'.repeat(32);
      vitest.stubGlobal('Capacitor', {
        Plugins: {
          PushNotifications: {
            requestPermissions: () => Promise.resolve({ receive: 'granted' }),
            checkPermissions: () => Promise.resolve({ receive: 'granted' }),
            addListener: (event: string, handler: (t: { value: string }) => void) => {
              if (event === 'registration') {
                handler({ value: token });
              }
              return Promise.resolve({ remove: () => Promise.resolve() });
            },
            register: () => Promise.resolve(),
          },
        },
      });

      expect(await enableNativePush()).toBe('granted');
      expect(register).toHaveBeenCalledWith(
        expect.objectContaining({ channel: 'APNS', apnsToken: token }),
      );
    });

    it('bấm thông báo mở đúng chuyến', () => {
      let handler: ((a: { notification: { data?: Record<string, unknown> } }) => void) | undefined;
      vitest.stubGlobal('Capacitor', {
        Plugins: {
          PushNotifications: {
            addListener: (_: string, h: typeof handler) => {
              handler = h;
              return Promise.resolve({ remove: () => Promise.resolve() });
            },
          },
        },
      });
      const open = vitest.fn();
      onNativePushOpened(open);

      handler?.({ notification: { data: { tripId: 'abc-1' } } });
      handler?.({ notification: { data: { tripId: '' } } });

      expect(open).toHaveBeenNthCalledWith(1, '/driver/?trip=abc-1');
      expect(open).toHaveBeenNthCalledWith(2, '/driver/');
    });
  });
});
