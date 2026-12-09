import { useQueryClient, type QueryKey } from '@tanstack/react-query';
import { useEffect } from 'react';

export const STREAM_URL = '/api/v1/stream';

export type StreamMessageType = 'trip' | 'work-item' | 'position';

/** Phần của EventSource mà hook dùng; để kiểm thử thay bằng bản giả. */
export interface StreamSource {
  onopen: (() => void) | null;
  addEventListener: (type: string, listener: () => void) => void;
  removeEventListener: (type: string, listener: () => void) => void;
  close: () => void;
}

const KEYS: Record<StreamMessageType, readonly QueryKey[]> = {
  trip: [['dispatch-board'], ['trip']],
  'work-item': [['work-items']],
  position: [['fleet-map']],
};

const TYPES = Object.keys(KEYS) as StreamMessageType[];

/**
 * Khoá TanStack Query cần tải lại cho một loại tin (tab 4 § Cập nhật trực tiếp). Tin chỉ là gợi ý làm mới nên không đọc
 * nội dung tin: mất tin không làm sai dữ liệu vì giao diện luôn tải lại qua API.
 */
export function invalidationKeys(type: StreamMessageType | 'all'): readonly QueryKey[] {
  return type === 'all' ? Object.values(KEYS).flat() : KEYS[type];
}

export const defaultSource = (url: string): StreamSource =>
  new EventSource(url, { withCredentials: true }) as unknown as StreamSource;

/**
 * Một kết nối SSE cho cả ứng dụng quản trị. Trình duyệt tự nối lại khi rớt; mỗi lần nối lại tải lại mọi thứ vì tin
 * phát lúc mất kết nối đã mất. `createSource` phải ổn định giữa các lần vẽ (hằng số), nếu không kết nối bị mở lại.
 */
export function useLiveStream(enabled: boolean, createSource = defaultSource): void {
  const queryClient = useQueryClient();
  useEffect(() => {
    if (!enabled) {
      return;
    }
    const source = createSource(STREAM_URL);
    const refresh = (type: StreamMessageType | 'all') => {
      for (const queryKey of invalidationKeys(type)) {
        void queryClient.invalidateQueries({ queryKey });
      }
    };
    let opened = false;
    source.onopen = () => {
      if (opened) {
        refresh('all');
      }
      opened = true;
    };
    const listeners = TYPES.map((type) => {
      const listener = () => {
        refresh(type);
      };
      source.addEventListener(type, listener);
      return [type, listener] as const;
    });
    return () => {
      for (const [type, listener] of listeners) {
        source.removeEventListener(type, listener);
      }
      source.close();
    };
  }, [enabled, queryClient, createSource]);
}
