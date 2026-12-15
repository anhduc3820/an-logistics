import { registerPushSubscription } from '../api/driverApi.js';
import { driverDb, getOrCreateDbDeviceId } from '../db/driverDb.js';
import { readPushMessage } from '../pwa/pushMessage.js';
import { capacitorOf } from './detectPlatform.js';

interface PluginHandle {
  remove(): Promise<void>;
}

/** Một phần của plugin Push Notifications (`@capacitor/push-notifications`) mà ứng dụng dùng. */
interface PushNotificationsPlugin {
  requestPermissions(): Promise<{ receive: string }>;
  checkPermissions(): Promise<{ receive: string }>;
  register(): Promise<void>;
  addListener(
    event: 'registration',
    handler: (token: { value: string }) => void,
  ): Promise<PluginHandle>;
  addListener(
    event: 'pushNotificationActionPerformed',
    handler: (action: { notification: { data?: Record<string, unknown> } }) => void,
  ): Promise<PluginHandle>;
}

function plugin(): PushNotificationsPlugin | undefined {
  return capacitorOf()?.Plugins?.['PushNotifications'] as PushNotificationsPlugin | undefined;
}

export type NativePushPermission = 'granted' | 'denied' | 'prompt' | 'unsupported';

export async function nativePushPermission(): Promise<NativePushPermission> {
  const push = plugin();
  if (!push) {
    return 'unsupported';
  }
  const { receive } = await push.checkPermissions();
  return receive === 'granted' ? 'granted' : receive === 'denied' ? 'denied' : 'prompt';
}

/**
 * Xin quyền (chỉ gọi từ một lần bấm nút), lấy mã APNs và gửi lên máy chủ kênh `APNS` (Đ-55). Trả về quyền hiện
 * tại; chưa cho phép thì không đăng ký gì.
 */
export async function enableNativePush(): Promise<NativePushPermission> {
  const push = plugin();
  if (!push) {
    return 'unsupported';
  }
  const { receive } = await push.requestPermissions();
  if (receive !== 'granted') {
    return receive === 'denied' ? 'denied' : 'prompt';
  }
  await registerNativeToken(push);
  return 'granted';
}

/** Đã cho phép từ trước: lấy mã mới và đăng ký lại, vì mã APNs có thể đổi hoặc máy chủ đã xoá đăng ký. */
export async function refreshNativePush(): Promise<void> {
  const push = plugin();
  if (push && (await nativePushPermission()) === 'granted') {
    await registerNativeToken(push);
  }
}

async function registerNativeToken(push: PushNotificationsPlugin): Promise<void> {
  const token = new Promise<string>((resolve) => {
    void push.addListener('registration', (t) => {
      resolve(t.value);
    });
  });
  await push.register();
  await registerPushSubscription({
    deviceId: await getOrCreateDbDeviceId(driverDb),
    channel: 'APNS',
    apnsToken: await token,
  });
}

/** Bấm thông báo thì mở đúng chuyến (cùng đường dẫn như bản web, `?trip=`). */
export function onNativePushOpened(open: (url: string) => void): void {
  void plugin()?.addListener('pushNotificationActionPerformed', ({ notification }) => {
    const tripId = notification.data?.['tripId'];
    open(readPushMessage(JSON.stringify({ tripId })).url);
  });
}
