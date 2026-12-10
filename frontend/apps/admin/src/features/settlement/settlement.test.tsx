import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { PermissionsProvider } from '@tms/ui';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();

vi.mock('../../lib/api', () => ({
  api: { GET: (...args: unknown[]) => get(...args) as unknown, POST: vi.fn() },
}));

import { PeriodDrawer } from './PeriodDrawer';
import { SETTLEMENT_VI } from './vi';

afterEach(() => {
  cleanup();
  get.mockReset();
});

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) });

function open(status: 'OPEN' | 'CLOSED', permissions: string[]) {
  get.mockImplementation((path: string) =>
    Promise.resolve(
      ok(
        path === '/api/v1/settlement/periods/{id}/lines'
          ? {
              period: {
                id: 'p1',
                customerName: 'Khách A',
                periodStart: '2026-11-01',
                periodEnd: '2026-11-30',
                status,
                currentVersion: status === 'CLOSED' ? 1 : 0,
                version: 1,
              },
              lines: [{ id: 'l1', flags: ['edited', 'late_entry'], data: { orderCode: 'DH-1' } }],
            }
          : [],
      ),
    ),
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <PermissionsProvider permissions={permissions}>
        <PeriodDrawer periodId="p1" onClose={vi.fn()} />
      </PermissionsProvider>
    </QueryClientProvider>,
  );
}

const button = (name: string) => screen.queryByRole('button', { name });

describe('bảng kê theo kỳ (RPT-01, RPT-02)', () => {
  it('hiện cờ đã sửa và vào kỳ muộn trên dòng (BR-22, BR-23)', async () => {
    open('OPEN', ['statement.read']);
    await screen.findByText('DH-1');
    expect(screen.getByText('Đã sửa số liệu')).toBeTruthy();
    expect(screen.getByText('Vào kỳ muộn')).toBeTruthy();
    expect(button(SETTLEMENT_VI.close)).toBeNull();
    expect(button(SETTLEMENT_VI.export)).toBeNull();
  });

  it('BR24_closeButtonOnlyForOpenPeriodWithPermission', async () => {
    open('OPEN', ['statement.read', 'period.close', 'period.reopen.request']);
    await screen.findByText('DH-1');
    expect(button(SETTLEMENT_VI.close)).not.toBeNull();
    expect(button(SETTLEMENT_VI.requestReopen)).toBeNull();
  });

  it('BR25_reopenNeedsReason', async () => {
    open('CLOSED', ['statement.read', 'period.close', 'period.reopen.request']);
    await screen.findByText('DH-1');
    expect(button(SETTLEMENT_VI.close)).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: SETTLEMENT_VI.requestReopen }));
    const confirm = await screen.findByRole('button', { name: SETTLEMENT_VI.confirm });
    expect(confirm).toHaveProperty('disabled', true);
  });
});
