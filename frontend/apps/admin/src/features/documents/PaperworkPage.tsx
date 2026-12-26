import { FileTextOutlined } from '@ant-design/icons';
import { useMutation, useQuery } from '@tanstack/react-query';
import { type components, unwrapResponse } from '@tms/api-client';
import {
  formatDateTime,
  fromVietnamInput,
  getStatusMeta,
  PAPERWORK_STATUS,
  type PaperworkStatus,
} from '@tms/domain';
import { Can, usePermissions } from '@tms/ui';
import { Card, Input, Select, Space, Table, Tag } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { ConfirmButton } from '../../lib/ConfirmButton';
import { LoadErrorAlert } from '../../lib/LoadErrorAlert';
import { useCustomerOptions } from '../orders/useOrderCatalogs';
import { PAPERWORK_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';
import { SaveErrorAlert } from '../../lib/SaveErrorAlert';

type Row = components['schemas']['PaperworkView'];

const PAGE_SIZE = 50;

/** 00:00 giờ Việt Nam của ngày `date`, lùi/tiến `days` ngày. */
function dayStart(date: string, days = 0): string | undefined {
  const start = date ? fromVietnamInput(`${date}T00:00`) : null;
  return start ? new Date(Date.parse(start) + days * 86_400_000).toISOString() : undefined;
}

/** Đơn còn nợ chứng từ gốc (DOC-01, BR-20). */
export function PaperworkPage() {
  const [status, setStatus] = useState<PaperworkStatus>();
  const [customerId, setCustomerId] = useState<string>();
  const [driverId, setDriverId] = useState<string>();
  const [orderCode, setOrderCode] = useState('');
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

  const from = dayStart(fromDate);
  // `to` không gồm cả, nên lấy 00:00 của ngày kế tiếp
  const to = dayStart(toDate, 1);

  const list = useQuery({
    queryKey: ['paperwork', status, customerId, driverId, orderCode, fromDate, toDate, page],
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
              ...(orderCode ? { orderCode } : {}),
              ...(from ? { from } : {}),
              ...(to ? { to } : {}),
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
  const failed = act.error;
  const customerName = new Map(customers.map((c) => [c.value, c.label]));
  const driverName = new Map(driverOptions.map((d) => [d.value, d.label]));

  return (
    <Card title={<PageTitle icon={<FileTextOutlined />}>{PAPERWORK_VI.title}</PageTitle>}>
      <Space wrap style={{ marginBottom: 12 }}>
        <Input.Search
          allowClear
          maxLength={40}
          placeholder={PAPERWORK_VI.searchOrderPlaceholder}
          style={{ width: 220 }}
          onSearch={(value) => {
            setOrderCode(value.trim());
            setPage(0);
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
            setPage(0);
          }}
        />
        <Input
          type="date"
          aria-label={PAPERWORK_VI.toDate}
          value={toDate}
          style={{ width: 155 }}
          onChange={(e) => {
            setToDate(e.target.value);
            setPage(0);
          }}
        />
      </Space>
      <SaveErrorAlert error={failed} />
      <LoadErrorAlert queries={[list]} />
      <Table<Row>
        size="small"
        rowKey={(row) => row.orderId ?? ''}
        loading={list.isLoading}
        dataSource={list.data?.items ?? []}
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
                    <ConfirmButton
                      question={PAPERWORK_VI.receiveConfirm}
                      onConfirm={() => {
                        act.mutate({ row, verb: 'receive' });
                      }}
                    >
                      {PAPERWORK_VI.receive}
                    </ConfirmButton>
                  ) : null}
                  {row.status === 'RECEIVED_BY_OFFICE' && row.returnRequired ? (
                    <ConfirmButton
                      question={PAPERWORK_VI.returnToCustomerConfirm}
                      onConfirm={() => {
                        act.mutate({ row, verb: 'return-to-customer' });
                      }}
                    >
                      {PAPERWORK_VI.returnToCustomer}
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
