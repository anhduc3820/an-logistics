import { EditOutlined } from '@ant-design/icons';
import { useMutation, useQuery } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import {
  CORRECTION_FIELD,
  CORRECTION_STATUS,
  formatDateTime,
  formatNumber,
  getStatusMeta,
  HANDLED_BY,
  toVietnamInput,
} from '@tms/domain';
import { Can, FieldErrorsAlert, usePermissions } from '@tms/ui';
import { Button, Card, Input, Space, Table, Tabs, Tag } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { CorrectionDialog } from './CorrectionDialog';
import { CORRECTIONS_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';

type Correction = components['schemas']['CorrectionView'];
type TripSummary = components['schemas']['TripSummaryView'];

function displayValue(field: Correction['field'], value: string | undefined): string {
  if (!value) {
    return '—';
  }
  if (field?.endsWith('_AT')) {
    return formatDateTime(value);
  }
  if (field === 'HANDLED_BY') {
    return value in HANDLED_BY ? HANDLED_BY[value as keyof typeof HANDLED_BY] : value;
  }
  return formatNumber(Number(value));
}

function PendingCorrections() {
  const [notes, setNotes] = useState<Record<string, string>>({});
  const list = useQuery({
    queryKey: ['corrections', 'PENDING_APPROVAL'],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/corrections', {
          params: { query: { status: 'PENDING_APPROVAL', page: 0, size: 100 } },
        }),
      ),
  });
  const decide = useMutation({
    mutationFn: async ({ row, verb }: { row: Correction; verb: 'approve' | 'reject' }) => {
      const note = notes[row.id ?? '']?.trim();
      return unwrapResponse(
        await api.POST(`/api/v1/corrections/{id}/${verb}`, {
          params: { path: { id: row.id ?? '' } },
          body: { version: row.version ?? 0, ...(note ? { decisionNote: note } : {}) },
        }),
      );
    },
    onSettled: () => {
      void list.refetch();
    },
  });
  const failed = decide.error;

  return (
    <>
      <FieldErrorsAlert problem={failed instanceof ApiError ? failed.problem : null} />
      <LoadErrorAlert queries={[list]} />
      <Table<Correction>
        size="small"
        rowKey={(row) => row.id ?? ''}
        loading={list.isLoading}
        dataSource={list.data?.items ?? []}
        pagination={{ pageSize: 20, hideOnSinglePage: true }}
        columns={[
          { title: CORRECTIONS_VI.trip, dataIndex: 'tripCode' },
          {
            title: CORRECTIONS_VI.field,
            render: (_, row) => (row.field ? CORRECTION_FIELD[row.field] : '—'),
          },
          {
            title: CORRECTIONS_VI.oldValue,
            render: (_, row) => displayValue(row.field, row.oldValue),
          },
          {
            title: CORRECTIONS_VI.newValue,
            render: (_, row) => displayValue(row.field, row.newValue),
          },
          { title: CORRECTIONS_VI.deviation, render: (_, row) => formatNumber(row.deviationPct) },
          {
            title: CORRECTIONS_VI.baseValue,
            render: (_, row) => formatNumber(row.baseValue, 1),
          },
          {
            title: CORRECTIONS_VI.totalDeviation,
            render: (_, row) => formatNumber(row.totalDeviationPct, 1),
          },
          { title: CORRECTIONS_VI.note, dataIndex: 'reasonText' },
          {
            title: CORRECTIONS_VI.status,
            render: (_, row) => {
              const meta = getStatusMeta(CORRECTION_STATUS, row.status);
              return <Tag color={meta.color}>{meta.label}</Tag>;
            },
          },
          { title: CORRECTIONS_VI.requestedAt, render: (_, row) => formatDateTime(row.createdAt) },
          {
            title: '',
            render: (_, row) => (
              <Space>
                <Input
                  size="small"
                  aria-label={CORRECTIONS_VI.note}
                  placeholder={CORRECTIONS_VI.note}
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
                  {CORRECTIONS_VI.approve}
                </Button>
                <Button
                  size="small"
                  danger
                  onClick={() => {
                    decide.mutate({ row, verb: 'reject' });
                  }}
                >
                  {CORRECTIONS_VI.reject}
                </Button>
              </Space>
            ),
          },
        ]}
      />
    </>
  );
}

function CompletedTrips() {
  const [date, setDate] = useState(() => toVietnamInput(new Date().toISOString()).slice(0, 10));
  const [code, setCode] = useState('');
  const [editing, setEditing] = useState<string>();
  const trips = useQuery({
    queryKey: ['trips', 'COMPLETED', code ? { code } : { date }],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/trips', {
          params: {
            query: { status: 'COMPLETED', ...(code ? { code } : { date }), page: 0, size: 100 },
          },
        }),
      ),
  });

  return (
    <>
      <Space wrap style={{ marginBottom: 12 }}>
        <Input
          type="date"
          aria-label={CORRECTIONS_VI.date}
          value={date}
          disabled={code !== ''}
          style={{ width: 180 }}
          onChange={(e) => {
            if (e.target.value) {
              setDate(e.target.value);
            }
          }}
        />
        <Input.Search
          allowClear
          aria-label={CORRECTIONS_VI.code}
          placeholder={CORRECTIONS_VI.code}
          maxLength={50}
          style={{ width: 260 }}
          onSearch={(text) => {
            setCode(text.trim());
          }}
        />
      </Space>
      <LoadErrorAlert queries={[trips]} />
      <Table<TripSummary>
        size="small"
        rowKey={(row) => row.id ?? ''}
        loading={trips.isLoading}
        dataSource={trips.data?.items ?? []}
        pagination={{ pageSize: 20, hideOnSinglePage: true }}
        columns={[
          { title: CORRECTIONS_VI.trip, dataIndex: 'code' },
          { title: CORRECTIONS_VI.date, render: (_, row) => formatDateTime(row.referenceAt) },
          {
            title: '',
            render: (_, row) => (
              <Can permission="trip.edit_completed">
                <Button
                  size="small"
                  onClick={() => {
                    setEditing(row.id);
                  }}
                >
                  {CORRECTIONS_VI.edit}
                </Button>
              </Can>
            ),
          },
        ]}
      />
      {editing ? (
        <CorrectionDialog
          tripId={editing}
          onClose={() => {
            setEditing(undefined);
          }}
        />
      ) : null}
    </>
  );
}

export function CorrectionsPage() {
  const { hasPermission } = usePermissions();
  return (
    <Card title={<PageTitle icon={<EditOutlined />}>{CORRECTIONS_VI.title}</PageTitle>}>
      <Tabs
        items={[
          ...(hasPermission('edit.approve')
            ? [
                {
                  key: 'pending',
                  label: CORRECTIONS_VI.pendingTab,
                  children: <PendingCorrections />,
                },
              ]
            : []),
          ...(hasPermission('trip.edit_completed')
            ? [{ key: 'trips', label: CORRECTIONS_VI.tripsTab, children: <CompletedTrips /> }]
            : []),
        ]}
      />
    </Card>
  );
}
