import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import {
  DISCREPANCY_STATUS,
  type DiscrepancyStatus,
  formatDate,
  formatDateTime,
  getStatusMeta,
} from '@tms/domain';
import { Can, FieldErrorsAlert } from '@tms/ui';
import { Button, Input, Select, Space, Table, Tag } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { ChangeList } from './ChangeList';
import { SETTLEMENT_VI } from './vi';

type Discrepancy = components['schemas']['DiscrepancyView'];

const PAGE_SIZE = 50;
/** Web văn phòng chưa có màn hình thông báo, nên danh sách tự tải lại (Đ-68). */
const REFRESH_MS = 30_000;

/** Sai lệch của các kỳ đã chốt; trang đầu của trạng thái đang mở cũng cho số đếm trên thẻ. */
export function useDiscrepancies(status: DiscrepancyStatus, page = 0) {
  return useQuery({
    queryKey: ['settlement-discrepancies', status, page],
    refetchInterval: REFRESH_MS,
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/settlement/discrepancies', {
          params: { query: { status, page, size: PAGE_SIZE } },
        }),
      ),
  });
}

export function DiscrepanciesPanel({ onOpen }: { readonly onOpen: (periodId: string) => void }) {
  const queryClient = useQueryClient();
  const [status, setStatus] = useState<DiscrepancyStatus>('OPEN');
  const [page, setPage] = useState(0);
  const [notes, setNotes] = useState<Record<string, string>>({});
  const list = useDiscrepancies(status, page);
  const ignore = useMutation({
    mutationFn: async (row: Discrepancy) =>
      unwrapResponse(
        await api.POST('/api/v1/settlement/discrepancies/{id}/ignore', {
          params: { path: { id: row.id ?? '' } },
          body: { version: row.version ?? 0, note: notes[row.id ?? '']?.trim() ?? '' },
        }),
      ),
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: ['settlement-discrepancies'] });
    },
  });
  const failed = ignore.error;

  return (
    <>
      <Select
        aria-label={SETTLEMENT_VI.discrepancyStatus}
        style={{ width: 200, marginBottom: 12 }}
        value={status}
        options={Object.entries(DISCREPANCY_STATUS).map(([value, meta]) => ({
          value: value as DiscrepancyStatus,
          label: meta.label,
        }))}
        onChange={(value) => {
          setStatus(value);
          setPage(0);
        }}
      />
      <FieldErrorsAlert problem={failed instanceof ApiError ? failed.problem : null} />
      <LoadErrorAlert queries={[list]} />
      <Table<Discrepancy>
        size="small"
        rowKey={(row) => row.id ?? ''}
        loading={list.isLoading}
        dataSource={list.data?.items ?? []}
        locale={{ emptyText: SETTLEMENT_VI.noDiscrepancy }}
        pagination={{
          current: page + 1,
          pageSize: PAGE_SIZE,
          total: list.data?.total ?? 0,
          hideOnSinglePage: true,
          onChange: (next) => {
            setPage(next - 1);
          },
        }}
        columns={[
          { title: SETTLEMENT_VI.detectedAt, render: (_, row) => formatDateTime(row.detectedAt) },
          { title: SETTLEMENT_VI.customer, dataIndex: 'customerName' },
          {
            title: SETTLEMENT_VI.period,
            render: (_, row) => (
              <Button
                type="link"
                size="small"
                onClick={() => {
                  onOpen(row.periodId ?? '');
                }}
              >
                {`${formatDate(row.periodStart)} – ${formatDate(row.periodEnd)}`}
              </Button>
            ),
          },
          { title: SETTLEMENT_VI.order, dataIndex: 'orderCode' },
          {
            title: SETTLEMENT_VI.field,
            render: (_, row) => <ChangeList changes={row.changes ?? []} />,
          },
          {
            title: SETTLEMENT_VI.status,
            render: (_, row) => {
              const meta = getStatusMeta(DISCREPANCY_STATUS, row.status);
              return <Tag color={meta.color}>{meta.label}</Tag>;
            },
          },
          {
            title: SETTLEMENT_VI.note,
            render: (_, row) =>
              row.status === 'OPEN' ? (
                <Can permission="statement.manage">
                  <Space>
                    <Input
                      size="small"
                      maxLength={500}
                      aria-label={SETTLEMENT_VI.ignoreNote}
                      placeholder={SETTLEMENT_VI.ignoreNote}
                      value={notes[row.id ?? ''] ?? ''}
                      onChange={(e) => {
                        setNotes({ ...notes, [row.id ?? '']: e.target.value });
                      }}
                    />
                    <Button
                      size="small"
                      disabled={!notes[row.id ?? '']?.trim()}
                      loading={ignore.isPending && ignore.variables.id === row.id}
                      onClick={() => {
                        ignore.mutate(row);
                      }}
                    >
                      {SETTLEMENT_VI.ignore}
                    </Button>
                  </Space>
                </Can>
              ) : (
                (row.note ?? '—')
              ),
          },
        ]}
      />
    </>
  );
}
