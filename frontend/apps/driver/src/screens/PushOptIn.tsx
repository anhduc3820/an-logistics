import { useEffect, useState } from 'react';
import {
  enableNativePush,
  nativePushPermission,
  onNativePushOpened,
  refreshNativePush,
  type NativePushPermission,
} from '../platform/push.js';
import { detectPlatform } from '../platform/detectPlatform.js';
import { subscribeToPush } from '../pwa/pushRegistration.js';
import { vi } from '../vi.js';

/** iPhone chỉ cho xin quyền thông báo từ một lần bấm nút của tài xế (tab 5). */
export function PushOptIn({ publicKey }: { publicKey: string | null }) {
  return detectPlatform() === 'ios-native' ? (
    <NativePushOptIn />
  ) : (
    <WebPushOptIn publicKey={publicKey} />
  );
}

/** Vỏ iOS: thông báo qua APNs, không cần khoá VAPID (Đ-55). */
function NativePushOptIn() {
  const [permission, setPermission] = useState<NativePushPermission>('unsupported');
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    onNativePushOpened((url) => {
      window.location.assign(url);
    });
    void nativePushPermission().then(setPermission);
  }, []);

  useEffect(() => {
    // Đã cho phép từ trước: đăng ký lại, vì mã APNs có thể đổi
    if (permission === 'granted') {
      refreshNativePush().catch(() => {
        setFailed(true);
      });
    }
  }, [permission]);

  if (permission === 'unsupported' || permission === 'denied') {
    return null;
  }
  if (permission === 'granted') {
    return failed ? <div className="info-box">{vi.push.failed}</div> : null;
  }
  return (
    <button
      type="button"
      className="btn-secondary"
      onClick={() =>
        void enableNativePush()
          .then(setPermission)
          .catch(() => {
            setFailed(true);
          })
      }
    >
      {vi.push.enable}
    </button>
  );
}

function WebPushOptIn({ publicKey }: { publicKey: string | null }) {
  const supported = typeof Notification !== 'undefined';
  const [permission, setPermission] = useState(() =>
    supported ? Notification.permission : 'denied',
  );
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    // Đã cho phép từ trước: đăng ký lại, vì máy chủ có thể đã gỡ đăng ký cũ
    if (publicKey && permission === 'granted') {
      subscribeToPush(publicKey).catch(() => {
        setFailed(true);
      });
    }
  }, [publicKey, permission]);

  if (!publicKey || !supported || permission === 'denied') {
    return null;
  }
  if (permission === 'granted') {
    return failed ? <div className="info-box">{vi.push.failed}</div> : null;
  }
  return (
    <button
      type="button"
      className="btn-secondary"
      onClick={() => void Notification.requestPermission().then(setPermission)}
    >
      {vi.push.enable}
    </button>
  );
}
