import { useEffect, useState } from 'react';
import { subscribeToPush } from '../pwa/pushRegistration.js';
import { vi } from '../vi.js';

/** iPhone chỉ cho xin quyền thông báo từ một lần bấm nút của tài xế (tab 5). */
export function PushOptIn({ publicKey }: { publicKey: string | null }) {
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
