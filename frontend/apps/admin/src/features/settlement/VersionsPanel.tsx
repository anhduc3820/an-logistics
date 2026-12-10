import { useQuery } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { formatDateTime } from '@tms/domain';
import { FieldErrorsAlert } from '@tms/ui';
import { Alert, Button, Select, Space, Table, Typography } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { SETTLEMENT_VI } from './vi';

type Version = components['schemas']['VersionSummaryView'];
type OrderDiff = components['schemas']['OrderDiff'];

const KIND_LABEL = {
  ADDED: SETTLEMENT_VI.changeAdded,
  REMOVED: SETTLEMENT_VI.changeRemoved,
  CHANGED: SETTLEMENT_VI.changeChanged,
} as const;

export function VersionsPanel({ periodId }: { readonly periodId: string }) {
  const [from, setFrom] = useState<number>();
  const [to, setTo] = useState<number>();
  const [compared, setCompared] = useState<{ a: number; b: number }>();

  const versions = useQuery({
    queryKey: ['settlement-versions', periodId],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/settlement/periods/{id}/versions', {
          params: { path: { id: periodId } },
        }),
      ),
  });
  const diff = useQuery({
    queryKey: ['settlement-diff', periodId, compared?.a, compared?.b],
    enabled: Boolean(compared),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/settlement/periods/{id}/versions/{a}/diff/{b}', {
          params: { path: { id: periodId, a: String(compared?.a), b: String(compared?.b) } },
        }),
      ),
  });
  const failed = versions.error ?? diff.error;
  const options = (versions.data ?? []).map((v) => ({
    value: v.versionNo ?? 0,
    label: `${SETTLEMENT_VI.version} ${String(v.versionNo ?? '')}`,
  }));
  const diffs = diff.data?.diffs ?? [];

  return (
    <Space orientation="vertical" style={{ width: '100%' }}>
      <Typography.Title level={5}>{SETTLEMENT_VI.versions}</Typography.Title>
      <FieldErrorsAlert problem={failed instanceof ApiError ? failed.problem : null} />
      <Table<Version>
        size="small"
        rowKey={(row) => row.id ?? ''}
        loading={versions.isLoading}
        dataSource={versions.data ?? []}
        pagination={false}
        columns={[
          { title: SETTLEMENT_VI.version, dataIndex: 'versionNo' },
          { title: SETTLEMENT_VI.closedAt, render: (_, row) => formatDateTime(row.closedAt) },
          { title: SETTLEMENT_VI.lineCount, dataIndex: 'lineCount' },
          {
            title: SETTLEMENT_VI.checksum,
            render: (_, row) => (
              <Typography.Text code title={row.checksum ?? ''}>
                {(row.checksum ?? '').slice(0, 12)}
              </Typography.Text>
            ),
          },
        ]}
      />
      {options.length > 1 ? (
        <Space wrap>
          <Select
            aria-label={SETTLEMENT_VI.compareFrom}
            placeholder={SETTLEMENT_VI.compareFrom}
            style={{ width: 180 }}
            value={from ?? null}
            options={options}
            onChange={setFrom}
          />
          <Select
            aria-label={SETTLEMENT_VI.compareTo}
            placeholder={SETTLEMENT_VI.compareTo}
            style={{ width: 180 }}
            value={to ?? null}
            options={options}
            onChange={setTo}
          />
          <Button
            disabled={from === undefined || to === undefined || from === to}
            onClick={() => {
              if (from !== undefined && to !== undefined) {
                setCompared({ a: from, b: to });
              }
            }}
          >
            {SETTLEMENT_VI.compare}
          </Button>
        </Space>
      ) : null}
      {diff.data && diffs.length === 0 ? (
        <Alert type="info" title={SETTLEMENT_VI.noChange} />
      ) : null}
      {diffs.length > 0 ? (
        <Table<OrderDiff>
          size="small"
          rowKey={(row) => row.orderId ?? ''}
          dataSource={diffs}
          pagination={false}
          columns={[
            { title: SETTLEMENT_VI.order, dataIndex: 'orderCode' },
            {
              title: SETTLEMENT_VI.changeKind,
              render: (_, row) => (row.kind ? KIND_LABEL[row.kind] : '—'),
            },
            {
              title: SETTLEMENT_VI.field,
              render: (_, row) =>
                (row.changes ?? []).map((c) => (
                  <div key={c.field}>
                    {c.field}: {c.before ?? '—'} → {c.after ?? '—'}
                  </div>
                )),
            },
          ]}
        />
      ) : null}
    </Space>
  );
}
