import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { PermissionsProvider } from '@tms/ui';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();

vi.mock('../../lib/api', () => ({
  api: { GET: (...args: unknown[]) => get(...args) as unknown },
}));
// ECharts cần canvas, jsdom không có
vi.mock('./ReportChart', () => ({ default: () => null }));

import { ReportsPage } from './ReportsPage';
import { REPORTS_VI } from './vi';

afterEach(() => {
  cleanup();
  get.mockReset();
});

const ratio = (numerator: number, denominator: number, percent?: number) => ({
  numerator,
  denominator,
  ...(percent === undefined ? {} : { percent }),
});

const kpi = (value: ReturnType<typeof ratio>, targetPercent?: number) => ({
  value,
  ...(targetPercent === undefined ? {} : { targetPercent }),
});

const KPIS = {
  completedTrips: 1250,
  evidenceComplete: kpi(ratio(197, 200, 98.5), 98),
  kmValid: kpi(ratio(0, 0)),
  backfilled: kpi(ratio(1, 100, 1), 5),
  onTime: kpi(ratio(0, 0)),
  firstAttempt: kpi(ratio(0, 0)),
  customerRescheduledOrders: 3,
  paperworkOnTime: kpi(ratio(0, 0)),
  withException: kpi(ratio(0, 0)),
  vehicleUsage: kpi(ratio(0, 0)),
  emptyKm: kpi(ratio(0, 0)),
  devicePosition: kpi(ratio(0, 0), 90),
  syncedWithin2Min: kpi(ratio(0, 0)),
  durations: [{ customerName: 'Khách A', stops: 2, waitMedianMin: 12.5 }],
  exceptions: [{ type: 'ODOMETER_ANOMALY', trips: 1 }],
};

const OPERATIONS = {
  groupBy: 'DAY',
  rows: [
    {
      key: '2026-12-01',
      label: '2026-12-01',
      completedTrips: 4,
      kmValid: ratio(3, 4, 75),
      backfilled: ratio(0, 0),
      evidenceComplete: ratio(0, 0),
      onTime: ratio(0, 0),
      withException: ratio(0, 4, 0),
      totalKm: 8450.5,
      emptyKm: 120,
      vehicleUsedDays: 2,
    },
  ],
};

function show(permissions: string[]) {
  get.mockImplementation((path: string) =>
    Promise.resolve({
      data: path === '/api/v1/reports/kpis' ? KPIS : OPERATIONS,
      response: new Response(null, { status: 200 }),
    }),
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <PermissionsProvider permissions={permissions}>
        <ReportsPage />
      </PermissionsProvider>
    </QueryClientProvider>,
  );
}

/** Tham số truy vấn của lần gọi gần nhất tới một đường dẫn. */
function queryOf(path: string): unknown {
  const calls = get.mock.calls as Array<[string, { params: { query: unknown } }]>;
  return calls.filter(([called]) => called === path).at(-1)?.[1].params.query;
}

describe('báo cáo vận hành (RPT-03)', () => {
  it('hiện số theo định dạng Việt Nam, mẫu số 0 hiện gạch ngang', async () => {
    show(['report.read']);

    expect(await screen.findByText('01/12/2026')).toBeInTheDocument();
    expect(screen.getByText('8.450,5')).toBeInTheDocument();
    expect(screen.getByText('98,5%')).toBeInTheDocument();
    expect(screen.getByText('1.250')).toBeInTheDocument();
    expect(screen.getAllByText('—').length).toBeGreaterThan(0);
    expect(screen.getByText(REPORTS_VI.exceptionTypes.ODOMETER_ANOMALY)).toBeInTheDocument();
  });

  it('người không có report.export không thấy nút xuất', async () => {
    show(['report.read']);
    await screen.findByText('01/12/2026');

    expect(screen.queryByRole('button', { name: REPORTS_VI.export })).toBeNull();
  });

  it('người có report.export thấy nút xuất', async () => {
    show(['report.read', 'report.export']);

    expect(await screen.findByRole('button', { name: REPORTS_VI.export })).toBeInTheDocument();
  });

  it('đổi khoảng ngày gọi lại API với tham số mới', async () => {
    show(['report.read']);
    await screen.findByText('01/12/2026');

    fireEvent.change(screen.getByLabelText(REPORTS_VI.from), { target: { value: '2026-11-01' } });

    await waitFor(() => {
      expect(queryOf('/api/v1/reports/operations')).toMatchObject({
        from: '2026-11-01',
        groupBy: 'DAY',
      });
    });
    expect(queryOf('/api/v1/reports/kpis')).toMatchObject({ from: '2026-11-01' });
  });
});
