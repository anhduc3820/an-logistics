import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { PermissionsProvider } from '@tms/ui';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();
const post = vi.fn();
const put = vi.fn();

vi.mock('@tanstack/react-router', () => ({
  Link: ({
    children,
    params,
  }: {
    readonly children: string;
    readonly params: { orderId: string };
  }) => <a href={`/orders/${params.orderId}`}>{children}</a>,
}));
vi.mock('../../lib/api', () => ({
  api: {
    GET: (...args: unknown[]) => get(...args) as unknown,
    POST: (...args: unknown[]) => post(...args) as unknown,
    PUT: (...args: unknown[]) => put(...args) as unknown,
  },
}));

import { expiryLevel } from '../fleet/ExpiringDocumentsPage';
import { AssignDialog } from './AssignDialog';
import { TripDrawer } from './TripDrawer';
import { canMoveStop, lockedOrderIds, swapStops } from './tripEdit';
import { DISPATCH_VI } from './vi';
import { formatWorkItemTitle } from './workItemText';
import { WorkItemsPanel } from './WorkItemsPanel';

afterEach(() => {
  cleanup();
  get.mockReset();
  post.mockReset();
  put.mockReset();
});

const ok = (data: unknown) => ({ data, response: new Response(null, { status: 200 }) });

async function pick(label: string, option: string) {
  fireEvent.mouseDown(screen.getByLabelText(new RegExp(label)));
  fireEvent.click(await screen.findByTitle(option));
}

function renderDialog(
  drivers: readonly object[] = [
    { driverId: 'd1', fullName: 'Tài xế A', reasons: [], warnings: [] },
  ],
) {
  get.mockImplementation((path: string) =>
    Promise.resolve(
      ok(
        path.endsWith('eligible-vehicles')
          ? [
              { vehicleId: 'v1', plate: '51C-1', kind: 'TRUCK', reasons: [], warnings: [] },
              {
                vehicleId: 'v2',
                plate: '51C-2',
                kind: 'TRUCK',
                reasons: ['OVER_CAPACITY'],
                warnings: [],
              },
              {
                vehicleId: 'v3',
                plate: '51C-3',
                kind: 'TRACTOR',
                reasons: ['OVER_CAPACITY'],
                warnings: [],
              },
              { vehicleId: 'r1', plate: '51R-1', kind: 'TRAILER', reasons: [], warnings: [] },
            ]
          : drivers,
      ),
    ),
  );
  const onDone = vi.fn();
  render(
    <QueryClientProvider client={new QueryClient()}>
      <AssignDialog tripId="t1" version={3} onClose={vi.fn()} onDone={onDone} onReload={vi.fn()} />
    </QueryClientProvider>,
  );
  return onDone;
}

describe('gán xe và tài xế (BR-07, BR-09)', () => {
  it('BR07_hiện lý do loại bằng tiếng Việt', async () => {
    renderDialog();
    await waitFor(() => {
      expect(get).toHaveBeenCalled();
    });
    fireEvent.mouseDown(screen.getByLabelText(new RegExp(DISPATCH_VI.vehicle)));
    expect(await screen.findByTitle('51C-2 (Quá tải trọng)')).toBeInTheDocument();
  });

  const preferred = {
    driverId: 'd9',
    fullName: 'Tài xế mặc định',
    reasons: [],
    warnings: [],
    defaultForVehicle: true,
  };

  it('DSP02_chọn xe thì tự chọn tài xế mặc định', async () => {
    renderDialog([preferred]);
    await pick(DISPATCH_VI.vehicle, '51C-1');
    await waitFor(() => {
      expect(screen.getByRole('button', { name: DISPATCH_VI.confirm })).toBeEnabled();
    });
  });

  it.each([
    ['nghỉ phép', { warnings: ['DRIVER_ON_LEAVE'] }],
    ['không đủ điều kiện', { reasons: ['LICENSE_EXPIRED'] }],
  ])('BR08_tài xế mặc định %s thì không chọn sẵn', async (_name, override) => {
    renderDialog([{ ...preferred, ...override }]);
    await pick(DISPATCH_VI.vehicle, '51C-1');
    await waitFor(() => {
      expect(get).toHaveBeenCalledWith('/api/v1/trips/{id}/eligible-drivers', expect.anything());
    });
    expect(screen.getByRole('button', { name: DISPATCH_VI.confirm })).toBeDisabled();
  });

  it('BR07_đầu kéo chọn được để còn chọn rơ-moóc', async () => {
    renderDialog();
    await waitFor(() => {
      expect(get).toHaveBeenCalled();
    });
    await pick(DISPATCH_VI.vehicle, '51C-3');
    expect(await screen.findByLabelText(new RegExp(DISPATCH_VI.trailer))).toBeInTheDocument();
  });

  it('BR09_cảnh báo thì hỏi xác nhận rồi gửi lại kèm acknowledgedWarnings', async () => {
    const onDone = renderDialog();
    post
      .mockResolvedValueOnce({
        error: {
          status: 409,
          code: 'WARNINGS_NOT_ACKNOWLEDGED',
          warnings: [{ field: 'driverId', code: 'DRIVER_ON_LEAVE', message: '' }],
        },
        response: new Response(null, { status: 409 }),
      })
      .mockResolvedValueOnce(ok({}));

    await pick(DISPATCH_VI.vehicle, '51C-1');
    await pick(DISPATCH_VI.driver, 'Tài xế A');
    fireEvent.click(screen.getByRole('button', { name: DISPATCH_VI.confirm }));
    expect(await screen.findByText('Tài xế đang nghỉ')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: DISPATCH_VI.acknowledge }));
    await waitFor(() => {
      expect(onDone).toHaveBeenCalled();
    });
    expect(post).toHaveBeenLastCalledWith('/api/v1/trips/{id}/assign', {
      params: { path: { id: 't1' } },
      body: {
        vehicleId: 'v1',
        driverId: 'd1',
        acknowledgedWarnings: ['DRIVER_ON_LEAVE'],
        version: 3,
      },
    });
  });
});

describe('sửa chuyến và hạn giấy tờ', () => {
  it('đổi chỗ điểm dừng và giữ nguyên ở hai đầu', () => {
    expect(swapStops(['a', 'x', 'b'], 'a', 'b')).toEqual(['b', 'x', 'a']);
    expect(swapStops(['a', 'b'], 'b', undefined)).toEqual(['a', 'b']);
  });

  it('chặn đổi chỗ điểm dừng đã hoàn tất hoặc vượt qua điểm đã hoàn tất', () => {
    const stops = [
      { status: 'DONE' as const },
      { status: 'PENDING' as const },
      { status: 'PENDING' as const },
    ];
    expect(canMoveStop(stops, 0, 1)).toBe(false);
    expect(canMoveStop(stops, 1, -1)).toBe(false);
    expect(canMoveStop(stops, 1, 1)).toBe(true);
    expect(canMoveStop(stops, 2, -1)).toBe(true);
  });

  it('khoá gỡ đơn đã có việc hoàn tất và Việt hoá tiêu đề việc cần xử lý', () => {
    const locked = lockedOrderIds({
      stops: [
        {
          tasks: [
            { orderId: 'o1', status: 'DONE' },
            { orderId: 'o2', status: 'PENDING' },
          ],
        },
      ],
    });
    expect(locked.has('o1')).toBe(true);
    expect(locked.has('o2')).toBe(false);
    expect(formatWorkItemTitle('Ngoại lệ tại điểm: SHORT')).toBe('Ngoại lệ tại điểm: Thiếu hàng');
    expect(formatWorkItemTitle('Tài xế gửi thao tác STOP_ARRIVED cho chuyến đã đổi')).toContain(
      '"Đã tới điểm"',
    );
  });

  it('BR21_phân mức theo số ngày còn lại', () => {
    expect(expiryLevel(-1).color).toBe('error');
    expect(expiryLevel(7).color).toBe('warning');
    expect(expiryLevel(8).color).toBe('gold');
  });
});

describe('ngăn kéo chuyến nháp', () => {
  const times = { plannedStartAt: '2026-12-19T01:00:00Z', plannedEndAt: '2026-12-19T05:00:00Z' };

  function renderDrawer(trip: object) {
    get.mockImplementation((path: string) =>
      Promise.resolve(
        ok(
          path === '/api/v1/trips/{id}'
            ? { id: 't1', kind: 'OWN', status: 'DRAFT', version: 1, stops: [], ...trip }
            : path === '/api/v1/dispatch-board'
              ? {
                  trips: [{ id: 't1', driverName: 'Tài xế B' }],
                  vehicles: [{ id: 'v1', plate: '51C-900.01' }],
                }
              : path === '/api/v1/reason-codes'
                ? [{ code: 'NO_VEHICLE', label: 'Không có xe' }]
                : {},
        ),
      ),
    );
    render(
      <QueryClientProvider client={new QueryClient()}>
        <PermissionsProvider permissions={['trip.dispatch']}>
          <TripDrawer tripId="t1" waitingOrders={[]} onClose={vi.fn()} onChanged={vi.fn()} />
        </PermissionsProvider>
      </QueryClientProvider>,
    );
  }
  const button = (name: string) => screen.findByRole('button', { name });

  it('DSP02_chưa có giờ dự kiến thì khoá gán và gửi, kèm nhắc nhập giờ', async () => {
    renderDrawer({});
    expect(await button(DISPATCH_VI.assign)).toBeDisabled();
    expect(await button(DISPATCH_VI.dispatch)).toBeDisabled();
    expect(screen.getByText(DISPATCH_VI.needTimeToAssign)).toBeInTheDocument();
  });

  it('DSP02_có giờ nhưng chưa gán thì gán được, chưa gửi được', async () => {
    renderDrawer(times);
    expect(await button(DISPATCH_VI.assign)).toBeEnabled();
    expect(await button(DISPATCH_VI.dispatch)).toBeDisabled();
    expect(screen.getByText(DISPATCH_VI.needAssignToSend)).toBeInTheDocument();
  });

  it('DSP02_đã gán thì hiện biển số, tài xế và gửi được; ẩn điểm đã huỷ', async () => {
    renderDrawer({
      ...times,
      vehicleId: 'v1',
      driverId: 'd1',
      stops: [
        { id: 's1', addressText: 'Kho A', status: 'PENDING' },
        { id: 's2', addressText: 'Kho đã gỡ', status: 'CANCELLED' },
      ],
    });
    expect(await screen.findByText('51C-900.01')).toBeInTheDocument();
    expect(screen.getByText(/Tài xế B/)).toBeInTheDocument();
    expect(await button(DISPATCH_VI.dispatch)).toBeEnabled();
    expect(screen.getByText('Kho A')).toBeInTheDocument();
    expect(screen.queryByText('Kho đã gỡ')).not.toBeInTheDocument();
  });

  const refused = (code: string) => ({
    error: {
      status: 409,
      code: 'WARNINGS_NOT_ACKNOWLEDGED',
      warnings: [{ field: 'driverId', code, message: '' }],
    },
    response: new Response(null, { status: 409 }),
  });
  const assigned = { ...times, vehicleId: 'v1', driverId: 'd1' };

  it('BR09_gửi bị hỏi cảnh báo thì xác nhận gửi lại chuyến, không lưu chuyến', async () => {
    post.mockResolvedValueOnce(refused('DRIVER_ON_LEAVE')).mockResolvedValueOnce(ok({}));
    renderDrawer(assigned);
    fireEvent.click(await button(DISPATCH_VI.dispatch));
    fireEvent.click(await button(DISPATCH_VI.acknowledge));

    await waitFor(() => {
      expect(post).toHaveBeenCalledTimes(2);
    });
    expect(post).toHaveBeenLastCalledWith(
      '/api/v1/trips/{id}/dispatch',
      expect.objectContaining({ body: { acknowledgedWarnings: ['DRIVER_ON_LEAVE'], version: 1 } }),
    );
    expect(put).not.toHaveBeenCalled();
  });

  it('BR09_lưu bị hỏi sau khi gửi bị hỏi thì xác nhận lưu chuyến', async () => {
    post.mockResolvedValueOnce(refused('DRIVER_ON_LEAVE'));
    put.mockResolvedValueOnce(refused('SCHEDULE_OVERLAP')).mockResolvedValueOnce(ok({}));
    renderDrawer({
      ...assigned,
      stops: [{ id: 's1', status: 'PENDING', tasks: [{ orderId: 'o1', status: 'PENDING' }] }],
    });
    fireEvent.click(await button(DISPATCH_VI.dispatch));
    await button(DISPATCH_VI.acknowledge);
    fireEvent.click(await button(DISPATCH_VI.save));
    await waitFor(() => {
      expect(put).toHaveBeenCalledTimes(1);
    });
    fireEvent.click(await button(DISPATCH_VI.acknowledge));

    await waitFor(() => {
      expect(put).toHaveBeenCalledTimes(2);
    });
    expect(put.mock.lastCall?.[1]).toMatchObject({
      body: { acknowledgedWarnings: ['SCHEDULE_OVERLAP'] },
    });
    expect(post).toHaveBeenCalledTimes(1);
  });

  it('DSP01_thu hồi chỉ gửi phiên bản', async () => {
    post.mockResolvedValueOnce(ok({}));
    renderDrawer({ ...assigned, status: 'DISPATCHED' });
    fireEvent.click(await button(DISPATCH_VI.recall));
    await waitFor(() => {
      expect(post).toHaveBeenCalledWith(
        '/api/v1/trips/{id}/recall',
        expect.objectContaining({ body: { version: 1 } }),
      );
    });
  });

  it('DEC07_huỷ chuyến còn hàng: hiện đơn trên xe, xác nhận rồi mới gửi kèm cảnh báo', async () => {
    const message = 'Đơn DH-1 còn hàng trên xe; nên chuyển chuyến thay vì huỷ';
    post
      .mockResolvedValueOnce({
        error: {
          status: 409,
          code: 'WARNINGS_NOT_ACKNOWLEDGED',
          warnings: [{ field: 'orders', code: 'CARGO_ON_BOARD', message }],
        },
        response: new Response(null, { status: 409 }),
      })
      .mockResolvedValueOnce(ok({}));
    renderDrawer({ ...times, status: 'IN_PROGRESS' });
    fireEvent.click(await button(DISPATCH_VI.cancelTrip));
    await pick(`^${DISPATCH_VI.reason}$`, 'Không có xe');
    fireEvent.click(await button(DISPATCH_VI.confirm));

    expect(await screen.findByText(message)).toBeInTheDocument();
    expect(post).toHaveBeenLastCalledWith(
      '/api/v1/trips/{id}/cancel',
      expect.objectContaining({
        body: { reasonCode: 'NO_VEHICLE', acknowledgedWarnings: [], version: 1 },
      }),
    );
    fireEvent.click(await button(DISPATCH_VI.cancelWithCargo));
    await waitFor(() => {
      expect(post).toHaveBeenCalledTimes(2);
    });
    expect(post).toHaveBeenLastCalledWith(
      '/api/v1/trips/{id}/cancel',
      expect.objectContaining({
        body: { reasonCode: 'NO_VEHICLE', acknowledgedWarnings: ['CARGO_ON_BOARD'], version: 1 },
      }),
    );
  });
});

describe('TC-007-U1 việc SOS nêu tài xế (Đ-66)', () => {
  const sos = { type: 'SOS', severity: 'CRITICAL', status: 'OPEN', title: 'Tài xế bấm SOS' };
  const openTrip = vi.fn();
  const renderItems = (items: readonly object[]) => {
    get.mockImplementation((path: string) =>
      Promise.resolve(ok(path === '/api/v1/work-items' ? { items } : { id: 'u1' })),
    );
    render(
      <QueryClientProvider client={new QueryClient()}>
        <PermissionsProvider permissions={[]}>
          <WorkItemsPanel onOpenTrip={openTrip} />
        </PermissionsProvider>
      </QueryClientProvider>,
    );
  };

  it('việc lệch dữ liệu mở được đơn và chuyến; loại chưa biết vẫn hiện tiêu đề (Đ-74)', async () => {
    renderItems([
      {
        id: 'w3',
        type: 'LOAI_MOI',
        severity: 'NORMAL',
        status: 'OPEN',
        title: 'Đơn đã huỷ mà còn việc trên chuyến',
        tripId: 't9',
        orderId: 'o9',
      },
    ]);

    expect(await screen.findByText('Đơn đã huỷ mà còn việc trên chuyến')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Mở đơn' })).toHaveAttribute('href', '/orders/o9');
    fireEvent.click(screen.getByRole('button', { name: 'Mở chuyến' }));
    expect(openTrip).toHaveBeenCalledWith('t9');
  });

  it('có tên và số gọi được', async () => {
    renderItems([{ ...sos, id: 'w1', driverName: 'Tài xế Thử', driverPhone: '+84900000000' }]);

    expect(await screen.findByText(/Tài xế Thử/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '+84900000000' })).toHaveAttribute(
      'href',
      'tel:+84900000000',
    );
  });

  it('không rõ ai bấm thì nói rõ; việc loại khác không nhắc tới tài xế', async () => {
    renderItems([
      { ...sos, id: 'w1' },
      { ...sos, id: 'w2', type: 'TRIP_UNSEEN', title: 'Chuyến chưa được xem' },
    ]);

    expect(await screen.findByText('Chuyến chưa được xem')).toBeInTheDocument();
    expect(screen.getAllByText(DISPATCH_VI.driverUnknown)).toHaveLength(1);
  });
});
