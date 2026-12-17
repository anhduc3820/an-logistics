import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { PermissionsProvider } from '@tms/ui';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();

vi.mock('../../lib/api', () => ({
  api: { GET: (...args: unknown[]) => get(...args) as unknown, POST: vi.fn() },
}));

import { PaperworkPage } from './PaperworkPage';
import { PAPERWORK_VI } from './vi';

afterEach(() => {
  cleanup();
  get.mockReset();
});

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) });

describe('chứng từ gốc (BR-20)', () => {
  it('BR20_returnButtonHiddenWhenNotRequired', async () => {
    get.mockImplementation((path: string) =>
      Promise.resolve(
        ok(
          path === '/api/v1/paperwork'
            ? {
                total: 2,
                items: [
                  {
                    orderId: 'o1',
                    orderCode: 'DH-1',
                    status: 'RECEIVED_BY_OFFICE',
                    returnRequired: false,
                  },
                  {
                    orderId: 'o2',
                    orderCode: 'DH-2',
                    status: 'RECEIVED_BY_OFFICE',
                    returnRequired: true,
                  },
                ],
              }
            : { items: [] },
        ),
      ),
    );
    render(
      <QueryClientProvider client={new QueryClient()}>
        <PermissionsProvider permissions={['paperwork.read', 'paperwork.office']}>
          <PaperworkPage />
        </PermissionsProvider>
      </QueryClientProvider>,
    );

    await screen.findByText('DH-1');
    expect(screen.getAllByRole('button', { name: PAPERWORK_VI.returnToCustomer })).toHaveLength(1);
  });

  it('DOC01_searchAndDateFilterRunOnServer', async () => {
    get.mockImplementation((path: string) =>
      Promise.resolve(ok(path === '/api/v1/paperwork' ? { total: 0, items: [] } : { items: [] })),
    );
    render(
      <QueryClientProvider client={new QueryClient()}>
        <PermissionsProvider permissions={['paperwork.read']}>
          <PaperworkPage />
        </PermissionsProvider>
      </QueryClientProvider>,
    );

    const search = screen.getByPlaceholderText(PAPERWORK_VI.searchOrderPlaceholder);
    fireEvent.change(search, { target: { value: ' DH-7 ' } });
    fireEvent.keyDown(search, { key: 'Enter', keyCode: 13 });
    fireEvent.change(screen.getByLabelText(PAPERWORK_VI.fromDate), {
      target: { value: '2026-12-01' },
    });
    fireEvent.change(screen.getByLabelText(PAPERWORK_VI.toDate), {
      target: { value: '2026-12-02' },
    });

    await waitFor(() => {
      expect(get).toHaveBeenCalledWith('/api/v1/paperwork', {
        params: {
          query: {
            orderCode: 'DH-7',
            from: '2026-11-30T17:00:00.000Z',
            to: '2026-12-02T17:00:00.000Z',
            page: 0,
            size: 50,
          },
        },
      });
    });
  });
});
