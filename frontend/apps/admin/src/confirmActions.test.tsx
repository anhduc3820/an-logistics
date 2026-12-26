import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { PermissionsProvider } from '@tms/ui';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { PaperworkPage } from './features/documents/PaperworkPage';
import { PAPERWORK_VI } from './features/documents/vi';
import { DeviceMappingsPage } from './features/fleet/DeviceMappingsPage';
import { FLEET_VI } from './features/fleet/vi';
import { RecurringOrdersPage } from './features/recurring-orders/RecurringOrdersPage';
import { RECURRING_VI } from './features/recurring-orders/vi';
import { LIB_VI } from './lib/vi';

const { get, write } = vi.hoisted(() => ({ get: vi.fn(), write: vi.fn() }));
vi.mock('./lib/api', () => ({ api: { GET: get, POST: write, PUT: write } }));
vi.mock('@tanstack/react-router', () => ({
  Link: ({ children }: { readonly children: ReactNode }) => <a href="#x">{children}</a>,
  useNavigate: () => vi.fn(),
}));

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) });
const paper = (id: string, status: string) => ({
  orderId: id,
  orderCode: id,
  status,
  returnRequired: true,
  version: 0,
});
const DATA: Record<string, unknown> = {
  '/api/v1/recurring-orders': [{ id: 'm1', name: 'Mẫu', status: 'ACTIVE', version: 0 }],
  '/api/v1/paperwork': {
    total: 2,
    items: [paper('DH-1', 'NOT_COLLECTED'), paper('DH-2', 'RECEIVED_BY_OFFICE')],
  },
  '/api/v1/tracking/device-mappings': [{ deviceId: 'GPS-1', vehicleId: 'v1', plate: '51C-1' }],
};

/** Đ-77: thao tác không lùi lại được chỉ chạy sau khi người dùng xác nhận. */
describe('hỏi lại trước thao tác không lùi được', () => {
  it.each([
    ['lưu trữ đơn định kỳ', <RecurringOrdersPage key="r" />, RECURRING_VI.archive],
    ['văn phòng nhận chứng từ', <PaperworkPage key="p" />, PAPERWORK_VI.receive],
    ['trả chứng từ cho khách', <PaperworkPage key="t" />, PAPERWORK_VI.returnToCustomer],
    ['gỡ thiết bị hành trình', <DeviceMappingsPage key="d" />, FLEET_VI.devices.unlink],
  ])('%s', async (_, page, action) => {
    get.mockImplementation((path: string) => Promise.resolve(ok(DATA[path] ?? { items: [] })));
    write.mockResolvedValue(ok({}));
    render(
      <QueryClientProvider client={new QueryClient()}>
        <PermissionsProvider permissions={['order.write', 'paperwork.office', 'fleet.write']}>
          {page}
        </PermissionsProvider>
      </QueryClientProvider>,
    );
    fireEvent.click(await screen.findByRole('button', { name: action }));
    const confirm = await screen.findByRole('button', { name: LIB_VI.confirm });
    expect(write).not.toHaveBeenCalled();
    fireEvent.click(confirm);
    await waitFor(() => {
      expect(write).toHaveBeenCalledTimes(1);
    });
  });
});
