import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { unwrapResponse } from '@tms/api-client';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { AUTH_VI } from './features/auth/vi';
import { LAYOUT_VI } from './layout/vi';
import { api, queryClient } from './lib/api';
import { router } from './router';

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('admin App', () => {
  it('redirects unauthenticated users to the Vietnamese login screen', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(JSON.stringify({ status: 401, code: 'UNAUTHENTICATED' }), {
        status: 401,
        headers: { 'Content-Type': 'application/problem+json' },
      }),
    );

    render(<App />);
    expect(await screen.findByRole('button', { name: AUTH_VI.loginButton })).toBeInTheDocument();
  });

  it('PLT-04_rời trang bị cấm thì trang đó không được mount để gọi API (BUG-RBAC-01)', async () => {
    queryClient.clear();
    const called: string[] = [];
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const path = new URL((input as Request).url).pathname;
      called.push(path);
      const body = path === '/api/v1/me' ? { fullName: 'Giám đốc', permissions: [] } : [];
      return Promise.resolve(
        new Response(JSON.stringify(body), { headers: { 'Content-Type': 'application/json' } }),
      );
    });

    render(<App />);
    await router.navigate({ to: '/device-mappings' });
    expect(await screen.findByText(LAYOUT_VI.forbidden)).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: LAYOUT_VI.backHome }));
    await waitFor(() => {
      expect(screen.queryByText(LAYOUT_VI.forbidden)).not.toBeInTheDocument();
    });
    expect(called).not.toContain('/api/v1/tracking/device-mappings');
  });

  it('PLT-01_đăng nhập thì xoá cache của phiên trước còn trong tab', async () => {
    queryClient.clear();
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const { url, method } = input as Request;
      const path = new URL(url).pathname;
      const user = { fullName: 'Kế toán', permissions: [] };
      const loggedOut = path === '/api/v1/me' && method === 'GET';
      return Promise.resolve(
        new Response(JSON.stringify(loggedOut ? { status: 401 } : user), {
          status: loggedOut ? 401 : 200,
          headers: { 'Content-Type': 'application/json' },
        }),
      );
    });
    queryClient.setQueryData(['audit-log'], { items: ['của người trước'] });

    render(<App />);
    await router.navigate({ to: '/login', search: { reason: undefined } });
    fireEvent.change(await screen.findByLabelText(AUTH_VI.phoneLabel), {
      target: { value: '0900000003' },
    });
    fireEvent.change(screen.getByLabelText(AUTH_VI.passwordLabel), { target: { value: 'x' } });
    fireEvent.click(screen.getByRole('button', { name: AUTH_VI.loginButton }));

    await waitFor(() => {
      expect(queryClient.getQueryData(['audit-log'])).toBeUndefined();
    });
  });

  it('TC-501-U3 máy chủ đòi đổi mật khẩu: mở trang đổi; đổi xong mới mở luồng trực tiếp', async () => {
    queryClient.clear();
    const streams: string[] = [];
    vi.stubGlobal(
      'EventSource',
      class {
        constructor(url: string) {
          streams.push(url);
        }
        addEventListener() {}
        removeEventListener() {}
        close() {}
      },
    );
    let mustChangePassword = true;
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const { pathname } = new URL((input as Request).url);
      const answer = (body: unknown, status = 200) =>
        Promise.resolve(
          new Response(JSON.stringify(body), {
            status,
            headers: { 'Content-Type': 'application/json' },
          }),
        );
      if (pathname === '/api/v1/me') {
        return answer({ fullName: 'Điều phối', permissions: ['trip.read'], mustChangePassword });
      }
      return mustChangePassword
        ? answer({ status: 403, code: 'PASSWORD_CHANGE_REQUIRED' }, 403)
        : answer({ items: [] });
    });
    // Trang đang mở từ trước khi máy chủ bật quy tắc: bản `me` trong máy chưa có cờ
    queryClient.setQueryData(['me'], {
      fullName: 'Điều phối',
      permissions: [],
      mustChangePassword: false,
    });

    render(<App />);
    await router.navigate({ to: '/' });
    await queryClient
      .query({
        queryKey: ['thử'],
        queryFn: async () => unwrapResponse(await api.GET('/api/v1/trips')),
      })
      .catch(() => null);
    expect(await screen.findByLabelText(AUTH_VI.currentPasswordLabel)).toBeInTheDocument();
    expect(screen.getByText(/các thiết bị khác .* đăng xuất/i)).toBeInTheDocument();
    expect(streams).toEqual([]);

    mustChangePassword = false;
    await queryClient.invalidateQueries({ queryKey: ['me'] });
    await waitFor(() => {
      expect(streams).toHaveLength(1);
    });
    vi.unstubAllGlobals();
  });
});
