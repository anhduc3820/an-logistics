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

import { BackfillDialog } from './BackfillDialog';
import {
  buildEvents,
  EMPTY_DRAFT,
  EMPTY_STOP,
  EMPTY_TASK,
  stableIds,
  stopsMissingHandledBy,
} from './backfillForm';
import type { TripDetail } from './tripEdit';
import { DISPATCH_VI } from './vi';

const VI = DISPATCH_VI.backfillForm;

const trip: TripDetail = {
  id: 't1',
  kind: 'OUTSOURCED',
  status: 'IN_PROGRESS',
  stops: [{ id: 's1', addressText: 'Kho', tasks: [{ id: 'k1', status: 'PENDING' }] }],
};

afterEach(() => {
  cleanup();
  get.mockReset();
  post.mockReset();
});

describe('nhập bù (BR-18)', () => {
  it('BR18_formBlocksSubmitWithoutReasonOrPhoto', async () => {
    get.mockResolvedValue({ data: [], response: new Response(null, { status: 200 }) });
    render(
      <QueryClientProvider client={new QueryClient()}>
        <BackfillDialog trip={trip} companyId="c1" onClose={vi.fn()} onDone={vi.fn()} />
      </QueryClientProvider>,
    );
    fireEvent.change(screen.getByLabelText(VI.arrivedAt), {
      target: { value: '2026-12-10T08:00' },
    });
    const submit = screen.getByRole('button', { name: VI.submit });
    // chuyến thuê ngoài đã chọn sẵn lý do, còn thiếu ảnh
    expect(submit).toBeDisabled();

    fireEvent.change(screen.getByLabelText(VI.documents), {
      target: { files: [new File(['x'], 'a.jpg', { type: 'image/jpeg' })] },
    });
    await waitFor(() => {
      expect(submit).toBeEnabled();
    });
    expect(post).not.toHaveBeenCalled();
  });

  it('BR18_backfillRequiresHandledBy', () => {
    const tasks = { k1: { ...EMPTY_TASK, at: '2026-12-10T09:30' } };
    const started = { ...EMPTY_STOP, workStartedAt: '2026-12-10T09:00' };

    expect(stopsMissingHandledBy(trip, { ...EMPTY_DRAFT, tasks })).toEqual(new Set(['s1']));
    expect(stopsMissingHandledBy(trip, { ...EMPTY_DRAFT, tasks, stops: { s1: started } })).toEqual(
      new Set(['s1']),
    );
    expect(
      stopsMissingHandledBy(trip, {
        ...EMPTY_DRAFT,
        tasks,
        stops: { s1: { ...started, handledBy: 'HIRED' } },
      }),
    ).toEqual(new Set());
    expect(
      stopsMissingHandledBy(trip, {
        ...EMPTY_DRAFT,
        tasks: { k1: { ...tasks.k1, result: 'FAILED' } },
      }),
    ).toEqual(new Set());
  });

  it('BR15_gửi lại giữ nguyên eventId của từng mốc', () => {
    const idFor = stableIds();
    const draft = { ...EMPTY_DRAFT, tasks: { k1: { ...EMPTY_TASK, at: '2026-12-10T09:30' } } };

    expect(buildEvents(trip, draft, idFor)[0]?.eventId).toBe(
      buildEvents(trip, draft, idFor)[0]?.eventId,
    );
  });

  it('BR18_chỉ mốc có giờ mới thành sự kiện, theo giờ Việt Nam', () => {
    const events = buildEvents(trip, {
      ...EMPTY_DRAFT,
      tasks: { k1: { ...EMPTY_TASK, at: '2026-12-10T09:30', recipientName: ' Chị Sáu ' } },
    });

    expect(events).toHaveLength(1);
    expect(events[0]).toMatchObject({
      type: 'TASK_COMPLETED',
      stopId: 's1',
      stopTaskId: 'k1',
      deviceTime: '2026-12-10T02:30:00.000Z',
      payload: { recipientName: 'Chị Sáu', paperworkCollected: false },
    });
  });

  it('BR33_số pallet giao và vỏ thu về đi trong sự kiện, số sai bị bỏ', () => {
    const events = buildEvents(trip, {
      ...EMPTY_DRAFT,
      tasks: {
        k1: { ...EMPTY_TASK, at: '2026-12-10T09:30', palletsDelivered: '12', palletsReturned: '0' },
      },
    });
    expect(events[0]?.payload).toMatchObject({ palletsDelivered: 12, palletsReturned: 0 });

    const invalid = buildEvents(trip, {
      ...EMPTY_DRAFT,
      tasks: {
        k1: { ...EMPTY_TASK, at: '2026-12-10T09:30', palletsDelivered: '-1', palletsReturned: 'x' },
      },
    });
    expect(invalid[0]?.payload).not.toHaveProperty('palletsDelivered');
    expect(invalid[0]?.payload).not.toHaveProperty('palletsReturned');
  });
});
