import { type components, unwrapResponse } from '@tms/api-client';
import { api } from '../../lib/api';

export type GroupBy = 'DAY' | 'VEHICLE' | 'DRIVER' | 'CUSTOMER';
export type OperationsRow = components['schemas']['OperationsRow'];
export type ShiftHoursReport = components['schemas']['ShiftHoursReport'];
export type DriverShiftHours = components['schemas']['DriverShiftHours'];
export type ShiftLine = components['schemas']['ShiftLine'];
export type KpiReport = components['schemas']['KpiReport'];

export interface ReportFilter {
  readonly from: string;
  readonly to: string;
  readonly groupBy: GroupBy;
}

/** Ô ngày để trống thì không gửi: máy chủ lấy từ đầu tháng tới hôm nay. */
export function periodQuery({ from, to }: ReportFilter): { from?: string; to?: string } {
  return { ...(from ? { from } : {}), ...(to ? { to } : {}) };
}

export async function fetchOperations(filter: ReportFilter) {
  return unwrapResponse(
    await api.GET('/api/v1/reports/operations', {
      params: { query: { ...periodQuery(filter), groupBy: filter.groupBy } },
    }),
  );
}

export async function fetchKpis(filter: ReportFilter) {
  return unwrapResponse(
    await api.GET('/api/v1/reports/kpis', { params: { query: periodQuery(filter) } }),
  );
}

export async function fetchShiftHours(filter: Pick<ReportFilter, 'from' | 'to'>) {
  return unwrapResponse(
    await api.GET('/api/v1/reports/shift-hours', {
      params: { query: periodQuery({ ...filter, groupBy: 'DAY' }) },
    }),
  );
}
