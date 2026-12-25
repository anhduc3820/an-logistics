import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi as vitest } from 'vitest';
import { vi } from '../vi.js';
import { ChangePasswordForm } from './ChangePasswordScreen.js';

const json = (body: unknown, status = 200) =>
  new Response(status === 204 ? null : JSON.stringify(body), { status });
const refused = (code: string) =>
  json(
    { status: 422, code: 'VALIDATION_FAILED', errors: [{ field: 'x', code, message: '' }] },
    422,
  );

describe('TC-201-U1 đổi mật khẩu trong ứng dụng tài xế (PLT-01, ENG-201)', () => {
  let answer: () => Promise<Response>;
  let stillForced: boolean;
  let bodies: unknown[];
  const onChanged = vitest.fn();
  const onSessionLost = vitest.fn();

  beforeEach(() => {
    answer = () => Promise.resolve(json(null, 204));
    stillForced = true;
    bodies = [];
    vitest.spyOn(globalThis, 'fetch').mockImplementation((input, init) => {
      const url = input instanceof Request ? input.url : String(input);
      if (url.endsWith('/me/password')) {
        bodies.push(JSON.parse(init?.body as string));
        return answer();
      }
      return Promise.resolve(json({ id: 'd', mustChangePassword: stillForced }));
    });
  });
  afterEach(() => {
    cleanup();
    vitest.restoreAllMocks();
    onChanged.mockReset();
    onSessionLost.mockReset();
  });

  const show = (forced: boolean, isOnline = true) => {
    render(
      <ChangePasswordForm
        forced={forced}
        isOnline={isOnline}
        onChanged={onChanged}
        onSessionLost={onSessionLost}
      />,
    );
  };
  const submit = (current: string, next: string, confirm = next) => {
    fireEvent.change(screen.getByLabelText(vi.password.current), { target: { value: current } });
    fireEvent.change(screen.getByLabelText(vi.password.next), { target: { value: next } });
    fireEvent.change(screen.getByLabelText(vi.password.confirm), { target: { value: confirm } });
    fireEvent.click(screen.getByRole('button', { name: vi.password.submit }));
  };

  it.each([true, false])(
    'thành công (bắt buộc: %s): gửi đúng nội dung, xoá ô nhập',
    async (forced) => {
      show(forced);
      submit('tam-thoi-1', 'Moi!2026#a');
      await waitFor(() => {
        expect(onChanged).toHaveBeenCalledOnce();
      });
      expect(bodies).toEqual([{ currentPassword: 'tam-thoi-1', newPassword: 'Moi!2026#a' }]);
      expect(screen.getByLabelText(vi.password.current)).toHaveValue('');
      expect(screen.getByLabelText(vi.password.next)).toHaveValue('');
    },
  );

  it.each([
    ['', 'Moi!2026#a', 'Moi!2026#a', vi.password.missing],
    ['tam-thoi-1', 'ngan', 'ngan', vi.password.tooShort],
    ['tam-thoi-1', 'Moi!2026#a', 'Moi!2026#b', vi.password.mismatch],
    ['tam-thoi-1', 'tam-thoi-1', 'tam-thoi-1', vi.password.unchanged],
  ])('nhập sai thì báo ngay, không gọi máy chủ (%#)', (current, next, confirm, text) => {
    show(true);
    submit(current, next, confirm);
    expect(screen.getByRole('alert')).toHaveTextContent(text);
    expect(bodies).toEqual([]);
  });

  it.each([
    ['INVALID_CURRENT_PASSWORD', vi.password.wrongCurrent],
    ['PASSWORD_TOO_SHORT', vi.password.tooShort],
    ['COMMON_PASSWORD', vi.password.common],
    ['PASSWORD_UNCHANGED', vi.password.unchanged],
    ['LA', vi.password.failed],
  ])('máy chủ từ chối %s: báo đúng lý do', async (code, text) => {
    answer = () => Promise.resolve(refused(code));
    show(true);
    submit('tam-thoi-1', 'Moi!2026#a');
    expect(await screen.findByRole('alert')).toHaveTextContent(text);
    expect(onChanged).not.toHaveBeenCalled();
  });

  it('mất mạng: giải thích và không cho gửi', () => {
    show(true, false);
    expect(screen.getByText(vi.password.offline)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: vi.password.submit })).toBeDisabled();
  });

  it('mất kết nối sau khi máy chủ đã đổi: hỏi lại /me và đi tiếp', async () => {
    answer = () => Promise.reject(new TypeError('Failed to fetch'));
    stillForced = false;
    show(true);
    submit('tam-thoi-1', 'Moi!2026#a');
    await waitFor(() => {
      expect(onChanged).toHaveBeenCalledOnce();
    });
  });

  it('mất kết nối, chưa đổi được hoặc không biết chắc: báo thử lại', async () => {
    answer = () => Promise.reject(new TypeError('Failed to fetch'));
    show(true);
    submit('tam-thoi-1', 'Moi!2026#a');
    expect(await screen.findByRole('alert')).toHaveTextContent(vi.password.unknown);
    cleanup();

    // Tự đổi: cờ vốn đã tắt nên không nói lên điều gì
    stillForced = false;
    show(false);
    submit('tam-thoi-1', 'Moi!2026#a');
    expect(await screen.findByRole('alert')).toHaveTextContent(vi.password.unknown);
    expect(onChanged).not.toHaveBeenCalled();
  });

  it.each([500, 502, 504])(
    'lỗi %i sau khi máy chủ đã đổi: hỏi lại /me và đi tiếp (EP-008-R01)',
    async (status) => {
      answer = () => Promise.resolve(new Response('gateway', { status }));
      stillForced = false;
      show(true);
      submit('tam-thoi-1', 'Moi!2026#a');
      await waitFor(() => {
        expect(onChanged).toHaveBeenCalledOnce();
      });
    },
  );

  it('lỗi 504 mà chưa đổi được: không khẳng định là chưa đổi (EP-008-R01)', async () => {
    answer = () => Promise.resolve(new Response('gateway', { status: 504 }));
    show(true);
    submit('tam-thoi-1', 'Moi!2026#a');
    expect(await screen.findByRole('alert')).toHaveTextContent(vi.password.unknown);
    expect(onChanged).not.toHaveBeenCalled();
  });

  it.each([true, false])(
    'báo trước là các máy khác bị đăng xuất (bắt buộc: %s, EP-008-R02)',
    (forced) => {
      show(forced);
      expect(screen.getByText(/các thiết bị khác .* đăng xuất/i)).toBeInTheDocument();
    },
  );

  it('hết phiên: báo cho ứng dụng', async () => {
    answer = () => Promise.resolve(json({ status: 401, code: 'SESSION_REVOKED' }, 401));
    show(false);
    submit('tam-thoi-1', 'Moi!2026#a');
    await waitFor(() => {
      expect(onSessionLost).toHaveBeenCalledOnce();
    });
  });

  it('ô nhập là kiểu mật khẩu và gợi ý đúng cho trình quản lý mật khẩu', () => {
    show(true);
    for (const [label, hint] of [
      [vi.password.current, 'current-password'],
      [vi.password.next, 'new-password'],
      [vi.password.confirm, 'new-password'],
    ] as const) {
      expect(screen.getByLabelText(label)).toHaveAttribute('type', 'password');
      expect(screen.getByLabelText(label)).toHaveAttribute('autocomplete', hint);
    }
  });
});
