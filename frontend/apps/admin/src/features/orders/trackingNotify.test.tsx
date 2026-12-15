import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { PermissionsProvider } from '@tms/ui';
import { App as AntdApp } from 'antd';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();
const post = vi.fn();

vi.mock('../../lib/api', () => ({
  api: {
    GET: (...args: unknown[]) => get(...args) as unknown,
    POST: (...args: unknown[]) => post(...args) as unknown,
  },
}));

import { CopyTrackingLinkButton } from './CopyTrackingLinkButton';
import { OrderNotificationsCard } from './OrderNotificationsCard';
import { ORDERS_VI } from './vi';

afterEach(() => {
  cleanup();
  get.mockReset();
  post.mockReset();
  vi.restoreAllMocks();
});

function wrap(ui: React.ReactNode, permissions: string[] = ['order.write']) {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <PermissionsProvider permissions={permissions}>
        <AntdApp>{ui}</AntdApp>
      </PermissionsProvider>
    </QueryClientProvider>,
  );
}

describe('sao chép đường dẫn theo dõi (TRK-04, P22-T03)', () => {
  it('tạo đường dẫn rồi chép câu kèm đường dẫn vào clipboard', async () => {
    post.mockResolvedValue({
      data: { url: 'https://tms.example/t/abc', code: 'abc' },
      response: new Response(null, { status: 200 }),
    });
    const writeText = vi.fn(() => Promise.resolve());
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });

    wrap(<CopyTrackingLinkButton orderId="o1" orderCode="DH-1" />);
    fireEvent.click(screen.getByRole('button', { name: ORDERS_VI.copyTrackingLink }));

    await waitFor(() => {
      expect(writeText).toHaveBeenCalledWith(
        ORDERS_VI.trackingMessage('DH-1', 'https://tms.example/t/abc'),
      );
    });
    expect(post).toHaveBeenCalledWith('/api/v1/tracking-links', {
      params: { query: { orderId: 'o1' } },
    });
  });

  it('ẩn nút khi không có quyền order.write', () => {
    wrap(<CopyTrackingLinkButton orderId="o1" orderCode="DH-1" />, ['order.read']);
    expect(screen.queryByRole('button', { name: ORDERS_VI.copyTrackingLink })).toBeNull();
  });
});

describe('lịch sử thông báo ở chi tiết đơn (PLT-07)', () => {
  it('hiện tin đã gửi với địa chỉ đã che', async () => {
    get.mockResolvedValue({
      data: [
        {
          id: 'm1',
          channel: 'EMAIL',
          recipient: 'a***@kho.vn',
          status: 'SENT',
          createdAt: '2026-12-15T03:00:00Z',
        },
      ],
      response: new Response(null, { status: 200 }),
    });
    wrap(<OrderNotificationsCard orderId="o1" />);
    expect(await screen.findByText('a***@kho.vn')).toBeInTheDocument();
    expect(screen.getByText(ORDERS_VI.notifications.statuses.SENT as string)).toBeInTheDocument();
  });

  it('không hiện gì khi chưa có tin nào', async () => {
    get.mockResolvedValue({ data: [], response: new Response(null, { status: 200 }) });
    wrap(<OrderNotificationsCard orderId="o1" />);
    await waitFor(() => {
      expect(screen.queryByText(ORDERS_VI.notifications.title)).toBeNull();
    });
  });
});
