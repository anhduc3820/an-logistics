import { ClockCircleOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { ApiError } from '@tms/api-client';
import { formatDate, formatDateTime, formatNumber } from '@tms/domain';
import { FieldErrorsAlert } from '@tms/ui';
import { Alert, Card, Input, Space, Table } from 'antd';
import { useState } from 'react';
import { type DriverShiftHours, fetchShiftHours, type ShiftLine } from './reportsApi';
import { SHIFT_HOURS_VI as T } from './vi';
import { PageTitle } from '../../lib/PageTitle';

/** Số phút thành "8 giờ 30 phút"; chưa có thì gạch ngang. */
export function durationText(minutes: number | null | undefined): string {
  if (minutes === null || minutes === undefined) {
    return '—';
  }
  return `${formatNumber(Math.floor(minutes / 60), 0)} ${T.hours} ${String(minutes % 60)} ${T.minutes}`;
}

function endReasonText(reason: string | undefined): string {
  if (!reason) {
    return T.stillOpen;
  }
  const labels: Readonly<Record<string, string>> = T.endReasons;
  return labels[reason] ?? reason;
}

export function shiftTypeText(code: string | undefined): string {
  if (!code) {
    return '—';
  }
  return T.shiftTypes[code] ?? code;
}

function ShiftLines({ lines }: { readonly lines: readonly ShiftLine[] }) {
  return (
    <Table<ShiftLine>
      size="small"
      rowKey={(l) => l.shiftId ?? ''}
      dataSource={[...lines]}
      pagination={false}
      columns={[
        { title: T.businessDate, render: (_, l) => formatDate(l.businessDate) },
        { title: T.shiftType, render: (_, l) => shiftTypeText(l.shiftType) },
        { title: T.startedAt, render: (_, l) => formatDateTime(l.startedAt) },
        {
          title: T.endedAt,
          render: (_, l) => (l.endedAt ? formatDateTime(l.endedAt) : T.stillOpen),
        },
        { title: T.endReason, render: (_, l) => endReasonText(l.endReason) },
        { title: T.worked, align: 'right', render: (_, l) => durationText(l.workedMinutes) },
        { title: T.overtime, align: 'right', render: (_, l) => durationText(l.overtimeMinutes) },
      ]}
    />
  );
}

/** Giờ ca theo tài xế cho HCNS đối chiếu chấm công (RPT-03, Đ-48 điểm 6). */
export function ShiftHoursPage() {
  const [period, setPeriod] = useState({ from: '', to: '' });
  const report = useQuery({
    queryKey: ['reports', 'shift-hours', period],
    queryFn: () => fetchShiftHours(period),
  });

  return (
    <Card title={<PageTitle icon={<ClockCircleOutlined />}>{T.title}</PageTitle>}>
      <Alert type="info" showIcon title={T.hint} style={{ marginBottom: 12 }} />
      <Space wrap style={{ marginBottom: 12 }}>
        <Input
          type="date"
          aria-label={T.from}
          style={{ width: 170 }}
          value={period.from}
          onChange={(e) => {
            setPeriod({ ...period, from: e.target.value });
          }}
        />
        <Input
          type="date"
          aria-label={T.to}
          style={{ width: 170 }}
          value={period.to}
          onChange={(e) => {
            setPeriod({ ...period, to: e.target.value });
          }}
        />
      </Space>
      <FieldErrorsAlert problem={report.error instanceof ApiError ? report.error.problem : null} />
      <Table<DriverShiftHours>
        size="small"
        loading={report.isLoading}
        rowKey={(d) => d.driverUserId ?? ''}
        dataSource={[...(report.data?.drivers ?? [])]}
        pagination={{ pageSize: 50, hideOnSinglePage: true }}
        expandable={{ expandedRowRender: (d) => <ShiftLines lines={d.lines ?? []} /> }}
        columns={[
          { title: T.driver, dataIndex: 'driverName' },
          { title: T.shifts, align: 'right', render: (_, d) => formatNumber(d.shifts, 0) },
          { title: T.openShifts, align: 'right', render: (_, d) => formatNumber(d.openShifts, 0) },
          { title: T.worked, align: 'right', render: (_, d) => durationText(d.workedMinutes) },
          { title: T.overtime, align: 'right', render: (_, d) => durationText(d.overtimeMinutes) },
        ]}
      />
    </Card>
  );
}
