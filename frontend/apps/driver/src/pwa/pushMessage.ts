/** Nội dung push chỉ gồm {type, tripId, title}, không có dữ liệu cá nhân hay địa chỉ (tab 5). */
export interface PushNotice {
  title: string | null;
  tripId: string | null;
  url: string;
}

const APP_URL = '/driver/';

export function readPushMessage(text: string | null): PushNotice {
  let payload: { title?: unknown; tripId?: unknown } = {};
  try {
    payload = (JSON.parse(text ?? '') ?? {}) as typeof payload;
  } catch {
    // Nội dung hỏng vẫn phải hiện một thông báo: trình duyệt bắt buộc với mỗi lần đẩy
  }
  const tripId = typeof payload.tripId === 'string' ? payload.tripId : null;
  return {
    title: typeof payload.title === 'string' ? payload.title : null,
    tripId,
    url: tripId ? `${APP_URL}?trip=${encodeURIComponent(tripId)}` : APP_URL,
  };
}

export function tripIdFromUrl(search: string): string | null {
  return new URLSearchParams(search).get('trip');
}
