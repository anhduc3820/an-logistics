import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { PermissionsProvider } from '@tms/ui';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();
const post = vi.fn();

vi.mock('../../lib/api', () => ({
  api: {
    GET: (...args: unknown[]) => get(...args) as unknown,
    POST: (...args: unknown[]) => post(...args) as unknown,
  },
}));

import { ChangeList } from './ChangeList';
import { DiscrepanciesPanel } from './DiscrepanciesPanel';
import { PeriodDrawer } from './PeriodDrawer';
import { LinesTable } from './LinesTable';
import { SETTLEMENT_VI } from './vi';

afterEach(() => {
  cleanup();
  get.mockReset();
  post.mockReset();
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

describe('sai lệch sau khi chốt kỳ (TC-402-U1, BR-24, Đ-68)', () => {
  const discrepancy = {
    id: 'd1',
    periodId: 'p1',
    customerName: 'Khách A',
    periodStart: '2026-11-01',
    periodEnd: '2026-11-30',
    orderCode: 'DH-1',
    changes: [
      { field: 'totalKm', before: '100', after: '1250.5' },
      { field: 'recipientName', before: null, after: null },
    ],
    detectedAt: '2026-12-02T03:00:00Z',
    status: 'OPEN',
    version: 3,
  };

  function show(items: unknown[], permissions = ['statement.read', 'statement.manage']) {
    get.mockResolvedValue(ok({ items, page: 0, size: 50, total: items.length }));
    render(
      <QueryClientProvider client={new QueryClient()}>
        <PermissionsProvider permissions={permissions}>
          <DiscrepanciesPanel onOpen={vi.fn()} />
        </PermissionsProvider>
      </QueryClientProvider>,
    );
  }

  it('hiện trường đã đổi bằng tiếng Việt, tên người nhận chỉ báo có đổi', async () => {
    show([discrepancy]);
    await screen.findByText('DH-1');
    expect(screen.getByText(/Km chuyến/).textContent).toBe('Km chuyến (chung): 100 → 1.250,5');
    expect(screen.getByText(/Người nhận/).textContent).toBe('Người nhận: đã thay đổi');
  });

  it('nói rõ khi không có sai lệch', async () => {
    show([]);
    expect(await screen.findByText(SETTLEMENT_VI.noDiscrepancy)).toBeTruthy();
  });

  it('BR24_ignoreNeedsANoteAndSendsTheSeenVersion', async () => {
    post.mockResolvedValue(ok({ ...discrepancy, status: 'IGNORED' }));
    show([discrepancy]);
    const ignore = await screen.findByRole('button', { name: SETTLEMENT_VI.ignore });
    expect(ignore).toHaveProperty('disabled', true);
    fireEvent.change(screen.getByLabelText(SETTLEMENT_VI.ignoreNote), {
      target: { value: ' Khách đã đồng ý ' },
    });
    fireEvent.click(ignore);
    await waitFor(() => {
      expect(post).toHaveBeenCalledWith('/api/v1/settlement/discrepancies/{id}/ignore', {
        params: { path: { id: 'd1' } },
        body: { version: 3, note: 'Khách đã đồng ý' },
      });
    });
  });

  it('không có quyền thì không bỏ qua được', async () => {
    show([discrepancy], ['statement.read']);
    await screen.findByText('DH-1');
    expect(button(SETTLEMENT_VI.ignore)).toBeNull();
  });

  it('điểm dừng, cờ và trạng thái đọc được', () => {
    render(
      <ChangeList
        changes={[
          {
            field: 'stops',
            before:
              '1 điểm (Kho A:arrived=2026-11-10T01:00:00Z,workStarted=null,done=null,departed=null,wait=null,handle=null,by=WAREHOUSE,trip=null,result=DONE_WITH_ISSUES,palletsOut=7,palletsBack=5,proofs=2)',
            after: '0 điểm ()',
          },
          { field: 'flags', before: '', after: 'edited' },
        ]}
      />,
    );
    expect(screen.getByText(/Điểm dừng/).textContent).toBe(
      'Điểm dừng: 1 điểm (Kho A: đến 10/11/2026 08:00, bắt đầu làm hàng —, xong —, rời —, chờ (phút) —, bốc dỡ (phút) —, người bốc dỡ Kho, chuyến —, kết quả Xong có ngoại lệ, pallet giao 7, vỏ thu về 5, bằng chứng 2) → 0 điểm ()',
    );
    expect(screen.getByText(/^Cờ/).textContent).toBe('Cờ: — → Đã sửa số liệu');
  });

  it('thể tích giữ ba số lẻ, cờ dữ kiện và lý do huỷ có nhãn (EP-013-R02, R03)', async () => {
    get.mockResolvedValue(
      ok([
        { code: 'NO_VEHICLE', label: 'Không có xe đáp ứng', archivedAt: '2026-12-01T00:00:00Z' },
      ]),
    );
    render(
      <QueryClientProvider client={new QueryClient()}>
        <ChangeList
          changes={[
            { field: 'volumeM3', before: '1.231', after: '1.234' },
            { field: 'factFlags', before: '', after: 'edited,odometer_from_device' },
            { field: 'cancelReasonCode', after: 'NO_VEHICLE' },
          ]}
        />
      </QueryClientProvider>,
    );
    expect(screen.getByText(/Thể tích/).textContent).toBe('Thể tích (m³): 1,231 → 1,234');
    expect(screen.getByText(/Cờ dữ kiện/).textContent).toBe(
      'Cờ dữ kiện: — → Đã sửa số liệu, Km theo thiết bị',
    );
    // lý do đã lưu trữ vẫn phải đọc được
    expect(await screen.findByText(/Lý do huỷ: — → Không có xe đáp ứng/)).toBeTruthy();
  });
});

describe('dòng bảng kê (EP-015)', () => {
  it('TC-412-U1 nói rõ mấy đơn đi chung chuyến; TC-116-U2 báo thiếu người bốc xếp', () => {
    render(
      <LinesTable
        loading={false}
        lines={[
          {
            id: 'l1',
            flags: [],
            data: {
              orderCode: 'DH-1',
              totalKm: 120,
              factFlags: ['handled_by_missing', 'odometer_from_device'],
              trips: [{ tripId: 't1', orderCount: 2 }, { tripId: 't2' }],
            },
          },
        ]}
      />,
    );

    expect(screen.getAllByText(SETTLEMENT_VI.ordersOnTrip).length).toBeGreaterThan(0);
    expect(screen.getByText('2; ?')).toBeTruthy();
    expect(screen.getByText('Không ghi nhận người bốc xếp')).toBeTruthy();
    expect(screen.queryByText('Km theo thiết bị')).toBeNull();
  });
});
