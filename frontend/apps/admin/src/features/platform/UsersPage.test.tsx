import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { PermissionsProvider } from '@tms/ui';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { UsersPage } from './UsersPage';
import { PLATFORM_VI } from './vi';

const { get, post, put } = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn(), put: vi.fn() }));
vi.mock('../../lib/api', () => ({ api: { GET: get, POST: post, PUT: put } }));
vi.mock('@tanstack/react-router', () => ({ useNavigate: () => vi.fn() }));

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) });
const USER = {
  id: 'u1',
  fullName: 'Người Thử',
  phone: '+84900000000',
  status: 'ACTIVE',
  roles: ['DISPATCHER'],
  version: 3,
};

beforeEach(() => {
  get.mockImplementation((path: string) =>
    Promise.resolve(
      ok(
        path === '/api/v1/roles'
          ? [
              { id: 'r1', code: 'DISPATCHER', name: 'Điều phối' },
              { id: 'r2', code: 'ACCOUNTANT', name: 'Kế toán' },
            ]
          : { items: [USER], total: 1 },
      ),
    ),
  );
  put.mockResolvedValue(ok(USER));
  post.mockResolvedValue(ok(USER));
  render(
    <QueryClientProvider client={new QueryClient()}>
      <PermissionsProvider permissions={['user.manage']}>
        <UsersPage page={0} />
      </PermissionsProvider>
    </QueryClientProvider>,
  );
});

afterEach(() => {
  cleanup();
  vi.clearAllMocks();
});

const save = (dialog: HTMLElement) => {
  fireEvent.click(within(dialog).getByRole('button', { name: PLATFORM_VI.common.save }));
};
const openEdit = async () => {
  await screen.findByText('Người Thử');
  fireEvent.click(screen.getByRole('button', { name: PLATFORM_VI.common.edit }));
  return screen.findByRole('dialog');
};

describe('tài khoản (PLT-01, Đ-77)', () => {
  it('sửa được vai trò của tài khoản đã có', async () => {
    const dialog = await openEdit();
    const roles = within(dialog).getByLabelText(PLATFORM_VI.users.roles);
    fireEvent.mouseDown(roles);
    fireEvent.click(await screen.findByTitle('Kế toán'));
    save(dialog);
    await waitFor(() => {
      expect(put).toHaveBeenCalledTimes(1);
    });
    expect(put.mock.calls[0]?.[1]).toMatchObject({
      body: { roleCodes: ['DISPATCHER', 'ACCOUNTANT'], version: 3 },
    });
  });

  it('không đổi vai trò thì không gửi vai trò, để vai trò đã lưu trữ không chặn việc lưu', async () => {
    const dialog = await openEdit();
    fireEvent.change(within(dialog).getByLabelText(PLATFORM_VI.users.fullName), {
      target: { value: 'Tên Mới' },
    });
    save(dialog);
    await waitFor(() => {
      expect(put).toHaveBeenCalledTimes(1);
    });
    const { body } = put.mock.calls[0]?.[1] as { body: object };
    expect(body).toMatchObject({ fullName: 'Tên Mới' });
    expect(body).not.toHaveProperty('roleCodes');
  });

  it('tạo tài khoản mà bỏ trống vai trò thì nói rõ thiếu gì', async () => {
    fireEvent.click(await screen.findByRole('button', { name: PLATFORM_VI.common.create }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.keyDown(within(dialog).getByLabelText(PLATFORM_VI.users.roles), {
      key: 'Backspace',
      keyCode: 8,
    });
    fireEvent.click(within(dialog).getByRole('button', { name: PLATFORM_VI.common.create }));
    expect(await within(dialog).findByText(PLATFORM_VI.users.roleRequired)).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });
});
