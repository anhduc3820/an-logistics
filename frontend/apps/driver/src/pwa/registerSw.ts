/**
 * Đăng ký Service Worker từ module JS ngoài (không dùng inline script để tuân thủ CSP script-src 'self').
 * Áp dụng chiến lược registerType: 'prompt' — chỉ cập nhật khi tài xế bấm nút cập nhật.
 */
export interface SwUpdateHandle {
  applyUpdate: () => void;
}

export function registerDriverServiceWorker(
  onUpdateAvailable: (handle: SwUpdateHandle) => void,
): void {
  if (typeof window === 'undefined' || !('serviceWorker' in navigator)) {
    return;
  }

  let refreshing = false;
  navigator.serviceWorker.addEventListener('controllerchange', () => {
    if (refreshing) return;
    refreshing = true;
    window.location.reload();
  });

  const notifyWaiting = (waiting: ServiceWorker) => {
    onUpdateAvailable({
      applyUpdate: () => {
        waiting.postMessage({ type: 'SKIP_WAITING' });
      },
    });
  };

  const register = () => {
    void navigator.serviceWorker
      .register('/driver/sw.js', { scope: '/driver/' })
      .then((registration) => {
        if (registration.waiting) {
          notifyWaiting(registration.waiting);
        }
        registration.addEventListener('updatefound', () => {
          const installing = registration.installing;
          if (!installing) return;
          installing.addEventListener('statechange', () => {
            if (installing.state === 'installed' && navigator.serviceWorker.controller) {
              notifyWaiting(installing);
            }
          });
        });
      })
      .catch(() => {
        // Bỏ qua lỗi đăng ký SW ở môi trường phát triển hoặc trình duyệt bị giới hạn
      });
  };
  // Được gọi từ useEffect, lúc đó sự kiện load có thể đã bắn và sẽ không bắn lại
  if (document.readyState === 'complete') register();
  else window.addEventListener('load', register, { once: true });
}
