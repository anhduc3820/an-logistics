import { FileTextOutlined } from '@ant-design/icons';
import { useMutation, useQuery } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import {
  formatDateTime,
  getStatusMeta,
  PAPERWORK_STATUS,
  toVietnamInput,
  type PaperworkStatus,
} from '@tms/domain';
import { Can, FieldErrorsAlert, usePermissions } from '@tms/ui';
import { Button, Card, Input, Select, Space, Table, Tag } from 'antd';
import { useMemo, useState } from 'react';
import { api } from '../../lib/api';
import { useCustomerOptions } from '../orders/useOrderCatalogs';
import { PAPERWORK_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';

type Row = components['schemas']['PaperworkView'];

const PAGE_SIZE = 50;

/** Đơn còn nợ chứng từ gốc (DOC-01, BR-20). */
export function PaperworkPage() {
  const [status, setStatus] = useState<PaperworkStatus>();
  const [customerId, setCustomerId] = useState<string>();
  const [driverId, setDriverId] = useState<string>();
  const [orderSearch, setOrderSearch] = useState('');
  const [fromDate, setFromDate] = useState('');
  const [toDate, setToDate] = useState('');
  const [page, setPage] = useState(0);
  const customers = useCustomerOptions();
  const { hasPermission } = usePermissions();
  const canReadOrder = hasPermission('order.read');

  const drivers = useQuery({
    queryKey: ['drivers', 'options'],
    enabled: hasPermission('fleet.read'),
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/drivers', { params: { query: { page: 0, size: 200 } } }),
      ),
  });
  const driverOptions = (drivers.data?.items ?? []).map((d) => ({
    value: d.id ?? '',
    label: d.fullName ?? d.employeeCode ?? '',
  }));

  const list = useQuery({
    queryKey: ['paperwork', status, customerId, driverId, page],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/paperwork', {
          params: {
            query: {
              page,
              size: PAGE_SIZE,
              ...(status ? { status } : {}),
              ...(customerId ? { customerId } : {}),
              ...(driverId ? { driverId } : {}),
            },
          },
        }),
      ),
  });

  const act = useMutation({
    mutationFn: async ({ row, verb }: { row: Row; verb: 'receive' | 'return-to-customer' }) =>
      unwrapResponse(
        await api.POST(`/api/v1/paperwork/{orderId}/${verb}`, {
          params: { path: { orderId: row.orderId ?? '' } },
          body: { version: row.version ?? 0 },
        }),
      ),
    onSettled: () => {
      void list.refetch();
    },
  });
  const failed = act.error ?? list.error;
  const customerName = new Map(customers.map((c) => [c.value, c.label]));
  const driverName = new Map(driverOptions.map((d) => [d.value, d.label]));

  const hasClientFilter = Boolean(orderSearch.trim() || fromDate || toDate);
  const filteredRows = useMemo(() => {
    const raw = list.data?.items ?? [];
    if (!hasClientFilter) {
      return raw;
    }
    const q = orderSearch.trim().toLowerCase();
    return raw.filter((row) => {
      if (q && !(row.orderCode ?? '').toLowerCase().includes(q)) {
        return false;
      }
      if (fromDate || toDate) {
        const refTs = row.receivedAt ?? row.collectedAt;
        const vnDate = refTs ? toVietnamInput(refTs).slice(0, 10) : '';
        if (!vnDate) {
          return false;
        }
        if (fromDate && vnDate < fromDate) {
          return false;
        }
        if (toDate && vnDate > toDate) {
          return false;
        }
      }
      return true;
    });
  }, [list.data?.items, hasClientFilter, orderSearch, fromDate, toDate]);

  return (
    <Card title={<PageTitle icon={<FileTextOutlined />}>{PAPERWORK_VI.title}</PageTitle>}>
      <Space wrap style={{ marginBottom: 12 }}>
        <Input.Search
          allowClear
          value={orderSearch}
          placeholder={PAPERWORK_VI.searchOrderPlaceholder}
          style={{ width: 220 }}
          onChange={(e) => {
            setOrderSearch(e.target.value);
          }}
        />
        <Select
          aria-label={PAPERWORK_VI.status}
          placeholder={PAPERWORK_VI.owed}
          allowClear
          style={{ width: 220 }}
          value={status ?? null}
          options={Object.entries(PAPERWORK_STATUS).map(([value, meta]) => ({
            value: value as PaperworkStatus,
            label: meta.label,
          }))}
          onChange={(value?: PaperworkStatus | null) => {
            setStatus(value ?? undefined);
            setPage(0);
          }}
        />
        <Select
          aria-label={PAPERWORK_VI.customer}
          placeholder={PAPERWORK_VI.customer}
          allowClear
          showSearch={{ optionFilterProp: 'label' }}
          style={{ width: 260 }}
          value={customerId ?? null}
          options={customers}
          onChange={(value?: string | null) => {
            setCustomerId(value ?? undefined);
            setPage(0);
          }}
        />
        {driverOptions.length > 0 ? (
          <Select
            aria-label={PAPERWORK_VI.driver}
            placeholder={PAPERWORK_VI.driver}
            allowClear
            showSearch={{ optionFilterProp: 'label' }}
            style={{ width: 220 }}
            value={driverId ?? null}
            options={driverOptions}
            onChange={(value?: string | null) => {
              setDriverId(value ?? undefined);
              setPage(0);
            }}
          />
        ) : null}
        <Input
          type="date"
          aria-label={PAPERWORK_VI.fromDate}
          value={fromDate}
          style={{ width: 155 }}
          onChange={(e) => {
            setFromDate(e.target.value);
          }}
        />
        <Input
          type="date"
          aria-label={PAPERWORK_VI.toDate}
          value={toDate}
          style={{ width: 155 }}
          onChange={(e) => {
            setToDate(e.target.value);
          }}
        />
      </Space>
      <FieldErrorsAlert problem={failed instanceof ApiError ? failed.problem : null} />
      <Table<Row>
        size="small"
        rowKey={(row) => row.orderId ?? ''}
        loading={list.isLoading}
        dataSource={filteredRows}
        pagination={{
          current: page + 1,
          pageSize: PAGE_SIZE,
          total: hasClientFilter ? filteredRows.length : (list.data?.total ?? 0),
          hideOnSinglePage: true,
          onChange: (next) => {
            setPage(next - 1);
          },
        }}
        columns={[
          {
            title: PAPERWORK_VI.order,
            render: (_, row) =>
              canReadOrder && row.orderId ? (
                <a href={`/orders/${row.orderId}`}>{row.orderCode ?? '—'}</a>
              ) : (
                (row.orderCode ?? '—')
              ),
          },
          {
            title: PAPERWORK_VI.customer,
            render: (_, row) => customerName.get(row.customerId ?? '') ?? '—',
          },
          {
            title: PAPERWORK_VI.driver,
            render: (_, row) => driverName.get(row.driverId ?? '') ?? '—',
          },
          {
            title: PAPERWORK_VI.status,
            render: (_, row) => {
              const meta = getStatusMeta(PAPERWORK_STATUS, row.status);
              return <Tag color={meta.color}>{meta.label}</Tag>;
            },
          },
          {
            title: PAPERWORK_VI.collectedAt,
            render: (_, row) => (row.collectedAt ? formatDateTime(row.collectedAt) : '—'),
          },
          {
            title: PAPERWORK_VI.receivedAt,
            render: (_, row) => (row.receivedAt ? formatDateTime(row.receivedAt) : '—'),
          },
          {
            title: '',
            render: (_, row) => (
              <Can permission="paperwork.office">
                <Space>
                  {row.status === 'NOT_COLLECTED' || row.status === 'COLLECTED_BY_DRIVER' ? (
                    <Button
                      size="small"
                      onClick={() => {
                        act.mutate({ row, verb: 'receive' });
                      }}
                    >
                      {PAPERWORK_VI.receive}
                    </Button>
                  ) : null}
                  {row.status === 'RECEIVED_BY_OFFICE' && row.returnRequired ? (
                    <Button
                      size="small"
                      onClick={() => {
                        act.mutate({ row, verb: 'return-to-customer' });
                      }}
                    >
                      {PAPERWORK_VI.returnToCustomer}
                    </Button>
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
