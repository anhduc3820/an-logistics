import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { App } from 'antd';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { NewOrderPage } from './OrderFormPage';
import { ORDERS_VI } from './vi';

const { get, post } = vi.hoisted(() => ({ get: vi.fn(), post: vi.fn() }));
vi.mock('../../lib/api', () => ({ api: { GET: get, POST: post, PUT: vi.fn() } }));
vi.mock('@tanstack/react-router', () => ({ useNavigate: () => vi.fn() }));

afterEach(() => {
  cleanup();
  get.mockReset();
  post.mockReset();
});

const detail = {
  order: { id: 'o1', status: 'DONE', type: 'DELIVERY', customerId: 'c1', sourceChannel: 'PHONE' },
  points: [
    {
      id: 'p1',
      seq: 1,
      type: 'PICKUP',
      addressText: 'Kho A',
      contactName: 'Kho',
      lat: 10,
      lng: 106,
    },
    { id: 'p2', seq: 2, type: 'DELIVERY', addressText: 'Đại lý B' },
  ],
  items: [{ id: 'i1', name: 'Gạo', unit: 'bao', quantity: 2 }],
};

async function open() {
  const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) });
  get.mockImplementation((path: string) =>
    Promise.resolve(
      ok(
        path === '/api/v1/orders/{id}'
          ? detail
          : path === '/api/v1/locations' || path === '/api/v1/customers'
            ? { items: [] }
            : [],
      ),
    ),
  );
  post.mockResolvedValue(ok({ order: { id: 'o2' } }));
  render(
    <QueryClientProvider client={new QueryClient()}>
      <App>
        <NewOrderPage from="o1" />
      </App>
    </QueryClientProvider>,
  );
  await screen.findByTestId('point-1');
}

const cards = () => screen.queryAllByTestId(/^point-\d$/);
const address = (index: number) => {
  const card = cards()[index];
  if (!card) {
    throw new Error(`không có điểm ${String(index)}`);
  }
  return within(card).getByLabelText(ORDERS_VI.address);
};
const save = () => {
  fireEvent.click(screen.getByRole('button', { name: ORDERS_VI.save }));
};

/** TC-208-U1: viết và chạy trên biểu mẫu trước khi tách phần soạn điểm; nội dung gửi đi phải giữ nguyên. */
describe('phần soạn điểm của đơn (ORD-01, ENG-208)', () => {
  it('thêm và sửa điểm rồi lưu: nội dung gửi đi đúng từng trường', async () => {
    await open();
    fireEvent.click(screen.getByRole('button', { name: ORDERS_VI.addPoint }));
    expect(cards()).toHaveLength(3);
    fireEvent.change(address(2), { target: { value: 'Đại lý C' } });
    fireEvent.change(address(0), { target: { value: 'Kho A2' } });
    save();

    await waitFor(() => {
      expect(post).toHaveBeenCalledTimes(1);
    });
    const [path, request] = post.mock.calls[0] as [string, { body: unknown }];
    expect(path).toBe('/api/v1/orders');
    expect(request.body).toMatchInlineSnapshot(`
      {
        "customerId": "c1",
        "items": [
          {
            "name": "Gạo",
            "quantity": 2,
            "seq": 1,
            "unit": "bao",
          },
        ],
        "points": [
          {
            "addressText": "Kho A2",
            "contactName": "Kho",
            "lat": 10,
            "lng": 106,
            "seq": 1,
            "type": "PICKUP",
          },
          {
            "addressText": "Đại lý B",
            "seq": 2,
            "type": "DELIVERY",
          },
          {
            "addressText": "Đại lý C",
            "seq": 3,
            "type": "DELIVERY",
          },
        ],
        "sourceChannel": "PHONE",
        "type": "DELIVERY",
      }
    `);
  });

  it('bỏ một điểm thì điểm còn lại giữ chữ đã gõ; thiếu điểm giao thì báo lỗi', async () => {
    await open();
    fireEvent.click(screen.getByRole('button', { name: ORDERS_VI.addPoint }));
    fireEvent.change(address(2), { target: { value: 'Đại lý C' } });
    const second = cards()[1];
    fireEvent.click(within(second as HTMLElement).getByRole('button', { name: ORDERS_VI.remove }));
    expect(cards()).toHaveLength(2);
    expect(address(1)).toHaveValue('Đại lý C');

    fireEvent.click(
      within(cards()[1] as HTMLElement).getByRole('button', { name: ORDERS_VI.remove }),
    );
    save();
    expect(await screen.findByText(ORDERS_VI.errors.pickupAndDelivery)).toBeInTheDocument();
    expect(post).not.toHaveBeenCalled();
  });
});
