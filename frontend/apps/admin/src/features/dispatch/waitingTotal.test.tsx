import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { PermissionsProvider } from '@tms/ui';
import { cleanup, render, screen } from '@testing-library/react';
import type { ReactNode } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { DispatchBoardPage } from './DispatchBoardPage';
import { DISPATCH_VI } from './vi';

const { get } = vi.hoisted(() => ({ get: vi.fn() }));
vi.mock('../../lib/api', () => ({ api: { GET: get, POST: vi.fn() } }));
vi.mock('@tanstack/react-router', () => ({
  Link: ({ children }: { readonly children: ReactNode }) => <a href="#don">{children}</a>,
}));

afterEach(() => {
  cleanup();
  get.mockReset();
});

function show(waitingTotal: number) {
  get.mockImplementation((path: string) =>
    Promise.resolve({
      data:
        path === '/api/v1/dispatch-board'
          ? { trips: [], vehicles: [], waitingOrders: [{ id: 'o1', code: 'DH-1' }], waitingTotal }
          : { items: [], total: 0 },
      response: new Response(null, { status: 200 }),
    }),
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <PermissionsProvider permissions={[]}>
        <DispatchBoardPage />
      </PermissionsProvider>
    </QueryClientProvider>,
  );
}

describe('đơn chờ bị cắt bớt (DSP-03, ENG-310)', () => {
  it('nói rõ còn bao nhiêu đơn và cho mở danh sách', async () => {
    show(1201);
    expect(await screen.findByText('Đang hiện 1 trên 1.201 đơn, đơn cũ trước.')).toBeTruthy();
    expect(screen.getByText(DISPATCH_VI.waitingUnassigned)).toBeTruthy();
  });

  it('không cắt thì không báo', async () => {
    show(1);
    expect(await screen.findByText('DH-1')).toBeTruthy();
    expect(screen.queryByText(DISPATCH_VI.waitingUnassigned)).toBeNull();
  });
});
