import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { formatDateTime, getStatusMeta, REOPEN_REQUEST_STATUS } from '@tms/domain';
import { Can, FieldErrorsAlert } from '@tms/ui';
import { Button, Input, Space, Table, Tag } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { useReasonOptions } from '../orders/useOrderCatalogs';
import { SETTLEMENT_VI } from './vi';

type Request = components['schemas']['ReopenRequestView'];

export function ReopenRequestsPanel({ onOpen }: { readonly onOpen: (periodId: string) => void }) {
  const queryClient = useQueryClient();
  const reasons = useReasonOptions('REOPEN');
  const [notes, setNotes] = useState<Record<string, string>>({});
  const list = useQuery({
    queryKey: ['reopen-requests'],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/settlement/reopen-requests', {
          params: { query: { page: 0, size: 100 } },
        }),
      ),
  });
  const decide = useMutation({
    mutationFn: async ({ row, verb }: { row: Request; verb: 'approve' | 'reject' }) => {
      const note = notes[row.id ?? '']?.trim();
      return unwrapResponse(
        await api.POST(`/api/v1/settlement/reopen-requests/{id}/${verb}`, {
          params: { path: { id: row.id ?? '' } },
          body: { version: row.version ?? 0, ...(note ? { decisionNote: note } : {}) },
        }),
      );
    },
    onSettled: () => {
      void list.refetch();
      void queryClient.invalidateQueries({ queryKey: ['settlement-periods'] });
      void queryClient.invalidateQueries({ queryKey: ['settlement-discrepancies'] });
    },
  });
  const failed = decide.error;
  const reasonLabel = new Map(reasons.map((r) => [r.value, r.label]));

  return (
    <>
      <FieldErrorsAlert problem={failed instanceof ApiError ? failed.problem : null} />
      <LoadErrorAlert queries={[list]} />
      <Table<Request>
        size="small"
        rowKey={(row) => row.id ?? ''}
        loading={list.isLoading}
        dataSource={list.data?.items ?? []}
        pagination={{ pageSize: 20, hideOnSinglePage: true }}
        columns={[
          { title: SETTLEMENT_VI.requestedAt, render: (_, row) => formatDateTime(row.createdAt) },
          {
            title: SETTLEMENT_VI.reason,
            render: (_, row) =>
              [reasonLabel.get(row.reasonCode ?? '') ?? row.reasonCode, row.reasonText]
                .filter(Boolean)
                .join(' – '),
          },
          {
            title: SETTLEMENT_VI.status,
            render: (_, row) => {
              const meta = getStatusMeta(REOPEN_REQUEST_STATUS, row.status);
              return <Tag color={meta.color}>{meta.label}</Tag>;
            },
          },
          {
            title: '',
            render: (_, row) => (
              <Space>
                <Button
                  size="small"
                  type="link"
                  onClick={() => {
                    onOpen(row.periodId ?? '');
                  }}
                >
                  {SETTLEMENT_VI.viewPeriod}
                </Button>
                {row.status === 'PENDING' ? (
                  <Can permission="period.reopen.approve">
                    <Space>
                      <Input
                        size="small"
                        aria-label={SETTLEMENT_VI.note}
                        placeholder={SETTLEMENT_VI.note}
                        value={notes[row.id ?? ''] ?? ''}
                        onChange={(e) => {
                          setNotes({ ...notes, [row.id ?? '']: e.target.value });
                        }}
                      />
                      <Button
                        size="small"
                        type="primary"
                        onClick={() => {
                          decide.mutate({ row, verb: 'approve' });
                        }}
                      >
                        {SETTLEMENT_VI.approve}
                      </Button>
                      <Button
                        size="small"
                        danger
                        onClick={() => {
                          decide.mutate({ row, verb: 'reject' });
                        }}
                      >
                        {SETTLEMENT_VI.reject}
                      </Button>
                    </Space>
                  </Can>
                ) : null}
              </Space>
            ),
          },
        ]}
      />
    </>
  );
}
