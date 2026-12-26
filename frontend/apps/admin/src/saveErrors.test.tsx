import { onlineManager } from '@tanstack/react-query';
import { ApiError } from '@tms/api-client';
import {
  cleanup,
  configure,
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { AUTH_VI } from './features/auth/vi';
import { DISPATCH_VI } from './features/dispatch/vi';
import { MASTERDATA_VI } from './features/masterdata/vi';
import { PLATFORM_VI } from './features/platform/vi';
import { LAYOUT_VI } from './layout/vi';
import { queryClient } from './lib/api';
import { SaveErrorAlert } from './lib/SaveErrorAlert';
import { UserMessageError } from './lib/UserMessageError';
import { LIB_VI } from './lib/vi';
import { router } from './router';

const PERMISSIONS = [
  'masterdata.read',
  'masterdata.write',
  'carrier.write',
  'user.manage',
  'trip.read',
  'workitem.handle',
];
const BODIES: Record<string, unknown> = {
  '/api/v1/me': { fullName: 'Người thử', permissions: PERMISSIONS, mustChangePassword: false },
  '/api/v1/carriers': [{ id: 'c1', code: 'NX1', name: 'Nhà xe Một', version: 0 }],
  '/api/v1/carriers/c1': { id: 'c1', vehicles: [], drivers: [] },
  '/api/v1/roles': [{ id: 'r1', code: 'KHO', name: 'Thủ kho', isSystem: false, permissions: [] }],
  '/api/v1/work-items': { items: [{ id: 'w1', title: 'Việc thử', status: 'OPEN', version: 0 }] },
};
const writes: string[] = [];

// Lần vẽ đầu của cả ứng dụng mất dưới 1 giây khi máy rảnh, đo được 5,6 giây khi máy bận
configure({ asyncUtilTimeout: 20_000 });
vi.setConfig({ testTimeout: 60_000 });

/** Đọc được, còn mọi yêu cầu ghi thì mất kết nối. */
beforeEach(() => {
  queryClient.clear();
  writes.length = 0;
  vi.stubGlobal(
    'EventSource',
    class {
      addEventListener() {}
      removeEventListener() {}
      close() {}
    },
  );
  vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
    const request = input as Request;
    const path = new URL(request.url).pathname;
    if (request.method !== 'GET') {
      writes.push(path);
      return Promise.reject(new TypeError('Failed to fetch'));
    }
    return Promise.resolve(
      new Response(JSON.stringify(BODIES[path] ?? []), {
        headers: { 'Content-Type': 'application/json' },
      }),
    );
  });
});

afterEach(() => {
  cleanup();
  onlineManager.setOnline(true);
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

const open = async (path: string) => {
  render(<App />);
  await router.navigate({ to: path });
};
const click = async (name: string) => {
  fireEvent.click(await screen.findByRole('button', { name }));
};

describe('SaveErrorAlert (Đ-76)', () => {
  it('chưa có lỗi thì không hiện gì', () => {
    const { container } = render(<SaveErrorAlert error={null} />);
    expect(container).toBeEmptyDOMElement();
  });

  it('mất kết nối: không hiện câu tiếng Anh của trình duyệt', () => {
    render(<SaveErrorAlert error={new TypeError('Failed to fetch')} />);
    expect(screen.getByRole('alert')).toHaveTextContent(LIB_VI.saveFailedNetwork);
    expect(screen.queryByText(/Failed to fetch/)).toBeNull();
  });

  it('lỗi máy chủ và lỗi tự ném giữ câu riêng', () => {
    render(<SaveErrorAlert error={new ApiError({ status: 409, code: 'DUPLICATE' })} />);
    render(<SaveErrorAlert error={new UserMessageError('Tải ảnh không được')} />);
    expect(screen.getByText('Dữ liệu bị trùng với bản ghi đã có.')).toBeInTheDocument();
    expect(screen.getByText('Tải ảnh không được')).toBeInTheDocument();
  });
});

describe('lưu lúc mất mạng (Đ-76)', () => {
  it.each([true, false])(
    'thêm xe của nhà xe: báo lỗi, không quay mãi (trình duyệt báo có mạng: %s)',
    async (online) => {
      await open('/carriers');
      await click(MASTERDATA_VI.carriers.vehiclesAndDrivers);
      const plate = await screen.findByPlaceholderText(MASTERDATA_VI.carriers.plate);
      onlineManager.setOnline(online);
      fireEvent.change(plate, { target: { value: '51C-123.45' } });
      await click(MASTERDATA_VI.carriers.addVehicle);
      expect(await screen.findByText(LIB_VI.saveFailedNetwork)).toBeInTheDocument();
      expect(writes).toEqual(['/api/v1/carriers/c1/vehicles']);
      // Có mạng lại thì không tự gửi lần nữa
      onlineManager.setOnline(true);
      await new Promise((resolve) => setTimeout(resolve, 50));
      expect(writes).toHaveLength(1);
    },
  );

  it('lưu trữ vai trò: báo lỗi', async () => {
    await open('/roles');
    fireEvent.click(await screen.findByText(/Thủ kho/));
    await click(PLATFORM_VI.roles.archiveRole);
    expect(await screen.findByText(LIB_VI.saveFailedNetwork)).toBeInTheDocument();
  });

  it('đóng việc cần xử lý khi mất mạng: lỗi nằm trong hộp thoại', async () => {
    await open('/dispatch');
    await click(DISPATCH_VI.closeItem);
    const dialog = await screen.findByRole('dialog');
    onlineManager.setOnline(false);
    fireEvent.change(within(dialog).getByLabelText(DISPATCH_VI.resolution), {
      target: { value: 'đã gọi' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: DISPATCH_VI.confirm }));
    expect(await within(dialog).findByText(LIB_VI.saveFailedNetwork)).toBeInTheDocument();
  });

  it('đăng xuất không tới được máy chủ: ở lại và báo, không giả như đã thoát', async () => {
    await open('/carriers');
    fireEvent.click(await screen.findByRole('button', { name: /Người thử/ }));
    fireEvent.click(await screen.findByText(LAYOUT_VI.logout));
    expect(await screen.findByText(LAYOUT_VI.logoutFailed)).toBeInTheDocument();
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/carriers');
    });
    expect(screen.queryByRole('button', { name: AUTH_VI.loginButton })).toBeNull();
  });
});
