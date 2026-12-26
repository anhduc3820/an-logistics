import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { PermissionsProvider } from '@tms/ui';
import { App as AntdApp } from 'antd';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();
const put = vi.fn();

vi.mock('../../lib/api', () => ({
  api: {
    GET: (...args: unknown[]) => get(...args) as unknown,
    PUT: (...args: unknown[]) => put(...args) as unknown,
  },
}));
vi.mock('@tanstack/react-router', () => ({ useNavigate: () => vi.fn() }));

import { AuditLogPage } from './AuditLogPage';
import { SettingsPage } from './SettingsPage';
import { PLATFORM_VI } from './vi';

afterEach(() => {
  cleanup();
  get.mockReset();
  put.mockReset();
});

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) });

function show(page: ReactNode, permissions: string[]) {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <PermissionsProvider permissions={permissions}>
        <AntdApp>{page}</AntdApp>
      </PermissionsProvider>
    </QueryClientProvider>,
  );
}

describe('PLT-03 kiểu ca trong tham số vận hành', () => {
  it('giữ nguyên ô đang gõ khi đổi mã ca', async () => {
    const shifts = [{ code: 'DAY', start: '08:00', end: '20:00', breakMinutes: 60 }];
    get.mockResolvedValue(
      ok([{ key: 'shift.types', type: 'OBJECT_LIST', value: shifts, defaultValue: shifts }]),
    );
    show(<SettingsPage />, ['settings.manage']);

    const code = await screen.findByLabelText(PLATFORM_VI.settings.shiftEditor.code);
    fireEvent.change(code, { target: { value: 'DAYX' } });

    expect(screen.getByLabelText(PLATFORM_VI.settings.shiftEditor.code)).toBe(code);
    expect((code as HTMLInputElement).value).toBe('DAYX');
  });
});

describe('TC-413-U1 tham số ảnh hưởng bảng kê', () => {
  const settings = [
    { key: 'edit.approval_threshold_pct', type: 'INTEGER', value: 10, affectsBilling: true },
    { key: 'sos.hotline', type: 'STRING', value: 'a', affectsBilling: false },
  ];

  const open = async () => {
    get.mockImplementation((path: string) =>
      Promise.resolve(ok(path === '/api/v1/settings' ? settings : [])),
    );
    put.mockResolvedValue(ok(settings));
    show(<SettingsPage />, ['settings.manage']);
    await screen.findByText(PLATFORM_VI.settings.affectsBilling);
  };
  const save = () => {
    fireEvent.click(screen.getByRole('button', { name: PLATFORM_VI.settings.saveAll }));
  };

  it('hỏi lại trước khi lưu khoá được đánh dấu', async () => {
    await open();
    fireEvent.change(screen.getByRole('spinbutton'), { target: { value: '20' } });
    save();

    const confirm = await screen.findByRole('button', {
      name: PLATFORM_VI.settings.billingConfirmOk,
    });
    expect(put).not.toHaveBeenCalled();
    fireEvent.click(confirm);
    await waitFor(() => {
      expect(put).toHaveBeenCalledTimes(1);
    });
  });

  it('khoá khác lưu ngay', async () => {
    await open();
    fireEvent.change(screen.getByDisplayValue('a'), { target: { value: 'b' } });
    save();

    await waitFor(() => {
      expect(put).toHaveBeenCalledTimes(1);
    });
    expect(screen.queryByText(PLATFORM_VI.settings.billingConfirmTitle)).toBeNull();
  });
});

describe('ENG-505 trạng thái tích hợp', () => {
  const answers = (path: string) =>
    Promise.resolve(ok(path === '/api/v1/integrations' ? [{ name: 'PUSH', state: 'OFF' }] : []));

  it('người quản trị thấy thông báo đẩy đang tắt', async () => {
    get.mockImplementation(answers);
    show(<SettingsPage />, ['settings.manage']);

    const row = (await screen.findByText(PLATFORM_VI.integrations.names['PUSH'] ?? '')).closest(
      'tr',
    );
    expect(row?.textContent).toContain(PLATFORM_VI.integrations.off);
  });

  it('không gọi khi thiếu quyền', async () => {
    get.mockImplementation(answers);
    show(<SettingsPage />, []);

    await screen.findByText(PLATFORM_VI.settings.readOnlyHint);
    expect(get).not.toHaveBeenCalledWith('/api/v1/integrations');
  });
});

describe('PLT-04 lọc nhật ký theo hành động', () => {
  it('lọc ở máy chủ và giữ tổng số của máy chủ', async () => {
    get.mockImplementation((path: string) =>
      Promise.resolve(
        ok(
          path === '/api/v1/audit-log'
            ? { total: 60, items: [{ id: 1, action: 'TRIP_CREATED', entityType: 'Trip' }] }
            : [],
        ),
      ),
    );
    show(<AuditLogPage action="TRIP_CREATED" page={0} />, ['audit.read']);

    await waitFor(() => {
      expect(get).toHaveBeenCalledWith('/api/v1/audit-log', {
        params: { query: { action: 'TRIP_CREATED', page: 0, size: 25 } },
      });
    });
    // 60 dòng, 25 dòng một trang: phải còn trang 3
    expect(await screen.findByTitle('3')).toBeTruthy();
  });
});
