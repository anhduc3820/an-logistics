/// <reference lib="webworker" />

import { cleanupOutdatedCaches, precacheAndRoute, type PrecacheEntry } from 'workbox-precaching';
import { readPushMessage } from './pwa/pushMessage.js';
import { vi } from './vi.js';

declare const self: ServiceWorkerGlobalScope & {
  __WB_MANIFEST: Array<PrecacheEntry | string>;
};

// Chỉ precache vỏ ứng dụng tĩnh; tuyệt đối không cache phản hồi /api/* (tab 5, tab 7).
cleanupOutdatedCaches();
// ?trip= của thông báo đẩy vẫn phải mở được vỏ ứng dụng khi mất sóng
precacheAndRoute(self.__WB_MANIFEST, {
  ignoreURLParametersMatching: [/^utm_/, /^fbclid$/, /^trip$/],
});

self.addEventListener('message', (event) => {
  const data = event.data as { type?: string } | null;
  if (data?.type === 'SKIP_WAITING') {
    void self.skipWaiting();
  }
});

self.addEventListener('push', (event) => {
  const notice = readPushMessage(event.data ? event.data.text() : null);
  event.waitUntil(
    self.registration.showNotification(notice.title ?? vi.push.notificationTitle, {
      ...(notice.title ? {} : { body: vi.push.notificationBody }),
      icon: '/driver/icons/icon.svg',
      badge: '/driver/icons/icon.svg',
      data: { url: notice.url, tripId: notice.tripId },
    }),
  );
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  const data = event.notification.data as { url?: string; tripId?: string | null } | undefined;

  event.waitUntil(
    self.clients.matchAll({ type: 'window', includeUncontrolled: true }).then((windowClients) => {
      for (const client of windowClients) {
        if ('focus' in client && client.url.includes('/driver/')) {
          // Ứng dụng đang mở: bảo nó đồng bộ và mở đúng chuyến, không tải lại
          client.postMessage({ type: 'OPEN_TRIP', tripId: data?.tripId ?? null });
          return client.focus();
        }
      }
      return self.clients.openWindow(data?.url ?? '/driver/');
    }),
  );
});
