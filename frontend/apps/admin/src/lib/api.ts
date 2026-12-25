import { MutationCache, QueryCache, QueryClient } from '@tanstack/react-query';
import { ApiError, createApiClient, type ProblemDetails } from '@tms/api-client';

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
    queries: {
      staleTime: 30_000,
      retry: (failureCount, error) => {
        if (
          error instanceof ApiError &&
          (error.status === 401 || error.status === 403 || error.status === 404)
        ) {
          return false;
        }
        return failureCount < 1;
      },
    },
  },
});

export const api = createApiClient({
  baseUrl: typeof window !== 'undefined' ? window.location.origin : '',
  fetch: (input, init) => globalThis.fetch(input, init),
  onUnauthorized: (problem) => {
    queryClient.setQueryData(['me'], null);
    unauthorizedListener?.(problem);
  },
});
