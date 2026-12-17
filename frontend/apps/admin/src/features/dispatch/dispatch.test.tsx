import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();
const post = vi.fn();

vi.mock('../../lib/api', () => ({
  api: {
    GET: (...args: unknown[]) => get(...args) as unknown,
    POST: (...args: unknown[]) => post(...args) as unknown,
  },
}));

import { expiryLevel } from '../fleet/ExpiringDocumentsPage';
import { AssignDialog } from './AssignDialog';
import { canMoveStop, lockedOrderIds, moveStop } from './tripEdit';
import { DISPATCH_VI } from './vi';
import { formatWorkItemTitle } from './workItemText';

afterEach(() => {
  cleanup();
  get.mockReset();
  post.mockReset();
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
    expect(moveStop(['a', 'b', 'c'], 1, -1)).toEqual(['b', 'a', 'c']);
    expect(moveStop(['a', 'b', 'c'], 2, 1)).toEqual(['a', 'b', 'c']);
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
