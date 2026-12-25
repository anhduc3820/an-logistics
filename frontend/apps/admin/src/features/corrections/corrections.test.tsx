import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { PermissionsProvider } from '@tms/ui';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();
const post = vi.fn();

vi.mock('../../lib/api', () => ({
  api: {
    GET: (...args: unknown[]) => get(...args) as unknown,
    POST: (...args: unknown[]) => post(...args) as unknown,
  },
}));

import { CorrectionDialog } from './CorrectionDialog';
import { CorrectionsPage } from './CorrectionsPage';
import { CORRECTIONS_VI } from './vi';

afterEach(() => {
  cleanup();
  get.mockReset();
  post.mockReset();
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

  const showPage = (permission: string) => {
    render(
      <QueryClientProvider client={new QueryClient()}>
        <PermissionsProvider permissions={[permission]}>
          <CorrectionsPage />
        </PermissionsProvider>
      </QueryClientProvider>,
    );
  };

  it('BR22_pendingRowShowsBaseAndTotalDeviation', async () => {
    get.mockResolvedValue(
      ok({
        items: [
          {
            id: 'c1',
            tripCode: 'CX-1',
            field: 'ODOMETER_END',
            oldValue: '1109',
            newValue: '1118',
            deviationPct: 8.3,
            baseValue: 100,
            totalDeviationPct: 18,
            status: 'PENDING_APPROVAL',
          },
        ],
      }),
    );
    showPage('edit.approve');

    const row = (await screen.findByText('CX-1')).closest('tr');
    expect(row?.textContent).toContain('100');
    expect(row?.textContent).toContain('18');
    expect(screen.getByText(CORRECTIONS_VI.totalDeviation)).toBeTruthy();
  });

  it('TC-411-U1 chuyến không có giờ dự kiến vẫn hiện ngày và tìm được theo mã', async () => {
    get.mockResolvedValue(
      ok({ items: [{ id: 't1', code: 'CX-9', referenceAt: '2026-11-02T23:30:00Z' }] }),
    );
    showPage('trip.edit_completed');
    expect(await screen.findByText('03/11/2026 06:30')).toBeTruthy();

    const search = screen.getByLabelText(CORRECTIONS_VI.code);
    fireEvent.change(search, { target: { value: ' CX-9 ' } });
    fireEvent.keyDown(search, { key: 'Enter', code: 'Enter', keyCode: 13 });

    await waitFor(() => {
      expect(get).toHaveBeenLastCalledWith('/api/v1/trips', {
        params: { query: { status: 'COMPLETED', code: 'CX-9', page: 0, size: 100 } },
      });
    });
  });
});
