import { BarChartOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { ApiError } from '@tms/api-client';
import { Can, FieldErrorsAlert } from '@tms/ui';
import { Card, Input, Select, Space, Spin, Typography } from 'antd';
import { lazy, Suspense, useMemo, useState } from 'react';
import { ExportButton } from './ExportButton';
import { KpiCards } from './KpiCards';
import { groupLabel, OperationsTable } from './OperationsTable';
import { fetchKpis, fetchOperations, type GroupBy, type ReportFilter } from './reportsApi';
import { REPORTS_VI } from './vi';
import { PageTitle } from '../../lib/PageTitle';

const ReportChart = lazy(() => import('./ReportChart'));

/** Báo cáo vận hành theo ngày, xe, tài xế, khách (RPT-03). */
export function ReportsPage() {
  const [filter, setFilter] = useState<ReportFilter>({ from: '', to: '', groupBy: 'DAY' });
  const operations = useQuery({
    queryKey: ['reports', 'operations', filter],
    queryFn: () => fetchOperations(filter),
  });
  const kpis = useQuery({
    queryKey: ['reports', 'kpis', filter.from, filter.to],
    queryFn: () => fetchKpis(filter),
  });
  const error = operations.error ?? kpis.error;
  const rows = useMemo(() => operations.data?.rows ?? [], [operations.data]);
  const labels = useMemo(
    () => rows.map((r) => groupLabel(r, filter.groupBy)),
    [rows, filter.groupBy],
  );
  const values = useMemo(() => rows.map((r) => r.completedTrips ?? 0), [rows]);

  return (
    <Card title={<PageTitle icon={<BarChartOutlined />}>{REPORTS_VI.title}</PageTitle>}>
      <Space wrap style={{ marginBottom: 12 }}>
        <Input
          type="date"
          aria-label={REPORTS_VI.from}
          style={{ width: 170 }}
          value={filter.from}
          onChange={(e) => {
            setFilter({ ...filter, from: e.target.value });
          }}
        />
        <Input
          type="date"
          aria-label={REPORTS_VI.to}
          style={{ width: 170 }}
          value={filter.to}
          onChange={(e) => {
            setFilter({ ...filter, to: e.target.value });
          }}
        />
        <Select<GroupBy>
          aria-label={REPORTS_VI.groupBy}
          style={{ width: 180 }}
          value={filter.groupBy}
          onChange={(groupBy) => {
            setFilter({ ...filter, groupBy });
          }}
          options={Object.entries(REPORTS_VI.groups).map(([value, label]) => ({
            value: value as GroupBy,
            label,
          }))}
        />
        <Can permission="report.export">
          <ExportButton filter={filter} />
        </Can>
      </Space>
      <FieldErrorsAlert problem={error instanceof ApiError ? error.problem : null} />

      <Typography.Title level={5}>{REPORTS_VI.chartTitle}</Typography.Title>
      <Suspense fallback={<Spin />}>
        <ReportChart title={REPORTS_VI.chartTitle} labels={labels} values={values} />
      </Suspense>
      <OperationsTable rows={rows} groupBy={filter.groupBy} loading={operations.isLoading} />
      {kpis.data ? <KpiCards report={kpis.data} /> : <Spin />}
    </Card>
  );
}
