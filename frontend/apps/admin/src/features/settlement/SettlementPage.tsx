import { AccountBookOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { ApiError, type components, unwrapResponse } from '@tms/api-client';
import {
  formatDate,
  getStatusMeta,
  SETTLEMENT_PERIOD_STATUS,
  type SettlementPeriodStatus,
} from '@tms/domain';
import { FieldErrorsAlert } from '@tms/ui';
import { Button, Card, Select, Space, Table, Tabs, Tag } from 'antd';
import { useState } from 'react';
import { api } from '../../lib/api';
import { useCustomerOptions } from '../orders/useOrderCatalogs';
import { DiscrepanciesPanel, useDiscrepancies } from './DiscrepanciesPanel';
import { LinesTable } from './LinesTable';
import { PeriodDrawer } from './PeriodDrawer';
import { ReopenRequestsPanel } from './ReopenRequestsPanel';
import { SETTLEMENT_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';

type Period = components['schemas']['PeriodView'];

const PAGE_SIZE = 50;

/** Bảng kê theo khách và kỳ, chốt kỳ, mở lại (RPT-01, RPT-02). */
export function SettlementPage() {
  const [customerId, setCustomerId] = useState<string>();
  const [status, setStatus] = useState<SettlementPeriodStatus>();
  const [page, setPage] = useState(0);
  const [opened, setOpened] = useState<string>();
  const customers = useCustomerOptions();

  const periods = useQuery({
    queryKey: ['settlement-periods', customerId, status, page],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/settlement/periods', {
          params: {
            query: {
              page,
              size: PAGE_SIZE,
              ...(customerId ? { customerId } : {}),
              ...(status ? { status } : {}),
            },
          },
        }),
      ),
  });
  const awaiting = useQuery({
    queryKey: ['settlement-awaiting', customerId],
    queryFn: async () =>
      unwrapResponse(
        await api.GET('/api/v1/settlement/awaiting-paperwork', {
          params: { query: customerId ? { customerId } : {} },
        }),
      ),
  });
  const openDiscrepancies = useDiscrepancies('OPEN').data?.total ?? 0;
  const failed = periods.error ?? awaiting.error;

  return (
    <Card title={<PageTitle icon={<AccountBookOutlined />}>{SETTLEMENT_VI.title}</PageTitle>}>
      <Space wrap style={{ marginBottom: 12 }}>
        <Select
          aria-label={SETTLEMENT_VI.customer}
          placeholder={SETTLEMENT_VI.customer}
          allowClear
          showSearch={{ optionFilterProp: 'label' }}
          style={{ width: 280 }}
          value={customerId ?? null}
          options={customers}
          onChange={(value?: string | null) => {
            setCustomerId(value ?? undefined);
            setPage(0);
          }}
        />
        <Select
          aria-label={SETTLEMENT_VI.status}
          placeholder={SETTLEMENT_VI.status}
          allowClear
          style={{ width: 200 }}
          value={status ?? null}
          options={Object.entries(SETTLEMENT_PERIOD_STATUS).map(([value, meta]) => ({
            value: value as SettlementPeriodStatus,
            label: meta.label,
          }))}
          onChange={(value?: SettlementPeriodStatus | null) => {
            setStatus(value ?? undefined);
            setPage(0);
          }}
        />
      </Space>
      <FieldErrorsAlert problem={failed instanceof ApiError ? failed.problem : null} />
      <Tabs
        items={[
          {
            key: 'periods',
            label: SETTLEMENT_VI.periodsTab,
            children: (
              <Table<Period>
                size="small"
                rowKey={(row) => row.id ?? ''}
                loading={periods.isLoading}
                dataSource={periods.data?.items ?? []}
                pagination={{
                  current: page + 1,
                  pageSize: PAGE_SIZE,
                  total: periods.data?.total ?? 0,
                  hideOnSinglePage: true,
                  onChange: (next) => {
                    setPage(next - 1);
                  },
                }}
                columns={[
                  { title: SETTLEMENT_VI.customer, dataIndex: 'customerName' },
                  { title: SETTLEMENT_VI.contract, render: (_, row) => row.contractCode ?? '—' },
                  {
                    title: SETTLEMENT_VI.period,
                    render: (_, row) => (
                      <Button
                        type="link"
                        onClick={() => {
                          setOpened(row.id);
                        }}
                      >
                        {`${formatDate(row.periodStart)} – ${formatDate(row.periodEnd)}`}
                      </Button>
                    ),
                  },
                  {
                    title: SETTLEMENT_VI.status,
                    render: (_, row) => {
                      const meta = getStatusMeta(SETTLEMENT_PERIOD_STATUS, row.status);
                      return <Tag color={meta.color}>{meta.label}</Tag>;
                    },
                  },
                  { title: SETTLEMENT_VI.lineCount, dataIndex: 'lineCount' },
                  { title: SETTLEMENT_VI.version, render: (_, row) => row.currentVersion || '—' },
                ]}
              />
            ),
          },
          {
            key: 'awaiting',
            label: SETTLEMENT_VI.awaitingTab,
            children: <LinesTable lines={awaiting.data ?? []} loading={awaiting.isLoading} />,
          },
          {
            key: 'reopen',
            label: SETTLEMENT_VI.reopenTab,
            children: <ReopenRequestsPanel onOpen={setOpened} />,
          },
          {
            key: 'discrepancies',
            label: openDiscrepancies
              ? `${SETTLEMENT_VI.discrepancyTab} (${String(openDiscrepancies)})`
              : SETTLEMENT_VI.discrepancyTab,
            children: <DiscrepanciesPanel onOpen={setOpened} />,
          },
        ]}
      />
      {opened ? (
        <PeriodDrawer
          periodId={opened}
          onClose={() => {
            setOpened(undefined);
          }}
        />
      ) : null}
    </Card>
  );
}
