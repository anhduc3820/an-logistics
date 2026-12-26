import type { components } from '@tms/api-client';
import {
  FACT_FLAG,
  formatDateTime,
  formatNumber,
  getStatusMeta,
  STATEMENT_FLAG,
} from '@tms/domain';
import { Space, Table, Tag } from 'antd';
import { SETTLEMENT_VI } from './vi';

export type StatementLine = components['schemas']['LineView'];

function FlagTags({ flags }: { readonly flags: readonly string[] }) {
  return (
    <Space size={4} wrap>
      {flags.map((flag) => {
        const meta = getStatusMeta({ ...STATEMENT_FLAG, ...FACT_FLAG }, flag);
        return (
          <Tag key={flag} color={meta.color}>
            {meta.label}
          </Tag>
        );
      })}
    </Space>
  );
}

/** Cờ của dòng, thêm chỗ thiếu người bốc xếp vì kế toán phải hỏi lại trước khi gửi khách. */
const flagsOf = (row: StatementLine) => [
  ...(row.flags ?? []),
  ...(row.data?.factFlags ?? []).filter((flag) => flag === 'handled_by_missing'),
];

/** Km là của cả chuyến: nói rõ mấy đơn đi chung để không cộng lặp. */
const ordersOnTrips = (row: StatementLine) => {
  const trips = row.data?.trips ?? [];
  return trips.some((t) => t.orderCount != null)
    ? trips.map((t) => (t.orderCount == null ? '?' : String(t.orderCount))).join('; ')
    : '—';
};

const places = (list: readonly string[] | undefined) =>
  list && list.length > 0 ? list.join('; ') : '—';

export function LinesTable({
  lines,
  loading,
}: {
  readonly lines: readonly StatementLine[];
  readonly loading: boolean;
}) {
  return (
    <Table<StatementLine>
      size="small"
      rowKey={(row) => row.id ?? ''}
      loading={loading}
      dataSource={[...lines]}
      pagination={{ pageSize: 50, hideOnSinglePage: true }}
      scroll={{ x: 'max-content' }}
      columns={[
        { title: SETTLEMENT_VI.order, render: (_, row) => row.data?.orderCode ?? '—' },
        {
          title: SETTLEMENT_VI.completedAt,
          render: (_, row) => formatDateTime(row.data?.completedAt),
        },
        {
          title: SETTLEMENT_VI.trip,
          render: (_, row) =>
            row.data?.tripCode ??
            (row.data?.tripId ? <Tag color="processing">{SETTLEMENT_VI.tripRunning}</Tag> : '—'),
        },
        {
          title: SETTLEMENT_VI.plate,
          render: (_, row) =>
            row.data?.vehiclePlate ?? (row.data?.tripId && !row.data.tripCode ? '…' : '—'),
        },
        { title: SETTLEMENT_VI.pickup, render: (_, row) => places(row.data?.pickupPlaces) },
        { title: SETTLEMENT_VI.delivery, render: (_, row) => places(row.data?.deliveryPlaces) },
        {
          title: SETTLEMENT_VI.totalKm,
          align: 'right',
          render: (_, row) => formatNumber(row.data?.totalKm, 1),
        },
        {
          title: SETTLEMENT_VI.ordersOnTrip,
          align: 'right',
          render: (_, row) => ordersOnTrips(row),
        },
        {
          title: SETTLEMENT_VI.weight,
          align: 'right',
          render: (_, row) => formatNumber(row.data?.weightKg),
        },
        { title: SETTLEMENT_VI.flags, render: (_, row) => <FlagTags flags={flagsOf(row)} /> },
      ]}
    />
  );
}
