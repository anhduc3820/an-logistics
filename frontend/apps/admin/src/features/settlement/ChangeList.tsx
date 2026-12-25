import type { components } from '@tms/api-client';
import {
  FACT_FLAG,
  formatDateTime,
  formatNumber,
  getStatusMeta,
  HANDLED_BY,
  ORDER_POINT_STATUS,
  ORDER_STATUS,
  PAPERWORK_STATUS,
  STATEMENT_FLAG,
  STOP_TASK_STATUS,
} from '@tms/domain';
import type { ReactNode } from 'react';
import { useReasonLabel } from '../orders/useOrderCatalogs';
import { CHANGED_FIELD, SETTLEMENT_VI, STOP_VALUE } from './vi';

type FieldChange = components['schemas']['FieldChange'];

const DECIMALS = new Set(['totalKm', 'loadedKm', 'emptyKm', 'weightKg', 'volumeM3']);
const INSTANT = /\d{4}-\d{2}-\d{2}T[\d:.]+Z/g;

const instants = (text: string) => text.replace(INSTANT, (at) => formatDateTime(at));
const labels = (codes: string) =>
  codes
    .split(',')
    .map((code) => getStatusMeta({ ...STATEMENT_FLAG, ...FACT_FLAG }, code).label)
    .join(', ');

/** Một cặp `khoá=giá trị` trong mô tả điểm dừng của máy chủ. */
function stopValueText(key: string, value: string): string {
  if (value === 'null') {
    return '—';
  }
  switch (key) {
    case 'by':
      return (HANDLED_BY as Readonly<Record<string, string>>)[value] ?? value;
    case 'result':
      return getStatusMeta({ ...ORDER_POINT_STATUS, ...STOP_TASK_STATUS }, value).label;
    default:
      return instants(value);
  }
}

function CancelReason({ code }: { readonly code: string }) {
  return useReasonLabel('CANCEL', code);
}

function valueText(field: string, value: string | null | undefined): ReactNode {
  if (value === null || value === undefined || value === '') {
    return '—';
  }
  if (DECIMALS.has(field)) {
    // máy chủ lưu tối đa ba số lẻ: làm tròn hơn thì hai giá trị khác nhau trông như nhau
    return formatNumber(Number(value), 3);
  }
  switch (field) {
    case 'orderStatus':
      return getStatusMeta(ORDER_STATUS, value).label;
    case 'paperworkStatus':
      return getStatusMeta(PAPERWORK_STATUS, value).label;
    case 'cancelReasonCode':
      return <CancelReason code={value} />;
    case 'lateCancel':
      return value === 'true' ? SETTLEMENT_VI.yes : SETTLEMENT_VI.no;
    case 'flags':
    case 'factFlags':
      return labels(value);
    case 'stops':
      return value.replace(
        /([:,])(\w+)=([^,;)]*)/g,
        (match, separator: string, key: string, inner: string) => {
          const label = STOP_VALUE[key];
          return label ? `${separator} ${label} ${stopValueText(key, inner)}` : match;
        },
      );
    default:
      return instants(value);
  }
}

/** Các trường khác nhau giữa hai bản của một dòng bảng kê; không có giá trị nào thì chỉ nói là đã đổi (Đ-68). */
export function ChangeList({ changes }: { readonly changes: readonly FieldChange[] }) {
  return changes.map((change) => {
    const field = change.field ?? '';
    const label = CHANGED_FIELD[field] ?? field;
    const hidden = (change.before ?? null) === null && (change.after ?? null) === null;
    return (
      <div key={field}>
        {label}:{' '}
        {hidden ? (
          SETTLEMENT_VI.changedOnly
        ) : (
          <>
            {valueText(field, change.before)} → {valueText(field, change.after)}
          </>
        )}
      </div>
    );
  });
}
