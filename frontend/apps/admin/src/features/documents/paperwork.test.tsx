import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, render, screen } from '@testing-library/react';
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
});
