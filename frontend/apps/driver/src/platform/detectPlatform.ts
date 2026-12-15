/** Môi trường chạy ứng dụng tài xế: trình duyệt/PWA, vỏ Android (TWA) hay vỏ iOS (Capacitor) (P23, ADR-27). */
export type DriverPlatform = 'web' | 'android-twa' | 'ios-native';

/**
 * Phần của đối tượng `window.Capacitor` mà vỏ iOS tiêm vào. Mã web không nhập gói `@capacitor/*` nào: plugin
 * (Camera, PushNotifications) được vỏ gắn vào `Capacitor.Plugins`, nên bản web và TWA không kéo thêm mã.
 */
export interface CapacitorBridge {
  isNativePlatform?: () => boolean;
  Plugins?: Record<string, unknown>;
}

interface PlatformWindow {
  document: { referrer: string };
  Capacitor?: CapacitorBridge | undefined;
}

export function capacitorOf(win: PlatformWindow = window): CapacitorBridge | undefined {
  return win.Capacitor;
}

export function detectPlatform(win: PlatformWindow = window): DriverPlatform {
  if (win.Capacitor?.isNativePlatform?.() === true) {
    return 'ios-native';
  }
  // Trusted Web Activity mở trang với referrer là android-app://<packageId>
  if (win.document.referrer.startsWith('android-app://')) {
    return 'android-twa';
  }
  return 'web';
}
