import { MutationCache, QueryCache, QueryClient } from '@tanstack/react-query';
import { ApiError, createApiClient, type ProblemDetails } from '@tms/api-client';
import { isTimeout, timeLimitOf } from './timeLimit';

let unauthorizedListener: ((problem: ProblemDetails) => void) | null = null;

export function setUnauthorizedListener(listener: ((problem: ProblemDetails) => void) | null) {
  unauthorizedListener = listener;
}

/** Tài khoản còn mật khẩu do quản trị đặt (Đ-67): đọc lại `me` để `AppLayout` dẫn tới trang đổi mật khẩu. */
function onApiError(error: unknown) {
  if (error instanceof ApiError && error.code === 'PASSWORD_CHANGE_REQUIRED') {
    void queryClient.invalidateQueries({ queryKey: ['me'] });
  }
}

export const queryClient = new QueryClient({
  queryCache: new QueryCache({ onError: onApiError }),
  mutationCache: new MutationCache({ onError: onApiError }),
  defaultOptions: {
    // Mất mạng thì báo lỗi ngay. Mặc định của thư viện là giữ lại: nút quay mãi rồi tự gửi khi có mạng, lúc người dùng
    // có thể đã làm việc khác.
    mutations: { networkMode: 'always' },
    queries: {
      staleTime: 30_000,
      retry: (failureCount, error) => {
        if (
          error instanceof ApiError &&
          (error.status === 401 || error.status === 403 || error.status === 404)
        ) {
          return false;
        }
        // Đã chờ hết hạn một lần: báo ngay, đừng bắt người dùng chờ thêm lần nữa
        return !isTimeout(error) && failureCount < 1;
      },
    },
  },
});

export const api = createApiClient({
  baseUrl: typeof window !== 'undefined' ? window.location.origin : '',
  fetch: (input, init) => {
    const request = new Request(input, init);
    return globalThis.fetch(request, {
      signal: AbortSignal.any([request.signal, AbortSignal.timeout(timeLimitOf(request))]),
    });
  },
  onUnauthorized: (problem) => {
    queryClient.setQueryData(['me'], null);
    unauthorizedListener?.(problem);
  },
});
