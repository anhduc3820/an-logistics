import type { ProblemDetails } from '@tms/api-client';
import { errorMessageOf } from '@tms/domain';
import { Alert } from 'antd';
import { UI_VI } from './vi.js';

export function toFieldErrorMap(
  problem: ProblemDetails | null | undefined,
): Record<string, string> {
  const map: Record<string, string> = {};
  if (!problem?.errors) {
    return map;
  }
  for (const item of problem.errors) {
    if (item.field && !map[item.field]) {
      map[item.field] = item.message || errorMessageOf(item.code);
    }
  }
  return map;
}

export interface FieldErrorsAlertProps {
  readonly problem: ProblemDetails | null | undefined;
}

export function FieldErrorsAlert({ problem }: FieldErrorsAlertProps) {
  if (!problem) {
    return null;
  }
  const summary = errorMessageOf(problem.code, problem.title ?? problem.detail);
  const items = problem.errors ?? [];

  return (
    <Alert
      type="error"
      showIcon
      title={items.length > 0 ? UI_VI.validationErrorTitle : summary}
      description={
        items.length > 0 ? (
          <ul style={{ margin: 0, paddingLeft: 18 }}>
            {items.map((err, index) => (
              // một mã có thể lặp lại, ví dụ mỗi đơn đã huỷ một dòng
              <li key={`${err.field}-${err.code}-${String(index)}`}>
                {err.message || errorMessageOf(err.code)}
              </li>
            ))}
          </ul>
        ) : undefined
      }
      style={{ marginBottom: 16 }}
    />
  );
}
