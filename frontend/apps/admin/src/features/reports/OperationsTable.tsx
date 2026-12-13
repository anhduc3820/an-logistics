import { formatDate, formatNumber } from '@tms/domain';
import { Table } from 'antd';
import { percentText } from './KpiCards';
import type { GroupBy, OperationsRow } from './reportsApi';
import { REPORTS_VI } from './vi';

export function groupLabel(row: OperationsRow, groupBy: GroupBy): string {
  return groupBy === 'DAY' ? formatDate(row.label) : (row.label ?? '—');
}

export function OperationsTable({
  rows,
  groupBy,
  loading,
}: {
  readonly rows: readonly OperationsRow[];
  readonly groupBy: GroupBy;
  readonly loading: boolean;
}) {
  const columns = REPORTS_VI.columns;
  return (
    <Table<OperationsRow>
      size="small"
      loading={loading}
      rowKey={(r) => r.key ?? ''}
      dataSource={[...rows]}
      pagination={{ pageSize: 50, hideOnSinglePage: true }}
      scroll={{ x: true }}
      columns={[
        { title: REPORTS_VI.groups[groupBy], render: (_, r) => groupLabel(r, groupBy) },
        {
          title: REPORTS_VI.completedTrips,
          align: 'right',
          render: (_, r) => formatNumber(r.completedTrips),
        },
        {
          title: columns.kmValid,
          align: 'right',
          render: (_, r) => percentText(r.kmValid?.percent),
        },
        {
          title: columns.backfilled,
          align: 'right',
          render: (_, r) => percentText(r.backfilled?.percent),
        },
        {
          title: columns.evidenceComplete,
          align: 'right',
          render: (_, r) => percentText(r.evidenceComplete?.percent),
        },
        { title: columns.onTime, align: 'right', render: (_, r) => percentText(r.onTime?.percent) },
        {
          title: columns.withException,
          align: 'right',
          render: (_, r) => percentText(r.withException?.percent),
        },
        { title: columns.totalKm, align: 'right', render: (_, r) => formatNumber(r.totalKm, 1) },
        { title: columns.emptyKm, align: 'right', render: (_, r) => formatNumber(r.emptyKm, 1) },
        {
          title: columns.vehicleUsedDays,
          align: 'right',
          render: (_, r) => formatNumber(r.vehicleUsedDays),
        },
      ]}
    />
  );
}
