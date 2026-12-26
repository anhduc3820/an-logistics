import { render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { api, queryClient } from './api';
import { LoadErrorAlert } from './LoadErrorAlert';
import { SaveErrorAlert } from './SaveErrorAlert';
import { READ_LIMIT_MS, timeLimitOf, WRITE_LIMIT_MS } from './timeLimit';
import { LIB_VI } from './vi';

const timeout = () => new DOMException('signal timed out', 'TimeoutError');

afterEach(() => {
  vi.restoreAllMocks();
});

/** Máy chủ nhận yêu cầu rồi im lặng: `fetch` chỉ kết thúc khi bị huỷ. */
function hangingServer() {
  const expire = new AbortController();
  const limit = vi.spyOn(AbortSignal, 'timeout').mockReturnValue(expire.signal);
  vi.spyOn(globalThis, 'fetch').mockImplementation(
    (_, init) =>
      new Promise((_resolve, reject) => {
        const signal = init?.signal;
        signal?.addEventListener('abort', () => {
          reject(signal.reason as Error);
        });
      }),
  );
  return {
    limit,
    expire: () => {
      expire.abort(timeout());
    },
  };
}

describe('máy chủ treo (Đ-76)', () => {
  it('đọc 30 giây; ghi và PDF chờ lâu hơn hạn 60 giây của kho tệp', () => {
    const limitOf = (path: string, method = 'GET') =>
      timeLimitOf(new Request(`http://localhost${path}`, { method }));
    expect(limitOf('/api/v1/customers?page=1')).toBe(READ_LIMIT_MS);
    expect(limitOf('/api/v1/customers', 'POST')).toBe(WRITE_LIMIT_MS);
    expect(limitOf('/api/v1/trips/1/waybill.pdf')).toBe(WRITE_LIMIT_MS);
    expect(WRITE_LIMIT_MS).toBeGreaterThan(65_000);
  });

  it('quá hạn thì lời gọi API kết thúc bằng lỗi, không chờ mãi', async () => {
    const server = hangingServer();
    const call = api.POST('/api/v1/auth/logout');
    const failed = expect(call).rejects.toMatchObject({ name: 'TimeoutError' });
    await vi.waitFor(() => {
      expect(server.limit).toHaveBeenCalledWith(WRITE_LIMIT_MS);
    });
    server.expire();
    await failed;
  });

  it('hết hạn thì không tự thử lại; mất kết nối thì thử lại một lần', () => {
    const retry = queryClient.getDefaultOptions().queries?.retry as (
      count: number,
      error: unknown,
    ) => boolean;
    expect(retry(0, timeout())).toBe(false);
    expect(retry(0, new TypeError('Failed to fetch'))).toBe(true);
  });

  it('câu báo khi tải và khi lưu', () => {
    const query = { data: undefined, isError: true, isFetching: false, isPaused: false };
    render(<LoadErrorAlert queries={[{ ...query, error: timeout(), refetch: vi.fn() }]} />);
    render(<SaveErrorAlert error={timeout()} />);
    expect(screen.getByText(LIB_VI.loadTimeout)).toBeInTheDocument();
    expect(screen.getByText(LIB_VI.saveFailedNetwork)).toBeInTheDocument();
  });
});
