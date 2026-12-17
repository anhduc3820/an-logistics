import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { PermissionsProvider } from '@tms/ui';
import { App as AntdApp } from 'antd';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();

vi.mock('../../lib/api', () => ({
  api: { GET: (...args: unknown[]) => get(...args) as unknown, PUT: vi.fn() },
}));
vi.mock('@tanstack/react-router', () => ({ useNavigate: () => vi.fn() }));

import { AuditLogPage } from './AuditLogPage';
import { SettingsPage } from './SettingsPage';
import { PLATFORM_VI } from './vi';

afterEach(() => {
  cleanup();
  get.mockReset();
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
