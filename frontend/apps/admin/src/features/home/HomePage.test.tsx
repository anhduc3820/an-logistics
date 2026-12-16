import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import { PermissionsProvider } from '@tms/ui';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();

vi.mock('../../lib/api', () => ({
  api: { GET: (...args: unknown[]) => get(...args) as unknown },
}));
vi.mock('@tanstack/react-router', () => ({
  Link: ({ children }: { children: ReactNode }) => <a href="/">{children}</a>,
}));

import { LAYOUT_VI } from '../../layout/vi';
import { HomePage } from './HomePage';
import { HOME_VI } from './vi';

afterEach(() => {
  cleanup();
  get.mockReset();
});

function show(permissions: string[]) {
  get.mockResolvedValue({ data: [], response: new Response(null, { status: 200 }) });
  const client = new QueryClient();
  render(
    <QueryClientProvider client={client}>
      <PermissionsProvider permissions={permissions}>
        <HomePage />
      </PermissionsProvider>
    </QueryClientProvider>,
  );
  return client;
}

const calledPaths = () => get.mock.calls.map((call) => call[0] as string);

describe('trang chủ theo quyền', () => {
  it('không có quyền đọc nào thì chỉ hiện lời chào và không gọi API', () => {
    show([]);
    expect(screen.getByText(LAYOUT_VI.dashboardWelcome)).toBeInTheDocument();
    expect(get).not.toHaveBeenCalled();
  });

  it('chỉ có fleet.read thì chỉ tải giấy tờ sắp hết hạn', async () => {
    show(['fleet.read']);
    await waitFor(() => {
      expect(calledPaths()).toEqual(['/api/v1/fleet/expiring-documents']);
    });
    expect(screen.getByText(HOME_VI.expiring)).toBeInTheDocument();
    expect(screen.queryByText(HOME_VI.waitingOrders)).not.toBeInTheDocument();
  });

  it('không nạp sẵn cache của bảng điều phối, để trang đó luôn tải mới khi mở', async () => {
    const client = show(['trip.read']);
    await waitFor(() => {
      expect(calledPaths()).toContain('/api/v1/dispatch-board');
    });
    const keys = client
      .getQueryCache()
      .getAll()
      .map((query) => query.queryKey);
    const boardKeys = keys.filter((key) => key[0] === 'dispatch-board');
    expect(boardKeys.map((key) => key[1])).toEqual(['home']);
    expect(keys).not.toContainEqual(['work-items']);
  });
});
