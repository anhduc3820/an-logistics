import { v7 as uuidv7 } from 'uuid';

const DEVICE_ID_KEY = 'tms.driver.deviceId';

export function getOrCreateDeviceId(): string {
  try {
    const existing = window.localStorage.getItem(DEVICE_ID_KEY);
    if (existing && existing.length > 0) {
      return existing;
    }
    const created = uuidv7();
    window.localStorage.setItem(DEVICE_ID_KEY, created);
    return created;
  } catch {
    return uuidv7();
  }
}

export const DRIVER_APP_VERSION: string =
  typeof __APP_VERSION__ === 'string' ? __APP_VERSION__ : '1.0.0';
