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

export function useReasonOptions(group: string) {
  const query = useQuery({
    queryKey: ['reason-codes', group],
    queryFn: async () =>
      unwrapResponse(await api.GET('/api/v1/reason-codes', { params: { query: { group } } })),
  });
  return (query.data ?? [])
    .filter((r) => !r.archivedAt)
    .map((r) => ({
      value: r.code ?? '',
      label: r.label ?? r.code ?? '',
      requiresNote: Boolean(r.requiresNote),
    }));
}
