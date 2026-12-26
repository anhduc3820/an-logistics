import { ApiError } from '@tms/api-client';
import { errorMessageOf } from '@tms/domain';
import { Alert, Button } from 'antd';
import { isTimeout } from './timeLimit';
import { LIB_VI } from './vi';

/** Phần của kết quả `useQuery` cần để biết lần tải có hỏng không. */
export interface LoadState {
  readonly data: unknown;
  readonly error: unknown;
  readonly isError: boolean;
  readonly isFetching: boolean;
  readonly isPaused: boolean;
  readonly refetch: () => unknown;
}

/** Tải hỏng, hoặc đang mất mạng nên chưa hỏi được máy chủ mà cũng chưa có gì để hiện. */
export function loadFailed(query: LoadState): boolean {
  return query.isError || (query.isPaused && query.data === undefined);
}

export interface LoadErrorAlertProps {
  readonly queries: readonly LoadState[];
}

/** Báo tải dữ liệu hỏng (cả khi mất mạng) kèm nút thử lại, để bảng trống không bị hiểu là chưa có dữ liệu (BUG-004). */
export function LoadErrorAlert({ queries }: LoadErrorAlertProps) {
  const failed = queries.filter(loadFailed);
  const first = failed[0];
  if (!first) {
    return null;
  }
  return (
    <Alert
      type="error"
      showIcon
      style={{ marginBottom: 16 }}
      title={LIB_VI.loadFailed}
      description={
        first.error instanceof ApiError
          ? errorMessageOf(first.error.problem.code, first.error.problem.title)
          : isTimeout(first.error)
            ? LIB_VI.loadTimeout
            : LIB_VI.loadFailedNetwork
      }
      action={
        <Button
          size="small"
          loading={failed.some((query) => query.isFetching)}
          onClick={() => {
            for (const query of failed) {
              void query.refetch();
            }
          }}
        >
          {LIB_VI.retry}
        </Button>
      }
    />
  );
}
