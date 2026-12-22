import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { App } from './App';
import { AUTH_VI } from './features/auth/vi';
import { LAYOUT_VI } from './layout/vi';
import { queryClient } from './lib/api';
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
});
