import { ApiError } from '@tms/api-client';
import { errorMessageOf } from '@tms/domain';
import { FieldErrorsAlert } from '@tms/ui';
import { Alert } from 'antd';
import { UserMessageError } from './UserMessageError';
import { LIB_VI } from './vi';

/** Câu báo ngắn cho nút không có chỗ đặt `SaveErrorAlert`. */
export function saveErrorText(error: unknown): string {
  if (error instanceof ApiError) {
    return errorMessageOf(error.problem.code, error.problem.title);
  }
  return error instanceof UserMessageError ? error.message : LIB_VI.saveFailedNetwork;
}

export interface SaveErrorAlertProps {
  /** `error` của `useMutation`; `null` thì không hiện gì. */
  readonly error: unknown;
}

/**
 * Báo thao tác ghi bị lỗi: lỗi máy chủ trả về, hoặc không nhận được trả lời. Trường hợp sau có thể máy chủ đã lưu rồi
 * nên câu báo nhắc xem lại dữ liệu trước khi thử lại.
 */
export function SaveErrorAlert({ error }: SaveErrorAlertProps) {
  if (error === null || error === undefined) {
    return null;
  }
  if (error instanceof ApiError) {
    return <FieldErrorsAlert problem={error.problem} />;
  }
  return <Alert type="error" showIcon title={saveErrorText(error)} style={{ marginBottom: 16 }} />;
}
