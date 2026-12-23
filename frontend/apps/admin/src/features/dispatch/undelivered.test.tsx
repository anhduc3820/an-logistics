import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { PermissionsProvider } from '@tms/ui';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

const get = vi.fn();
const post = vi.fn();

vi.mock('../../lib/api', () => ({
  api: {
    GET: (...args: unknown[]) => get(...args) as unknown,
    POST: (...args: unknown[]) => post(...args) as unknown,
  },
}));

import {
  buildEvents,
  draftFromEvent,
  EMPTY_STOP,
  EMPTY_TASK,
  fitsTrip,
  stableIds,
  stopsMissingHandledBy,
  type UndeliveredEvent,
} from './backfillForm';
import type { TripDetail } from './tripEdit';
import { DISPATCH_VI } from './vi';
import { WorkItemsPanel } from './WorkItemsPanel';

const VI = DISPATCH_VI.undelivered;
const FORM = DISPATCH_VI.backfillForm;
const PHOTO = 'proofs/c1/2026/12/anh-1.jpg';
const LOST = 'proofs/c1/2026/12/anh-2.jpg';

const trip: TripDetail = {
  id: 't1',
  kind: 'OWN',
  status: 'IN_PROGRESS',
  stops: [
    {
      id: 's1',
      addressText: 'Kho Bình Tân',
      handledBy: 'WAREHOUSE',
      tasks: [{ id: 'k1', status: 'PENDING' }],
    },
  ],
};

const completed: UndeliveredEvent = {
  id: 'ev-1',
  type: 'TASK_COMPLETED',
  tripId: 't1',
  stopId: 's1',
  stopTaskId: 'k1',
  deviceTime: '2026-12-10T02:30:45.123Z',
  receivedAt: '2026-12-10T03:00:00Z',
  reasonCode: 'PROOF_REQUIRED',
  payload: {
    recipientName: 'Người nhận mẫu',
    paperworkCollected: true,
    palletsDelivered: 4,
    photoKeys: [PHOTO, LOST],
  },
  photos: [
    { key: PHOTO, kind: 'PHOTO', checked: true, uploaded: true, usableAsDocument: true },
    { key: LOST, kind: 'PHOTO', checked: true, uploaded: false, usableAsDocument: false },
  ],
  canEnter: true,
  resolution: 'OPEN',
  version: 2,
};

const issue: UndeliveredEvent = {
  ...completed,
  type: 'TASK_ISSUE_REPORTED',
  payload: {
    issueType: 'SHORT',
    reasonCode: 'SHORT_LOADED',
    items: [{ orderItemId: 'i1', expectedQty: 10, actualQty: 8 }],
    paperworkCollected: true,
    photoKeys: [PHOTO],
  },
};

const ok = (data: unknown, status = 200) => ({ data, response: new Response(null, { status }) });

function renderPanel(event: UndeliveredEvent, tripDetail: TripDetail = trip) {
  get.mockImplementation((path: string) =>
    Promise.resolve(
      ok(
        {
          '/api/v1/me': {
            id: 'u1',
            companyId: 'c1',
            permissions: ['workitem.handle', 'trip.backfill'],
          },
          '/api/v1/work-items': {
            items: [
              {
                id: 'w1',
                type: 'DATA_ANOMALY',
                severity: 'NORMAL',
                status: 'OPEN',
                title: 'Thao tác của tài xế chưa vào được hệ thống',
                sourceRefType: 'UndeliveredEvent',
                sourceRefId: 'ev-1',
                version: 0,
              },
              {
                id: 'w2',
                type: 'DATA_ANOMALY',
                severity: 'NORMAL',
                status: 'OPEN',
                title: 'Việc khác',
                version: 0,
              },
            ],
          },
          '/api/v1/undelivered-events/{id}': event,
          '/api/v1/trips/{id}': tripDetail,
          '/api/v1/reason-codes': [
            { code: 'NO_PHONE', groupCode: 'BACKFILL', label: 'Không có điện thoại' },
          ],
        }[path] ?? [],
      ),
    ),
  );
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <PermissionsProvider permissions={['workitem.handle', 'trip.backfill']}>
        <WorkItemsPanel />
      </PermissionsProvider>
    </QueryClientProvider>,
  );
}

const open = async () => {
  fireEvent.click(await screen.findByRole('button', { name: VI.open }));
  return screen.findByRole('dialog', { name: VI.title });
};

afterEach(() => {
  cleanup();
  get.mockReset();
  post.mockReset();
});

describe('thao tác điện thoại không gửi được (EP-004-T04, Đ-62)', () => {
  it('TC-104-U1 hiện thao tác, giờ, điểm, lý do; việc này không có nút đóng chung', async () => {
    renderPanel(completed);
    const dialog = await open();

    expect(await within(dialog).findByText('Kho Bình Tân')).toBeInTheDocument();
    expect(within(dialog).getByText('Hoàn thành việc')).toBeInTheDocument();
    expect(within(dialog).getByText('10/12/2026 09:30')).toBeInTheDocument();
    expect(within(dialog).getByText(/bằng chứng bắt buộc/)).toBeInTheDocument();
    // chỉ việc thường còn nút đóng
    expect(
      screen.getAllByRole('button', { name: DISPATCH_VI.closeItem, hidden: true }),
    ).toHaveLength(1);
  });

  it('TC-104-U1 bỏ qua phải có ghi chú, gửi đúng phiên bản', async () => {
    renderPanel(completed);
    const dialog = await open();
    const dismiss = await within(dialog).findByRole('button', { name: VI.dismiss });
    expect(dismiss).toBeDisabled();

    post.mockResolvedValue({ response: new Response(null, { status: 204 }) });
    fireEvent.change(within(dialog).getByLabelText(VI.note), { target: { value: ' Bấm nhầm ' } });
    fireEvent.click(dismiss);

    await waitFor(() => {
      expect(post).toHaveBeenCalledWith('/api/v1/undelivered-events/{id}/resolve', {
        params: { path: { id: 'ev-1' } },
        body: { resolution: 'DISMISSED', note: 'Bấm nhầm', version: 2 },
      });
    });
  });

  it('TC-104-U1 sự kiện không có chuyến và điểm vẫn xem và bỏ qua được, không nhập bù được', async () => {
    renderPanel({
      id: 'ev-1',
      type: 'SHIFT_ENDED',
      receivedAt: '2026-12-10T03:00:00Z',
      reasonCode: 'HTTP_500',
      payload: { note: 'ghi chú của tài xế' },
      photos: [],
      canEnter: false,
      resolution: 'OPEN',
      version: 0,
    });
    const dialog = await open();

    expect(await within(dialog).findByText('Kết thúc ca')).toBeInTheDocument();
    expect(within(dialog).getByText('ghi chú của tài xế')).toBeInTheDocument();
    expect(within(dialog).queryByRole('button', { name: VI.enter })).toBeNull();
    expect(within(dialog).getByRole('button', { name: VI.dismiss })).toBeInTheDocument();
  });

  it('TC-104-U1 điểm không còn trong chuyến thì chỉ bỏ qua được', async () => {
    renderPanel(completed, { ...trip, stops: [] });
    const dialog = await open();

    expect(await within(dialog).findByText(VI.notInTrip)).toBeInTheDocument();
    expect(within(dialog).queryByRole('button', { name: VI.enter })).toBeNull();
    expect(fitsTrip(trip, completed)).toBe(true);
  });

  it('kho ảnh lỗi: nói là chưa kiểm được, không báo thiếu ảnh, vẫn bỏ qua và nhập bù được', async () => {
    renderPanel({
      ...completed,
      photos: [
        { key: LOST, kind: 'PHOTO', checked: false, uploaded: false, usableAsDocument: false },
      ],
    });
    const dialog = await open();

    expect(await within(dialog).findByText(VI.photosUnchecked)).toBeInTheDocument();
    expect(within(dialog).queryByText(VI.photosMissing)).toBeNull();
    expect(within(dialog).getByRole('button', { name: VI.dismiss })).toBeInTheDocument();
    fireEvent.click(await within(dialog).findByRole('button', { name: VI.enter }));
    expect(await screen.findByLabelText(DISPATCH_VI.backfillForm.reason)).toBeInTheDocument();
    expect(screen.getByText(VI.photosUnchecked)).toBeInTheDocument();
  });

  it('TC-104-U2 BR15_gửi đúng mã gốc và ảnh đã lên kho, nêu tên ảnh thiếu', async () => {
    renderPanel(completed);
    const dialog = await open();
    expect(await within(dialog).findByText(/anh-2\.jpg/)).toBeInTheDocument();
    fireEvent.click(await within(dialog).findByRole('button', { name: VI.enter }));

    const form = await screen.findByRole('dialog', { name: FORM.title });
    expect(within(form).getByText(/anh-2\.jpg/)).toBeInTheDocument();
    expect(within(form).getByLabelText(/anh-1\.jpg/)).toBeChecked();
    expect(within(form).getByLabelText(FORM.recipientName)).toHaveValue('Người nhận mẫu');
    const submit = within(form).getByRole('button', { name: FORM.submit });
    expect(submit).toBeDisabled();
    fireEvent.mouseDown(within(form).getByLabelText(FORM.reason));
    fireEvent.click(await screen.findByTitle('Không có điện thoại'));

    post.mockResolvedValue(ok({ results: [{ eventId: 'ev-1', result: 'APPLIED' }] }));
    await waitFor(() => {
      expect(submit).toBeEnabled();
    });
    fireEvent.click(submit);
    await waitFor(() => {
      expect(post).toHaveBeenCalledTimes(1);
    });
    expect(post).toHaveBeenCalledWith('/api/v1/trips/{id}/backfill-events', {
      params: { path: { id: 't1' } },
      body: {
        reasonCode: 'NO_PHONE',
        documentPhotoKeys: [PHOTO],
        events: [
          expect.objectContaining({
            eventId: 'ev-1',
            type: 'TASK_COMPLETED',
            deviceTime: '2026-12-10T02:30:45.123Z',
          }),
        ],
      },
    });
  });

  it('BR15_sửa giờ hoặc kết quả vẫn giữ mã gốc', () => {
    const ids = stableIds(completed);
    const draft = draftFromEvent(completed);
    const failed = {
      ...draft,
      tasks: {
        k1: { ...EMPTY_TASK, at: '2026-12-10T09:31', result: 'FAILED' as const, reasonCode: 'X' },
      },
    };

    expect(buildEvents(trip, failed, ids, completed)).toEqual([
      {
        eventId: 'ev-1',
        type: 'TASK_FAILED',
        stopId: 's1',
        stopTaskId: 'k1',
        deviceTime: '2026-12-10T02:31:00.000Z',
        payload: { reasonCode: 'X', failureParty: undefined },
      },
    ]);
  });

  it('nội dung người nhập không sửa được trên màn hình vẫn đi cùng sự kiện, ô đã xoá thì không', () => {
    const event: UndeliveredEvent = {
      ...completed,
      type: 'TASK_FAILED',
      payload: {
        reasonCode: 'OTHER',
        failureParty: 'CUSTOMER',
        note: 'cửa khoá',
        recipientName: 'A',
      },
    };
    const draft = draftFromEvent(event);
    const cleared = {
      ...draft,
      tasks: { k1: { ...(draft.tasks['k1'] ?? EMPTY_TASK), recipientName: '' } },
    };

    expect(buildEvents(trip, cleared, stableIds(event), event)[0]?.payload).toEqual({
      reasonCode: 'OTHER',
      failureParty: 'CUSTOMER',
      note: 'cửa khoá',
    });
  });

  it.each([
    ['TRIP_STARTED', { odometerKm: 12000.5 }, { odometerKm: '12000.5' }],
    ['TRIP_COMPLETED', { odometerKm: '12100' }, { odometerKm: '12100' }],
    ['STOP_ARRIVED', {}, {}],
    ['STOP_WORK_STARTED', { handledBy: 'HIRED' }, { handledBy: 'HIRED' }],
    ['STOP_SKIPPED', { reasonCode: 'CLOSED' }, { reasonCode: 'CLOSED' }],
    ['STOP_DEPARTED', {}, {}],
  ])('điền sẵn %s', (type, payload, sent) => {
    const event: UndeliveredEvent = { ...completed, type, payload };
    delete event.stopTaskId;
    if (type.startsWith('TRIP')) {
      delete event.stopId;
    }

    const events = buildEvents(trip, draftFromEvent(event), stableIds(event), event);

    expect(events).toHaveLength(1);
    expect(events[0]).toMatchObject({ eventId: 'ev-1', type, deviceTime: completed.deviceTime });
    expect(events[0]?.payload).toEqual(sent);
  });

  it('TC-104-U3 báo ngoại lệ: giữ nguyên loại, số lượng, giờ; điểm chưa có người bốc dỡ thì hỏi', () => {
    const draft = draftFromEvent(issue);

    expect(buildEvents(trip, draft, stableIds(issue), issue)).toEqual([
      {
        eventId: 'ev-1',
        type: 'TASK_ISSUE_REPORTED',
        stopId: 's1',
        stopTaskId: 'k1',
        deviceTime: '2026-12-10T02:30:45.123Z',
        payload: issue.payload,
      },
    ]);
    const without: TripDetail = {
      ...trip,
      stops: [{ id: 's1', tasks: [{ id: 'k1', status: 'PENDING' }] }],
    };
    expect(stopsMissingHandledBy(trip, draft)).toEqual(new Set());
    expect(stopsMissingHandledBy(without, draft)).toEqual(new Set(['s1']));
    const answered = {
      ...draft,
      stops: {
        s1: { ...EMPTY_STOP, workStartedAt: '2026-12-10T09:00', handledBy: 'HIRED' as const },
      },
    };
    expect(stopsMissingHandledBy(without, answered)).toEqual(new Set());
  });

  it('TC-104-U3 biểu mẫu hiện loại ngoại lệ và số lượng, tên người nhận sửa được', async () => {
    renderPanel(issue);
    const dialog = await open();
    fireEvent.click(await within(dialog).findByRole('button', { name: VI.enter }));
    const form = await screen.findByRole('dialog', { name: FORM.title });

    expect(within(form).getByText(/Thiếu hàng/)).toBeInTheDocument();
    expect(within(form).getByText(/8 \/ 10/)).toBeInTheDocument();
    expect(within(form).queryByLabelText(FORM.result)).toBeNull();
    fireEvent.change(within(form).getByLabelText(FORM.recipientName), { target: { value: 'B' } });
    expect(within(form).getByLabelText(FORM.recipientName)).toHaveValue('B');
  });

  it('đã xử lý rồi thì chỉ báo kết quả', async () => {
    renderPanel({ ...completed, canEnter: false, resolution: 'ENTERED' });
    const dialog = await open();

    expect(await within(dialog).findByText(VI.resolved)).toBeInTheDocument();
    expect(within(dialog).queryByRole('button', { name: VI.dismiss })).toBeNull();
  });
});
