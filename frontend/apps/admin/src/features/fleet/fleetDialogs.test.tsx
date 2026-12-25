import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { PermissionsProvider } from '@tms/ui';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { App } from 'antd';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ROW_ACTIONS_VI } from '../../lib/vi';
import { DriversPage } from './DriversPage';
import { VehiclesPage } from './VehiclesPage';
import { FLEET_VI } from './vi';

const { get, post, put } = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), put: vi.fn() }));
vi.mock('../../lib/api', () => ({ api: { GET: get, POST: post, PUT: put } }));
vi.mock('@tanstack/react-router', () => ({ useNavigate: () => vi.fn() }));

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

const driver = {
  id: 'd1',
  userId: 'u1',
  employeeCode: 'TX-1',
  fullName: 'Tài xế Thử',
  status: 'ACTIVE',
  version: 3,
};
const vehicle = {
  id: 'v1',
  plate: '51C-1',
  vehicleTypeId: 'vt1',
  ownership: 'OWNED',
  availability: 'AVAILABLE',
  branchId: 'b1',
  version: 2,
};
const responses: Record<string, unknown> = {
  '/api/v1/drivers': { items: [driver], total: 1 },
  '/api/v1/vehicles': { items: [vehicle], total: 1 },
  '/api/v1/users': { items: [{ id: 'u2', fullName: 'Người Mới', roles: ['DRIVER'] }] },
  '/api/v1/vehicle-types': [{ id: 'vt1', code: 'T8', name: 'Tải 8 tấn' }],
  '/api/v1/compliance-document-types': [
    { id: 't1', code: 'INSPECTION', name: 'Đăng kiểm', ownerType: 'VEHICLE' },
  ],
  '/api/v1/vehicles/{id}/documents': [
    { id: 'x1', docType: 'INSPECTION', docNo: 'DK-9', expiresOn: '2020-01-01' },
  ],
  '/api/v1/drivers/{id}/documents': [
    { id: 'x2', docType: 'DRIVER_LICENSE', licenseClasses: ['C'], expiresOn: '2099-01-01' },
  ],
  '/api/v1/drivers/{id}/leaves': [{ id: 'l1', note: 'Nghỉ phép', fromDate: '2026-12-01' }],
};

async function open(page: ReactNode, rowText: string) {
  const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) });
  get.mockImplementation((path: string) => Promise.resolve(ok(responses[path] ?? [])));
  post.mockResolvedValue(ok({}));
  put.mockResolvedValue(ok({}));
  render(
    <QueryClientProvider client={new QueryClient()}>
      <PermissionsProvider permissions={['fleet.read', 'fleet.write', 'fleet.status']}>
        <App>{page}</App>
      </PermissionsProvider>
    </QueryClientProvider>,
  );
  await screen.findByText(rowText);
}

async function more(label: string) {
  fireEvent.click(screen.getByRole('button', { name: ROW_ACTIONS_VI.more }));
  fireEvent.click(await screen.findByText(label));
}

const dialog = () => screen.findByRole('dialog');
const click = (scope: HTMLElement, name: string) => {
  fireEvent.click(within(scope).getByRole('button', { name }));
};
const lastCall = async (mock: typeof post) => {
  await waitFor(() => {
    expect(mock).toHaveBeenCalledTimes(1);
  });
  return mock.mock.calls[0] as [string, { params?: unknown; body: unknown }];
};

/** TC-605-U1: viết và chạy trên hai trang trước khi tách hộp thoại; sau khi tách không đổi. */
describe('trang tài xế (MDM-03)', () => {
  const page = <DriversPage page={0} />;

  it('tạo: thiếu tài khoản thì báo lỗi, không gửi', async () => {
    await open(page, 'TX-1');
    fireEvent.click(screen.getByRole('button', { name: FLEET_VI.common.create }));
    click(await dialog(), FLEET_VI.common.create);
    expect(await screen.findByText(FLEET_VI.drivers.userIdRequired)).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });

  it('sửa: gửi đủ trường và phiên bản; lưu trữ tài xế thì nhắc về chuyến còn mở (BR-08)', async () => {
    await open(page, 'TX-1');
    fireEvent.click(screen.getByRole('button', { name: FLEET_VI.common.edit }));
    const form = await dialog();
    fireEvent.change(within(form).getByDisplayValue('TX-1'), { target: { value: 'TX-2' } });
    fireEvent.click(within(form).getByRole('switch'));
    click(form, FLEET_VI.common.save);
    const [path, request] = await lastCall(put);
    expect(path).toBe('/api/v1/drivers/{id}');
    expect(request).toEqual({
      params: { path: { id: 'd1' } },
      body: { employeeCode: 'TX-2', status: 'ACTIVE', archived: true, version: 3 },
    });
    expect(await screen.findByText(FLEET_VI.drivers.openTripsWarning)).toBeInTheDocument();
  });

  it('sửa rồi bỏ: mở lại thấy giá trị đã lưu, không thấy chữ gõ dở', async () => {
    await open(page, 'TX-1');
    fireEvent.click(screen.getByRole('button', { name: FLEET_VI.common.edit }));
    const form = await dialog();
    fireEvent.change(within(form).getByDisplayValue('TX-1'), { target: { value: 'gõ dở' } });
    click(form, FLEET_VI.common.cancel);
    fireEvent.click(screen.getByRole('button', { name: FLEET_VI.common.edit }));
    expect(await screen.findByDisplayValue('TX-1')).toBeInTheDocument();
    expect(screen.queryByDisplayValue('gõ dở')).toBeNull();
  });

  it('giấy tờ: hiện GPLX và thêm được', async () => {
    await open(page, 'TX-1');
    await more(FLEET_VI.drivers.documents);
    expect(await screen.findByText(FLEET_VI.drivers.driverLicenseLabel)).toBeInTheDocument();
    click(await dialog(), FLEET_VI.vehicles.addDocument);
    const [path, request] = await lastCall(post);
    expect(path).toBe('/api/v1/drivers/{id}/documents');
    expect(request).toEqual({
      params: { path: { id: 'd1' } },
      body: {
        docType: 'DRIVER_LICENSE',
        expiresOn: '2030-01-01',
        licenseScheme: 'LAW_2024',
        licenseClasses: ['C1'],
      },
    });
  });

  it('ngày nghỉ: hiện danh sách và thêm được', async () => {
    await open(page, 'TX-1');
    await more(FLEET_VI.drivers.leaves);
    expect(await screen.findByText('Nghỉ phép')).toBeInTheDocument();
    click(await dialog(), FLEET_VI.common.create);
    const [path, request] = await lastCall(post);
    expect(path).toBe('/api/v1/drivers/{id}/leaves');
    expect(request.body).toEqual({ fromDate: '2026-07-01', toDate: '2026-07-02' });
  });
});

describe('trang xe (MDM-02)', () => {
  const page = <VehiclesPage page={0} />;

  it('tạo: thiếu biển số và loại xe thì báo lỗi, không gửi', async () => {
    await open(page, '51C-1');
    fireEvent.click(screen.getByRole('button', { name: FLEET_VI.common.create }));
    click(await dialog(), FLEET_VI.common.create);
    expect(await screen.findByText(FLEET_VI.vehicles.plateRequired)).toBeInTheDocument();
    expect(screen.getByText(FLEET_VI.vehicles.vehicleTypeRequired)).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });

  it('sửa: giữ chi nhánh mà biểu mẫu không có', async () => {
    await open(page, '51C-1');
    fireEvent.click(screen.getByRole('button', { name: FLEET_VI.common.edit }));
    const form = await dialog();
    fireEvent.change(within(form).getByDisplayValue('51C-1'), { target: { value: '51C-2' } });
    click(form, FLEET_VI.common.save);
    const [path, request] = await lastCall(put);
    expect(path).toBe('/api/v1/vehicles/{id}');
    expect(request.body).toEqual({
      plate: '51C-2',
      vehicleTypeId: 'vt1',
      ownership: 'OWNED',
      branchId: 'b1',
      archived: false,
      version: 2,
    });
  });

  it('đổi tình trạng: gửi ghi chú và phiên bản', async () => {
    await open(page, '51C-1');
    await more(FLEET_VI.vehicles.changeAvailability);
    const form = await dialog();
    fireEvent.change(within(form).getByRole('textbox'), { target: { value: 'Thay lốp' } });
    click(form, FLEET_VI.common.save);
    const [path, request] = await lastCall(post);
    expect(path).toBe('/api/v1/vehicles/{id}/availability');
    expect(request.body).toEqual({ availability: 'AVAILABLE', note: 'Thay lốp', version: 2 });
  });

  it('giấy tờ: hiện tên loại, báo hết hạn, thêm được', async () => {
    await open(page, '51C-1');
    await more(FLEET_VI.vehicles.documents);
    const drawer = await dialog();
    expect(await within(drawer).findByText('DK-9')).toBeInTheDocument();
    expect(within(drawer).getByText(FLEET_VI.vehicles.expiryExpired)).toBeInTheDocument();
    fireEvent.change(within(drawer).getByPlaceholderText(FLEET_VI.vehicles.docNo), {
      target: { value: 'DK-10' },
    });
    click(drawer, FLEET_VI.common.create);
    const [path, request] = await lastCall(post);
    expect(path).toBe('/api/v1/vehicles/{id}/documents');
    expect(request.body).toEqual({ docType: 'INSPECTION', docNo: 'DK-10' });
  });

  it('loại giấy tờ: hiện danh mục', async () => {
    await open(page, '51C-1');
    fireEvent.click(screen.getByRole('button', { name: FLEET_VI.vehicles.docTypesButton }));
    const drawer = await dialog();
    expect(await within(drawer).findByText('Đăng kiểm')).toBeInTheDocument();
    expect(within(drawer).getByText(FLEET_VI.ownerVehicle)).toBeInTheDocument();
  });
});
