import { registerPushSubscription } from '../api/driverApi.js';
import { driverDb, getOrCreateDbDeviceId } from '../db/driverDb.js';

function keyBytes(base64Url: string): Uint8Array<ArrayBuffer> {
  const base64 = base64Url.replace(/-/g, '+').replace(/_/g, '/');
  const raw = atob(base64.padEnd(Math.ceil(base64.length / 4) * 4, '='));
  const bytes = new Uint8Array(new ArrayBuffer(raw.length));
  for (let i = 0; i < raw.length; i += 1) {
    bytes[i] = raw.charCodeAt(i);
  }
  return bytes;
}

function sameBytes(a: Uint8Array, b: Uint8Array): boolean {
  return a.length === b.length && a.every((byte, i) => byte === b[i]);
}

/** Đăng ký thiết bị này; chỉ gọi khi quyền thông báo đã được cấp. */
export async function subscribeToPush(publicKey: string): Promise<void> {
  const registration = await navigator.serviceWorker.ready;
  const applicationServerKey = keyBytes(publicKey);
  // Đăng ký gắn với khoá cũ (đã đổi khoá VAPID) phải gỡ trước, nếu không trình duyệt từ chối đăng ký mới
  const existing = await registration.pushManager.getSubscription();
  const oldKey = existing?.options.applicationServerKey;
  if (existing && oldKey && !sameBytes(new Uint8Array(oldKey), applicationServerKey)) {
    await existing.unsubscribe();
  }
  const subscription = await registration.pushManager.subscribe({
    userVisibleOnly: true,
    applicationServerKey,
  });
  const { endpoint, keys } = subscription.toJSON();
  if (!endpoint || !keys?.['p256dh'] || !keys['auth']) {
    return;
  }
  await registerPushSubscription({
    deviceId: await getOrCreateDbDeviceId(driverDb),
    endpoint,
    p256dh: keys['p256dh'],
    auth: keys['auth'],
  });
}

/**
 * Gỡ đăng ký ngay trên máy: chạy được cả khi mất sóng hay phiên đã hết. Lần gửi sau nhà cung cấp trả
 * 404/410 và máy chủ tự xoá đăng ký (tab 5).
 */
export async function dropPushSubscription(): Promise<void> {
  if (!('serviceWorker' in navigator)) {
    return;
  }
  try {
    const registration = await navigator.serviceWorker.getRegistration();
    const subscription = await registration?.pushManager.getSubscription();
    await subscription?.unsubscribe();
  } catch {
    // Trình duyệt không hỗ trợ push: không có gì để gỡ
  }
}
