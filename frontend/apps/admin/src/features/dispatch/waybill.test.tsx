import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();

vi.mock('../../lib/api', () => ({
  api: { GET: (...args: unknown[]) => get(...args) as unknown },
}));

import { DISPATCH_VI } from './vi';
import { WaybillButton } from './WaybillButton';

afterEach(() => {
  cleanup();
  get.mockReset();
  vi.restoreAllMocks();
});

function show() {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <WaybillButton tripId="t1" tripCode="CH-1" />
    </QueryClientProvider>,
  );
}

describe('in giấy vận tải (DSP-01, Đ-18)', () => {
  it('tải PDF của chuyến về máy', async () => {
    get.mockResolvedValue({
      data: new Blob(['%PDF']),
      response: new Response(null, {
        headers: { 'content-disposition': 'inline; filename="CH-1-v3.pdf"' },
      }),
    });
    const create = vi.fn(() => 'blob:1');
    URL.createObjectURL = create;
    URL.revokeObjectURL = vi.fn();
    const click = vi
      .spyOn(HTMLAnchorElement.prototype, 'click')
      .mockImplementation(() => undefined);

    show();
    fireEvent.click(screen.getByRole('button', { name: DISPATCH_VI.printWaybill }));

    await waitFor(() => {
      expect(click).toHaveBeenCalled();
    });
    expect(get).toHaveBeenCalledWith('/api/v1/trips/{id}/waybill.pdf', {
      params: { path: { id: 't1' } },
      parseAs: 'blob',
    });
    expect(create).toHaveBeenCalled();
    // tên tệp có phiên bản do máy chủ đặt
    expect((click.mock.contexts[0] as HTMLAnchorElement).download).toBe('CH-1-v3.pdf');
  });

  it('báo lỗi khi máy chủ từ chối', async () => {
    get.mockResolvedValue({
      error: { code: 'NOT_FOUND', status: 404 },
      response: new Response(null, { status: 404 }),
    });

    show();
    fireEvent.click(screen.getByRole('button', { name: DISPATCH_VI.printWaybill }));

    expect(await screen.findByRole('alert')).toBeInTheDocument();
  });
});
