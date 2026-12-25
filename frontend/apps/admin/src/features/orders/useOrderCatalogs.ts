import { useQuery } from '@tanstack/react-query';
import { unwrapResponse } from '@tms/api-client';
import { api } from '../../lib/api';

export function useCustomerOptions() {
  const query = useQuery({
    queryKey: ['customers', 'options'],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/customers', { params: { query: { page: 0, size: 200 } } }),
      ),
  });
  return (query.data?.items ?? []).map((c) => ({
    value: c.id ?? '',
    label: `${c.code ?? ''} · ${c.name ?? ''}`,
  }));
}

function useReasons(group: string) {
  const query = useQuery({
    queryKey: ['reason-codes', group],
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/reason-codes', { params: { query: { group } } })),
  });
  return query.data ?? [];
}

/** Tên của một mã lý do đã ghi, kể cả lý do đã lưu trữ. */
export function useReasonLabel(group: string, code: string): string {
  return useReasons(group).find((r) => r.code === code)?.label ?? code;
}

export function useReasonOptions(group: string) {
  return useReasons(group)
    .filter((r) => !r.archivedAt)
    .map((r) => ({
      value: r.code ?? '',
      label: r.label ?? r.code ?? '',
      requiresNote: Boolean(r.requiresNote),
    }));
}
