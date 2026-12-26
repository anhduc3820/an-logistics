import { DownloadOutlined, PlusOutlined, ShoppingOutlined } from '@ant-design/icons';
import { useMutation, useQuery } from '@tanstack/react-query';
import { Link, useNavigate } from '@tanstack/react-router';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import { formatDateTime, formatWeightKg, getStatusMeta, ORDER_STATUS } from '@tms/domain';
import { Can, FieldErrorsAlert } from '@tms/ui';
import { Alert, Button, Card, Input, Select, Space, Table, Tag } from 'antd';
import { api } from '../../lib/api';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { useCustomerOptions } from './useOrderCatalogs';
import { ORDERS_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';

type OrderSummary = components['schemas']['OrderSummaryView'];
type OrderStatusCode = NonNullable<OrderSummary['status']>;

export interface OrdersPageProps {
  readonly q?: string | undefined;
  readonly status?: string | undefined;
  readonly customerId?: string | undefined;
  readonly page: number;
}

const STATUS_OPTIONS = Object.entries(ORDER_STATUS).map(([value, meta]) => ({
  value,
  label: meta.label,
}));

export function OrdersPage({ q, status, customerId, page }: OrdersPageProps) {
  const navigate = useNavigate();
  const customers = useCustomerOptions();
  const customerName = new Map(customers.map((c) => [c.value, c.label]));
  const filters = {
    ...(q ? { q } : {}),
    ...(status ? { status: status as OrderStatusCode } : {}),
    ...(customerId ? { customerId } : {}),
  };

  const setFilter = (next: Partial<OrdersPageProps>) => {
    void navigate({ to: '/orders', search: { q, status, customerId, page: 0, ...next } });
  };

  const query = useQuery({
    queryKey: ['orders', { q, status, customerId, page }],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/orders', { params: { query: { ...filters, page, size: 20 } } }),
      ),
  });

  const exportMutation = useMutation({
    mutationFn: async () =>
      unwrapResponse(await api.GET('/api/v1/orders/export', { params: { query: filters } })),
  });
  const jobId = exportMutation.data?.jobId;

  const jobQuery = useQuery({
    queryKey: ['exports', jobId],
    enabled: Boolean(jobId),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/exports/{id}', { params: { path: { id: jobId ?? '' } } }),
      ),
    refetchInterval: (state) =>
      state.state.error ||
      state.state.data?.status === 'DONE' ||
      state.state.data?.status === 'FAILED'
        ? false
        : 1500,
  });
  const job = jobQuery.data;
  const exportFailed = job?.status === 'FAILED' || jobQuery.isError;
  const exporting =
    exportMutation.isPending || (Boolean(jobId) && job?.status !== 'DONE' && !exportFailed);

  return (
    <Card
      title={<PageTitle icon={<ShoppingOutlined />}>{ORDERS_VI.title}</PageTitle>}
      extra={
        <Space>
          <Button
            icon={<DownloadOutlined aria-hidden />}
            loading={exporting}
            onClick={() => {
              exportMutation.mutate();
            }}
          >
            {exporting ? ORDERS_VI.exporting : ORDERS_VI.export}
          </Button>
          <Can permission="order.write">
            <Button
              type="primary"
              icon={<PlusOutlined aria-hidden />}
              onClick={() => {
                void navigate({ to: '/orders/new', search: { from: undefined } });
              }}
            >
              {ORDERS_VI.create}
            </Button>
          </Can>
        </Space>
      }
    >
      <Space style={{ marginBottom: 16 }} wrap>
        <Input.Search
          key={q ?? ''}
          allowClear
          defaultValue={q ?? ''}
          placeholder={ORDERS_VI.searchPlaceholder}
          style={{ width: 320 }}
          onSearch={(value) => {
            setFilter({ q: value.trim() || undefined });
          }}
        />
        <Select
          allowClear
          value={status ?? null}
          placeholder={ORDERS_VI.allStatuses}
          options={STATUS_OPTIONS}
          style={{ width: 220 }}
          onChange={(value: string | null | undefined) => {
            setFilter({ status: value ?? undefined });
          }}
        />
        <Select
          allowClear
          showSearch={{ optionFilterProp: 'label' }}
          value={customerId ?? null}
          placeholder={ORDERS_VI.allCustomers}
          options={customers}
          style={{ width: 300 }}
          onChange={(value: string | null | undefined) => {
            setFilter({ customerId: value ?? undefined });
          }}
        />
      </Space>

      <FieldErrorsAlert
        problem={exportMutation.error instanceof ApiError ? exportMutation.error.problem : null}
      />
      {job?.status === 'DONE' && job.downloadUrl ? (
        <Alert
          type="success"
          style={{ marginBottom: 16 }}
          title={ORDERS_VI.exportReady}
          action={
            <Button type="link" href={job.downloadUrl}>
              {ORDERS_VI.download}
            </Button>
          }
        />
      ) : null}
      {exportFailed ? (
        <Alert type="error" style={{ marginBottom: 16 }} title={ORDERS_VI.exportFailed} />
      ) : null}

      <LoadErrorAlert queries={[query]} />
      <Table<OrderSummary>
        rowKey={(r) => r.id ?? ''}
        loading={query.isLoading}
        dataSource={query.data?.items ?? []}
        pagination={{
          current: page + 1,
          pageSize: 20,
          total: query.data?.total ?? 0,
          showSizeChanger: false,
          onChange: (p) => {
            setFilter({ page: p - 1 });
          },
        }}
        columns={[
          {
            title: ORDERS_VI.code,
            render: (_, row) => (
              <Space size={4}>
                <Link to="/orders/$orderId" params={{ orderId: row.id ?? '' }}>
                  {row.code}
                </Link>
                {row.recurringOrderId ? <Tag>{ORDERS_VI.recurringBadge}</Tag> : null}
              </Space>
            ),
          },
          {
            title: ORDERS_VI.customerRef,
            dataIndex: 'customerRef',
            render: (v: string | undefined) => v ?? '—',
          },
          {
            title: ORDERS_VI.customer,
            render: (_, row) => customerName.get(row.customerId ?? '') ?? '—',
          },
          {
            title: ORDERS_VI.type,
            render: (_, row) => (row.type ? ORDERS_VI.types[row.type] : '—'),
          },
          {
            title: ORDERS_VI.status,
            render: (_, row) => {
              const meta = getStatusMeta(ORDER_STATUS, row.status);
              return <Tag color={meta.color}>{meta.label}</Tag>;
            },
          },
          {
            title: ORDERS_VI.weight,
            render: (_, row) => formatWeightKg(row.totalWeightKg),
          },
          {
            title: ORDERS_VI.createdAt,
            className: 'nowrap',
            render: (_, row) => formatDateTime(row.createdAt),
          },
          {
            render: (_, row) => (
              <Can permission="order.write">
                <Button
                  size="small"
                  onClick={() => {
                    void navigate({ to: '/orders/new', search: { from: row.id } });
                  }}
                >
                  {ORDERS_VI.createSimilar}
                </Button>
              </Can>
            ),
          },
        ]}
      />
    </Card>
  );
}
