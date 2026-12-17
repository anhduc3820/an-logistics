import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();

vi.mock('../../lib/api', () => ({
  api: { GET: (...args: unknown[]) => get(...args) as unknown },
}));

import { durationText, ShiftHoursPage, shiftTypeText } from './ShiftHoursPage';

afterEach(() => {
  cleanup();
  get.mockReset();
});

describe('RPT-03 giờ ca theo tài xế', () => {
  it('RPT03_durationTextFormatsHoursAndMinutes', () => {
    expect(durationText(510)).toBe('8 giờ 30 phút');
    expect(durationText(0)).toBe('0 giờ 0 phút');
    expect(durationText(undefined)).toBe('—');
    expect(shiftTypeText('NIGHT')).toBe('Ca đêm');
    expect(shiftTypeText('DAY')).toBe('Ca ngày');
  });

  it('RPT03_showsDriverTotalsFromServer', async () => {
    get.mockResolvedValue({
      data: {
        from: '2026-12-01',
        to: '2026-12-31',
        drivers: [
          {
            driverUserId: 'u1',
            driverName: 'Nguyễn Văn An',
            shifts: 3,
            openShifts: 1,
            workedMinutes: 1230,
            overtimeMinutes: 90,
            lines: [],
          },
        ],
      },
      response: new Response(null, { status: 200 }),
    });
    render(
      <QueryClientProvider client={new QueryClient()}>
        <ShiftHoursPage />
      </QueryClientProvider>,
    );

    await waitFor(() => {
      expect(screen.getByText('Nguyễn Văn An')).toBeTruthy();
    });
    expect(screen.getByText('20 giờ 30 phút')).toBeTruthy();
    expect(screen.getByText('1 giờ 30 phút')).toBeTruthy();
    expect(get).toHaveBeenCalledWith('/api/v1/reports/shift-hours', { params: { query: {} } });
  });
});
