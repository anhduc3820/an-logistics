import { PlusOutlined, SyncOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useNavigate } from '@tanstack/react-router';
import { unwrapResponse } from '@tms/api-client';
import { formatDate } from '@tms/domain';
import { Can } from '@tms/ui';
import { Button, Card, Checkbox, Space, Table, Tag, Tooltip } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { ConfirmButton } from '../../lib/ConfirmButton';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { useCustomerOptions } from '../orders/useOrderCatalogs';
import type { RecurringOrderView } from './recurringForm';
import { RECURRING_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';
import { SaveErrorAlert } from '../../lib/SaveErrorAlert';

const STATUS_COLOR = { ACTIVE: 'green', PAUSED: 'orange', ARCHIVED: 'default' } as const;

export function errorLabel(code: string | undefined): string {
  return code ? (RECURRING_VI.errorCodes[code] ?? code) : RECURRING_VI.noError;
}

type Action = 'pause' | 'resume' | 'archive';

export function RecurringOrdersPage() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const customers = useCustomerOptions();
  const customerName = new Map(customers.map((c) => [c.value, c.label]));
  const [includeArchived, setIncludeArchived] = useState(false);

  const query = useQuery({
    queryKey: ['recurring-orders', { includeArchived }],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/recurring-orders', { params: { query: { includeArchived } } }),
      ),
  });

  const change = useMutation({
    mutationFn: async ({ row, action }: { row: RecurringOrderView; action: Action }) => {
      const params = { path: { id: row.id ?? '' } };
      const body = { version: row.version ?? 0 };
      if (action === 'pause') {
        return unwrapResponse(
          await api.POST('/api/v1/recurring-orders/{id}/pause', { params, body }),
        );
      }
      if (action === 'resume') {
        return unwrapResponse(
          await api.POST('/api/v1/recurring-orders/{id}/resume', { params, body }),
        );
      }
      return unwrapResponse(
        await api.POST('/api/v1/recurring-orders/{id}/archive', { params, body }),
      );
    },
    onSettled: () => {
      void qc.invalidateQueries({ queryKey: ['recurring-orders'] });
    },
  });

  return (
    <Card
      title={<PageTitle icon={<SyncOutlined />}>{RECURRING_VI.title}</PageTitle>}
      extra={
        <Can permission="order.write">
          <Button
            type="primary"
            icon={<PlusOutlined aria-hidden />}
            onClick={() => {
              void navigate({ to: '/recurring-orders/new', search: { fromOrder: undefined } });
            }}
          >
            {RECURRING_VI.create}
          </Button>
        </Can>
      }
    >
      <Checkbox
        checked={includeArchived}
        style={{ marginBottom: 16 }}
        onChange={(e) => {
          setIncludeArchived(e.target.checked);
        }}
      >
        {RECURRING_VI.showArchived}
      </Checkbox>
      <LoadErrorAlert queries={[query]} />
      <SaveErrorAlert error={change.error} />
      <Table<RecurringOrderView>
        rowKey={(r) => r.id ?? ''}
        loading={query.isLoading}
        dataSource={query.data ?? []}
        pagination={false}
        columns={[
          {
            title: RECURRING_VI.name,
            render: (_, row) => (
              <Link to="/recurring-orders/$id" params={{ id: row.id ?? '' }}>
                {row.name}
              </Link>
            ),
          },
          {
            title: RECURRING_VI.customer,
            render: (_, row) => customerName.get(row.customerId ?? '') ?? '—',
          },
          {
            title: RECURRING_VI.weekdays,
            render: (_, row) =>
              (row.weekdays ?? []).map((d) => RECURRING_VI.weekdayLabels[d - 1] ?? d).join(', '),
          },
          {
            title: RECURRING_VI.validFrom,
            render: (_, row) =>
              `${formatDate(row.validFrom)}${row.validTo ? ` – ${formatDate(row.validTo)}` : ''}`,
          },
          {
            title: RECURRING_VI.status,
            render: (_, row) => {
              const status = row.status ?? 'ACTIVE';
              return <Tag color={STATUS_COLOR[status]}>{RECURRING_VI.statuses[status]}</Tag>;
            },
          },
          {
            title: RECURRING_VI.lastError,
            render: (_, row) =>
              row.openError ? (
                <Tooltip title={RECURRING_VI.errorHint}>
                  <Tag color="red">
                    {formatDate(row.openError.pickupDate)}: {errorLabel(row.openError.errorCode)}
                  </Tag>
                </Tooltip>
              ) : (
                RECURRING_VI.noError
              ),
          },
          {
            render: (_, row) => (
              <Can permission="order.write">
                <Space>
                  {row.status === 'ACTIVE' ? (
                    <Button
                      size="small"
                      onClick={() => {
                        change.mutate({ row, action: 'pause' });
                      }}
                    >
                      {RECURRING_VI.pause}
                    </Button>
                  ) : null}
                  {row.status === 'PAUSED' ? (
                    <Button
                      size="small"
                      onClick={() => {
                        change.mutate({ row, action: 'resume' });
                      }}
                    >
                      {RECURRING_VI.resume}
                    </Button>
                  ) : null}
                  {row.status !== 'ARCHIVED' ? (
                    <ConfirmButton
                      danger
                      question={RECURRING_VI.archiveConfirm}
                      onConfirm={() => {
                        change.mutate({ row, action: 'archive' });
                      }}
                    >
                      {RECURRING_VI.archive}
                    </ConfirmButton>
                  ) : null}
                </Space>
              </Can>
            ),
          },
        ]}
      />
    </Card>
  );
}
