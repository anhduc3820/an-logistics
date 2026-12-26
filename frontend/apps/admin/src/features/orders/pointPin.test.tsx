import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { App } from 'antd';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { NewOrderPage } from './OrderFormPage';
import { ORDERS_VI } from './vi';

const { get, post, map } = vi.hoisted(() => ({
  get: vi.fn(),
  post: vi.fn(),
  map: { broken: false },
}));
vi.mock('../../lib/api', () => ({ api: { GET: get, POST: post, PUT: vi.fn() } }));
vi.mock('@tanstack/react-router', () => ({ useNavigate: () => vi.fn() }));
// jsdom không có WebGL: thay bản đồ bằng một nút đóng vai kéo ghim
vi.mock('../masterdata/LocationMapPicker', () => ({
  default: ({ onPick }: { onPick: (lat: number, lng: number) => void }) => {
    if (map.broken) {
      throw new Error('không có WebGL');
    }
    return (
      <button
        type="button"
        onClick={() => {
          onPick(10.5, 106.5);
        }}
      >
        kéo ghim
      </button>
    );
  },
}));

const PIN = ORDERS_VI.pin;
const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) });
const point = (seq: number, type: string, more: object) => ({
  id: `p${String(seq)}`,
  seq,
  type,
  ...more,
});
let geocode: () => Promise<unknown>;

beforeEach(() => {
  map.broken = false;
  geocode = () =>
    Promise.resolve(
      ok([{ name: 'Cảng Cát Lái', addressText: 'Thủ Đức', lat: 10.764, lng: 106.7915 }]),
    );
  get.mockImplementation((path: string) => {
    switch (path) {
      case '/api/v1/orders/{id}':
        return Promise.resolve(
          ok({
            order: { id: 'o1', status: 'DONE', type: 'DELIVERY', customerId: 'c1' },
            points: [
              point(1, 'PICKUP', { addressText: 'Kho A', lat: 10, lng: 106 }),
              point(2, 'DELIVERY', { addressText: 'Đại lý B' }),
              point(3, 'DELIVERY', { addressText: 'Kho C', locationId: 'l1', lat: 11, lng: 107 }),
            ],
            items: [],
          }),
        );
      case '/api/v1/geocode':
        return geocode();
      case '/api/v1/locations':
        return Promise.resolve(ok({ items: [{ id: 'l1', name: 'Kho C', lat: 11, lng: 107 }] }));
      case '/api/v1/customers':
        return Promise.resolve(ok({ items: [] }));
      default:
        return Promise.resolve(ok([]));
    }
  });
  post.mockResolvedValue(ok({ order: { id: 'o2' } }));
});

afterEach(() => {
  cleanup();
  get.mockReset();
  post.mockReset();
});

async function open() {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <App>
        <NewOrderPage from="o1" />
      </App>
    </QueryClientProvider>,
  );
  await screen.findByTestId('point-2');
}

const card = (index: number) => within(screen.getByTestId(`point-${String(index)}`));
const press = (name: string) => {
  fireEvent.click(screen.getByRole('button', { name }));
};
async function savedPoints() {
  press(ORDERS_VI.save);
  await waitFor(() => {
    expect(post).toHaveBeenCalledTimes(1);
  });
  const [, request] = post.mock.calls[0] as [string, { body: { points: object[] } }];
  return request.body.points;
}

/** TC-209-U1 */
describe('ghim bản đồ của địa chỉ lẻ (ORD-01, ENG-209)', () => {
  it('chọn địa chỉ tìm được rồi lưu: toạ độ nằm trong đơn, điểm khác giữ nguyên', async () => {
    await open();
    fireEvent.click(card(1).getByRole('button', { name: PIN.set }));
    await waitFor(() => {
      expect(get).toHaveBeenCalledWith('/api/v1/geocode', {
        params: { query: { q: 'Đại lý B' } },
      });
    });
    fireEvent.mouseDown(screen.getByLabelText(PIN.search));
    fireEvent.click(await screen.findByText('Cảng Cát Lái — Thủ Đức'));
    press(PIN.save);
    expect(card(1).getByText(PIN.done)).toBeInTheDocument();

    expect(await savedPoints()).toMatchObject([
      { addressText: 'Kho A', lat: 10, lng: 106 },
      { addressText: 'Đại lý B', lat: 10.764, lng: 106.7915 },
      { locationId: 'l1', lat: 11, lng: 107 },
    ]);
  });

  it('kéo ghim đã có sang chỗ khác', async () => {
    await open();
    fireEvent.click(card(0).getByRole('button', { name: PIN.edit }));
    fireEvent.click(await screen.findByText('kéo ghim'));
    press(PIN.save);
    expect(await savedPoints()).toMatchObject([{ lat: 10.5, lng: 106.5 }, {}, {}]);
  });

  it('bỏ ghim thì đơn không còn toạ độ', async () => {
    await open();
    fireEvent.click(card(0).getByRole('button', { name: PIN.edit }));
    press(PIN.clear);
    expect((await savedPoints())[0]).not.toHaveProperty('lat');
  });

  it('chưa chọn vị trí thì không lưu được vị trí mặc định của bản đồ', async () => {
    await open();
    fireEvent.click(card(1).getByRole('button', { name: PIN.set }));
    expect(screen.getByText(PIN.notChosen)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: PIN.save })).toBeDisabled();
  });

  it('địa điểm trong danh mục không có nút ghim', async () => {
    await open();
    expect(card(2).queryByRole('button', { name: PIN.edit })).toBeNull();
    expect(card(2).queryByRole('button', { name: PIN.set })).toBeNull();
  });

  it('sửa địa chỉ sau khi đặt ghim thì nhắc kiểm tra lại', async () => {
    await open();
    expect(card(0).queryByText(PIN.addressChanged)).toBeNull();
    fireEvent.change(card(0).getByLabelText(ORDERS_VI.address), { target: { value: 'Kho Z' } });
    expect(card(0).getByText(PIN.addressChanged)).toBeInTheDocument();
  });

  it('bản đồ và dịch vụ tìm đều hỏng: vẫn nhập toạ độ và lưu đơn được', async () => {
    const log = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    map.broken = true;
    geocode = () => Promise.reject(new Error('mất mạng'));
    await open();
    fireEvent.click(card(1).getByRole('button', { name: PIN.set }));
    expect(await screen.findByText(PIN.mapFailed)).toBeInTheDocument();
    expect(await screen.findByText(PIN.searchFailed)).toBeInTheDocument();
    fireEvent.change(screen.getByLabelText(PIN.lat), { target: { value: '10.9' } });
    fireEvent.change(screen.getByLabelText(PIN.lng), { target: { value: '106.7' } });
    press(PIN.save);
    expect((await savedPoints())[1]).toMatchObject({ lat: 10.9, lng: 106.7 });
    log.mockRestore();
  });
});
