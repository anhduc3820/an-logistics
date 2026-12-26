import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { type ReactNode, Suspense } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { AUTH_VI } from './features/auth/vi';
import { DISPATCH_VI } from './features/dispatch/vi';
import { MAP_VI } from './features/map/vi';
import { LAYOUT_VI } from './layout/vi';
import { queryClient } from './lib/api';
import { lazyPage } from './lib/lazyPage';
import { LIB_VI } from './lib/vi';
import { router } from './router';

const ALL = ['masterdata.read', 'fleet.read', 'user.manage', 'audit.read', 'trip.read'];

type Reply = 'down' | { readonly status?: number; readonly body: unknown };

/** Máy chủ giả: `reply` quyết định theo đường dẫn, `down` là mất kết nối (fetch ném lỗi như trình duyệt). */
function server(reply: (path: string) => Reply) {
  vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
    const answer = reply(new URL((input as Request).url).pathname);
    if (answer === 'down') {
      return Promise.reject(new TypeError('Failed to fetch'));
    }
    return Promise.resolve(
      new Response(JSON.stringify(answer.body), {
        status: answer.status ?? 200,
        headers: { 'Content-Type': 'application/json' },
      }),
    );
  });
}

const me = (permissions: readonly string[] = ALL) => ({
  body: { fullName: 'Người thử', permissions, mustChangePassword: false },
});

const retries = queryClient.getDefaultOptions();

beforeEach(() => {
  queryClient.clear();
  // Bỏ lần thử lại tự động để test không chờ
  queryClient.setDefaultOptions({ queries: { ...retries.queries, retry: false } });
  vi.stubGlobal(
    'EventSource',
    class {
      addEventListener() {}
      removeEventListener() {}
      close() {}
    },
  );
});

afterEach(() => {
  cleanup();
  queryClient.setDefaultOptions(retries);
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe('BUG-004 tải danh sách hỏng thì báo lỗi, không hiện như chưa có dữ liệu', () => {
  it.each([
    '/vehicle-types',
    '/customers',
    '/contracts',
    '/locations',
    '/carriers',
    '/vehicles',
    '/drivers',
    '/users',
    '/roles',
    '/settings',
    '/reason-codes',
    '/audit-log',
    '/dispatch',
  ])('%s', async (to) => {
    server((path) => (path === '/api/v1/me' ? me() : 'down'));
    render(<App />);
    await act(() => router.navigate({ to }));
    expect(
      (await screen.findAllByText(LIB_VI.loadFailed, undefined, { timeout: 5000 })).length,
    ).toBeGreaterThan(0);
    expect(screen.getAllByText(LIB_VI.loadFailedNetwork).length).toBeGreaterThan(0);
  });

  it('bấm Thử lại khi máy chủ đã trả lời thì hiện dữ liệu và bỏ báo lỗi', async () => {
    let up = false;
    server((path) => {
      if (path === '/api/v1/me') return me();
      if (!up) return { status: 500, body: { status: 500, code: 'INTERNAL_ERROR' } };
      return { body: path === '/api/v1/vehicle-types' ? [{ id: 'v1', name: 'QA-TEST xe' }] : [] };
    });
    render(<App />);
    await act(() => router.navigate({ to: '/vehicle-types' }));
    const alert = await screen.findByRole('alert');
    up = true;
    fireEvent.click(within(alert).getByRole('button', { name: LIB_VI.retry }));
    expect(await screen.findByText('QA-TEST xe')).toBeInTheDocument();
    expect(screen.queryByText(LIB_VI.loadFailed)).not.toBeInTheDocument();
  });

  it('bảng điều phối hỏng thì các ô đếm hiện gạch, không hiện 0', async () => {
    server((path) => (path === '/api/v1/me' ? me() : 'down'));
    const { container } = render(<App />);
    await act(() => router.navigate({ to: '/dispatch' }));
    await screen.findAllByText(LIB_VI.loadFailed);
    const counts = [...container.querySelectorAll('.board-count strong')].map((e) => e.textContent);
    expect(counts).toEqual(['—', '—', '—', '—']);
    expect(screen.queryByText(DISPATCH_VI.noTrips)).not.toBeInTheDocument();
  });
});

describe('BUG-006 trang nhập đơn cần quyền sửa đơn', () => {
  it.each(['/orders/new', '/recurring-orders/new'])(
    '%s: người chỉ xem thấy báo thiếu quyền',
    async (to) => {
      server((path) => (path === '/api/v1/me' ? me(['order.read']) : { body: [] }));
      render(<App />);
      await act(() => router.navigate({ to }));
      expect(await screen.findByText(LAYOUT_VI.forbidden)).toBeInTheDocument();
    },
  );
});

describe('BUG-013 máy chủ không trả lời lúc mở ứng dụng', () => {
  it('báo lỗi kèm nút thử lại thay vì quay mãi; có lại máy chủ thì vào được', async () => {
    let up = false;
    server((path) => (!up ? 'down' : path === '/api/v1/me' ? me([]) : { body: [] }));
    render(<App />);
    await act(() => router.navigate({ to: '/change-password' }));
    expect(await screen.findByText(LAYOUT_VI.sessionError.title)).toBeInTheDocument();
    up = true;
    fireEvent.click(screen.getByRole('button', { name: LAYOUT_VI.sessionError.retry }));
    expect(await screen.findByRole('menu')).toBeInTheDocument();
  });
});

describe('BUG-016 địa chỉ không tồn tại', () => {
  it('báo bằng tiếng Việt trong khung ứng dụng, có lối về trang chủ', async () => {
    server((path) => (path === '/api/v1/me' ? me([]) : { body: [] }));
    render(<App />);
    await act(() => router.navigate({ to: '/khong-co-trang-nay' as '/' }));
    expect(await screen.findByText(LAYOUT_VI.notFound)).toBeInTheDocument();
    expect(screen.getByRole('menu')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: LAYOUT_VI.backHome }));
    await waitFor(() => {
      expect(screen.queryByText(LAYOUT_VI.notFound)).not.toBeInTheDocument();
    });
  });
});

describe('BUG-003 đăng nhập', () => {
  async function submit(answer: Reply) {
    server((path) =>
      path === '/api/v1/auth/login' ? answer : { status: 401, body: { status: 401 } },
    );
    render(<App />);
    await act(() => router.navigate({ to: '/login', search: { reason: undefined } }));
    fireEvent.change(await screen.findByLabelText(AUTH_VI.phoneLabel), {
      target: { value: '0900000003' },
    });
    fireEvent.change(screen.getByLabelText(AUTH_VI.passwordLabel), { target: { value: 'x' } });
    fireEvent.click(screen.getByRole('button', { name: AUTH_VI.loginButton }));
  }

  it('sai mật khẩu thì nói sai thông tin, không nói phiên hết hạn', async () => {
    await submit({ status: 401, body: { status: 401, code: 'UNAUTHENTICATED' } });
    expect(await screen.findByText(AUTH_VI.wrongCredentials)).toBeInTheDocument();
    expect(screen.queryByText(/hết hạn/)).not.toBeInTheDocument();
  });

  it('mất kết nối thì báo không kết nối được', async () => {
    await submit('down');
    expect(await screen.findByText(LIB_VI.loadFailedNetwork)).toBeInTheDocument();
  });
});

describe('BUG-014 trang tải khi cần', () => {
  it('vẽ trang khi mã chưa về kịp thì React không báo lỗi use()', async () => {
    const logged = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const Page = lazyPage(() => Promise.resolve(({ name }: { name: string }) => <p>{name}</p>));
    const wrap = (children: ReactNode) => <Suspense fallback="chờ">{children}</Suspense>;
    const view = await act(() => Promise.resolve(render(wrap(<Page name="một" />))));
    expect(await screen.findByText('một')).toBeInTheDocument();
    act(() => {
      view.rerender(wrap(<Page name="hai" />));
    });
    expect(await screen.findByText('hai')).toBeInTheDocument();
    expect(logged).not.toHaveBeenCalled();
  });
});

it('BUG-015 lời báo thiếu nền bản đồ không lộ tên biến hay tài liệu nội bộ', () => {
  expect(MAP_VI.noBasemapNotice).not.toMatch(/PMTiles|VITE_|ADR/i);
});
