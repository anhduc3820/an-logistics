import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { PermissionsProvider } from '@tms/ui';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { DispatchBoardPage } from './DispatchBoardPage';
import { WorkItemsPanel } from './WorkItemsPanel';

const { get } = vi.hoisted(() => ({ get: vi.fn() }));
vi.mock('../../lib/api', () => ({ api: { GET: get, POST: vi.fn() } }));
vi.mock('@tanstack/react-router', () => ({
  Link: ({ children }: { readonly children: ReactNode }) => <a href="#don">{children}</a>,
}));

let total = 0;
afterEach(() => {
  cleanup();
  get.mockReset();
});

function show(node: ReactNode) {
  get.mockImplementation(
    (path: string, init?: { params?: { query?: { page?: number; size?: number } } }) => {
      const { page = 0, size = 50 } = init?.params?.query ?? {};
      const count = Math.max(0, Math.min(size, total - page * size));
      return Promise.resolve({
        data:
          path === '/api/v1/work-items'
            ? {
                total,
                items: Array.from({ length: count }, (_, i) => ({
                  id: `w${String(page * size + i)}`,
                  title: `Việc số ${String(page * size + i + 1)}`,
                  status: 'OPEN',
                  severity: 'NORMAL',
                })),
              }
            : { trips: [], vehicles: [], waitingOrders: [], waitingTotal: 0 },
        response: new Response(null, { status: 200 }),
      });
    },
  );
  const client = new QueryClient();
  render(
    <QueryClientProvider client={client}>
      <PermissionsProvider permissions={[]}>{node}</PermissionsProvider>
    </QueryClientProvider>,
  );
  return client;
}

describe('hơn 100 việc cần xử lý (DSP-03, Đ-77)', () => {
  it('lật trang tới được việc cuối cùng', async () => {
    total = 130;
    show(<WorkItemsPanel />);
    expect(await screen.findByText('Việc số 1')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Page 7' }));
    expect(await screen.findByText('Việc số 130')).toBeInTheDocument();
  });

  it('trang đang xem hết việc thì lùi về trang trước', async () => {
    total = 21;
    const client = show(<WorkItemsPanel />);
    fireEvent.click(await screen.findByRole('button', { name: 'Page 2' }));
    expect(await screen.findByText('Việc số 21')).toBeInTheDocument();
    total = 20;
    void client.invalidateQueries({ queryKey: ['work-items'] });
    expect(await screen.findByText('Việc số 20')).toBeInTheDocument();
  });

  it('bảng điều phối đếm đủ, không dừng ở 100', async () => {
    total = 130;
    show(<DispatchBoardPage />);
    await waitFor(() => {
      expect(screen.getByText('130')).toBeInTheDocument();
    });
  });
});
