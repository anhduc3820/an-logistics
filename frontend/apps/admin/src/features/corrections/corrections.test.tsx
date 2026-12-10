import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, render, screen } from '@testing-library/react';
import { PermissionsProvider } from '@tms/ui';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();

vi.mock('../../lib/api', () => ({
  api: { GET: (...args: unknown[]) => get(...args) as unknown, POST: vi.fn() },
}));

import { CorrectionDialog } from './CorrectionDialog';
import { CORRECTIONS_VI } from './vi';

afterEach(() => {
  cleanup();
  get.mockReset();
});

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) });

describe('sửa số liệu (BR-22)', () => {
  it('BR22_requiresReason', async () => {
    get.mockImplementation((path: string) =>
      Promise.resolve(ok(path === '/api/v1/trips/{id}' ? { code: 'CX-1', stops: [] } : [])),
    );
    render(
      <QueryClientProvider client={new QueryClient()}>
        <PermissionsProvider permissions={['trip.edit_completed']}>
          <CorrectionDialog tripId="t1" onClose={vi.fn()} />
        </PermissionsProvider>
      </QueryClientProvider>,
    );

    const confirm = await screen.findByRole('button', { name: CORRECTIONS_VI.confirm });
    expect(confirm).toHaveProperty('disabled', true);
  });
});
