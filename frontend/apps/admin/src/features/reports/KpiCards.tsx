import { formatNumber } from '@tms/domain';
import { Card, Col, Row, Statistic, Table, Typography } from 'antd';
import type { KpiReport } from './reportsApi';
import { REPORTS_VI } from './vi';

type KpiKey = keyof typeof REPORTS_VI.kpis;

export function percentText(percent: number | undefined): string {
  // API trả null khi mẫu số bằng 0
  return typeof percent !== 'number' ? '—' : `${formatNumber(percent, 1)}%`;
}

const KEYS = Object.keys(REPORTS_VI.kpis) as KpiKey[];

/** Chữ đã định dạng kiểu Việt Nam: không để Statistic tách dấu chấm hàng nghìn thành phần thập phân. */
function Figure({ title, text }: { readonly title: string; readonly text: string }) {
  return <Statistic title={title} value={text} formatter={() => text} />;
}

/** Chỉ số cả kỳ, thời gian chờ và bốc/dỡ, ngoại lệ (tab 2 § Chỉ số vận hành). */
export function KpiCards({ report }: { readonly report: KpiReport }) {
  return (
    <>
      <Typography.Title level={5}>{REPORTS_VI.kpiTitle}</Typography.Title>
      <Row gutter={[12, 12]}>
        <Col xs={12} md={6}>
          <Card size="small">
            <Figure title={REPORTS_VI.completedTrips} text={formatNumber(report.completedTrips)} />
          </Card>
        </Col>
        {KEYS.map((key) => {
          const kpi = report[key];
          const ratio = kpi?.value;
          const target = kpi?.targetPercent;
          return (
            <Col xs={12} md={6} key={key}>
              <Card size="small">
                <Figure title={REPORTS_VI.kpis[key]} text={percentText(ratio?.percent)} />
                <Typography.Text type="secondary">
                  {formatNumber(ratio?.numerator)} / {formatNumber(ratio?.denominator)}
                  {typeof target !== 'number'
                    ? ''
                    : ` · ${REPORTS_VI.target} ${key === 'backfilled' ? `${REPORTS_VI.atMost} ` : ''}${String(target)}%`}
                </Typography.Text>
              </Card>
            </Col>
          );
        })}
        <Col xs={12} md={6}>
          <Card size="small">
            <Figure
              title={REPORTS_VI.customerRescheduled}
              text={formatNumber(report.customerRescheduledOrders)}
            />
          </Card>
        </Col>
        <Col xs={12} md={6}>
          <Card size="small">
            <Figure
              title={REPORTS_VI.dispatchMedian}
              text={formatNumber(report.dispatchMedianMin, 1)}
            />
          </Card>
        </Col>
      </Row>

      <Typography.Title level={5}>{REPORTS_VI.durationsTitle}</Typography.Title>
      <Table
        size="small"
        rowKey={(r) => `${r.customerName ?? ''}|${r.locationName ?? ''}`}
        dataSource={report.durations ?? []}
        pagination={{ pageSize: 20, hideOnSinglePage: true }}
        scroll={{ x: true }}
        columns={[
          { title: REPORTS_VI.customer, dataIndex: 'customerName' },
          {
            title: REPORTS_VI.location,
            render: (_, r) => r.locationName ?? REPORTS_VI.otherLocation,
          },
          { title: REPORTS_VI.stops, align: 'right', render: (_, r) => formatNumber(r.stops) },
          {
            title: REPORTS_VI.waitMedian,
            align: 'right',
            render: (_, r) => formatNumber(r.waitMedianMin, 1),
          },
          {
            title: REPORTS_VI.waitP90,
            align: 'right',
            render: (_, r) => formatNumber(r.waitP90Min, 1),
          },
          {
            title: REPORTS_VI.handlingMedian,
            align: 'right',
            render: (_, r) => formatNumber(r.handlingMedianMin, 1),
          },
          {
            title: REPORTS_VI.handlingP90,
            align: 'right',
            render: (_, r) => formatNumber(r.handlingP90Min, 1),
          },
        ]}
      />

      <Typography.Title level={5}>{REPORTS_VI.exceptionsTitle}</Typography.Title>
      <Table
        size="small"
        rowKey={(r) => `${r.type ?? ''}|${r.reasonCode ?? ''}`}
        dataSource={report.exceptions ?? []}
        pagination={false}
        columns={[
          {
            title: REPORTS_VI.exceptionType,
            render: (_, r) =>
              (REPORTS_VI.exceptionTypes as Record<string, string>)[r.type ?? ''] ?? r.type,
          },
          { title: REPORTS_VI.reason, render: (_, r) => r.reasonCode ?? '—' },
          { title: REPORTS_VI.trips, align: 'right', render: (_, r) => formatNumber(r.trips) },
        ]}
      />
    </>
  );
}
