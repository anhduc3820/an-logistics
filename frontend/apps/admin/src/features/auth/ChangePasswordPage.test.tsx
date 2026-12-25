import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { App } from '../../App';
import { queryClient } from '../../lib/api';
import { router } from '../../router';
import { AUTH_VI } from './vi';

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
const lost = () => Promise.reject(new TypeError('Failed to fetch'));
const gateway = () => Promise.resolve(new Response('gateway', { status: 504 }));

describe('Đổi mật khẩu mà không rõ kết quả (PLT-01, EP-008-R08)', () => {
  let mustChangePassword: boolean;
  let changedOnServer: boolean;
  let answer: () => Promise<Response>;

  beforeEach(() => {
    queryClient.clear();
    mustChangePassword = true;
    changedOnServer = false;
    vi.spyOn(globalThis, 'fetch').mockImplementation((input) => {
      const { pathname } = new URL((input as Request).url);
      if (pathname === '/api/v1/me/password') {
        if (changedOnServer) mustChangePassword = false;
        return answer();
      }
      return Promise.resolve(
        json(
          pathname === '/api/v1/me'
            ? { fullName: 'Điều phối', permissions: [], mustChangePassword }
            : { items: [] },
        ),
      );
    });
  });
  afterEach(() => {
    cleanup();
    vi.restoreAllMocks();
  });

  const submit = async () => {
    render(<App />);
    await router.navigate({ to: '/change-password' });
    fireEvent.change(await screen.findByLabelText(AUTH_VI.currentPasswordLabel), {
      target: { value: 'tam-thoi-1' },
    });
    for (const label of [AUTH_VI.newPasswordLabel, AUTH_VI.confirmPasswordLabel]) {
      fireEvent.change(screen.getByLabelText(label), { target: { value: 'Moi!2026#a' } });
    }
    fireEvent.click(screen.getByRole('button', { name: AUTH_VI.savePasswordButton }));
  };

  it.each([
    ['mất kết nối', lost],
    ['lỗi 504', gateway],
  ])('%s sau khi máy chủ đã đổi: hỏi lại /me và đi tiếp', async (_, failure) => {
    answer = failure;
    changedOnServer = true;
    await submit();
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/');
    });
  });

  it.each([
    ['mất kết nối', lost],
    ['lỗi 504', gateway],
  ])('%s mà cờ còn bật: báo chưa rõ kết quả, ở lại trang', async (_, failure) => {
    answer = failure;
    await submit();
    expect(await screen.findByText(AUTH_VI.passwordChangeUnclear)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/change-password');
  });

  it('tự đổi: cờ vốn đã tắt nên không được coi là đã đổi', async () => {
    mustChangePassword = false;
    answer = lost;
    await submit();
    expect(await screen.findByText(AUTH_VI.passwordChangeUnclear)).toBeInTheDocument();
    expect(router.state.location.pathname).toBe('/change-password');
  });

  it('máy chủ từ chối: báo đúng lý do, không báo chưa rõ', async () => {
    answer = () =>
      Promise.resolve(
        json(
          {
            status: 422,
            code: 'VALIDATION_FAILED',
            errors: [
              {
                field: 'currentPassword',
                code: 'INVALID_CURRENT_PASSWORD',
                message: 'Mật khẩu hiện tại không đúng',
              },
            ],
          },
          422,
        ),
      );
    await submit();
    expect(await screen.findByText('Mật khẩu hiện tại không đúng')).toBeInTheDocument();
    expect(screen.queryByText(AUTH_VI.passwordChangeUnclear)).not.toBeInTheDocument();
  });
});
