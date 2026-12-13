import { expect, test } from '@playwright/test';
import { randomUUID } from 'node:crypto';
import {
  ADMIN_PHONE,
  DISPATCHER_PHONE,
  dispatchedTrip,
  driverPhone,
  evt,
  get,
  login,
  post,
  sendEvents,
  uploadPhoto,
  type TripView,
} from './support/api';

/**
 * Luồng 6 (tab 9; BR-13, BR-06, BR-05): giao thiếu một dòng hàng; giao thất bại rồi xử lý hàng còn trên xe bằng đơn
 * trả; khách hẹn lại. Tài xế báo `TASK_ISSUE_REPORTED` (thiếu) tại điểm lấy và `TASK_FAILED` tại điểm giao; máy chủ
 * sinh việc cần xử lý, điều phối gắn hàng trả vào chuyến, đơn được hẹn lại.
 */
test('giao thiếu, giao thất bại tạo đơn trả, khách hẹn lại', async () => {
  const [admin, dispatcher, driver] = await Promise.all([
    login(ADMIN_PHONE),
    login(DISPATCHER_PHONE),
    login(driverPhone(3), 'DRIVER_PWA'),
  ]);
  const { tripId, orderId } = await dispatchedTrip(dispatcher, admin, '51C-900.23', driverPhone(3));
  const view = await get<TripView>(driver, `/api/v1/driver/trips/${tripId}`);
  const [pickup, delivery] = view.stops;
  const t0 = Date.now() - 120_000;
  const at = (s: number) => new Date(t0 + s * 1000);

  const results = await sendEvents(
    driver,
    [
      evt('TRIP_ACCEPTED', tripId, at(0)),
      evt('TRIP_STARTED', tripId, at(5), {
        odometerKm: 1000,
        odometerPhotoKey: await uploadPhoto(driver),
      }),
      evt('STOP_ARRIVED', tripId, at(10), {}, { stopId: pickup.id }),
      evt('STOP_WORK_STARTED', tripId, at(15), { handledBy: 'WAREHOUSE' }, { stopId: pickup.id }),
      evt(
        'TASK_ISSUE_REPORTED',
        tripId,
        at(20),
        {
          issueType: 'SHORT',
          reasonCode: 'COUNT_MISMATCH',
          note: 'Thiếu hai kiện',
          photoKeys: [await uploadPhoto(driver)],
          items: [{ expectedQty: 10, actualQty: 8 }],
        },
        { stopId: pickup.id, stopTaskId: pickup.tasks[0].id },
      ),
      evt('STOP_DEPARTED', tripId, at(25), {}, { stopId: pickup.id }),
      evt('STOP_ARRIVED', tripId, at(30), {}, { stopId: delivery.id }),
      evt(
        'TASK_FAILED',
        tripId,
        at(35),
        {
          reasonCode: 'WRONG_ADDRESS',
          failureParty: 'CUSTOMER',
          note: 'Sai địa chỉ',
          photoKeys: [await uploadPhoto(driver)],
        },
        { stopId: delivery.id, stopTaskId: delivery.tasks[0].id },
      ),
    ],
    randomUUID(),
  );
  expect(
    results.every((r) => r.startsWith('APPLIED')),
    JSON.stringify(results),
  ).toBe(true);

  // Việc cần xử lý sinh qua sự kiện nên chờ tối đa 20 giây: thiếu hàng (BR-13), hàng còn trên xe (BR-06)
  type Item = { id: string; type: string; title: string; tripId: string | null; version: number };
  let returnItem: Item | undefined;
  for (let attempt = 0; attempt < 20 && !returnItem; attempt += 1) {
    const page = await get(dispatcher, '/api/v1/work-items?size=200');
    // Việc STOP_ISSUE của lần giao thất bại (Đ-41); việc còn lại là của lần báo thiếu hàng
    returnItem = (page.items as Item[]).find(
      (w) => w.tripId === tripId && w.type === 'STOP_ISSUE' && w.title.includes('thất bại'),
    );
    if (!returnItem) {
      await new Promise((resolve) => setTimeout(resolve, 1000));
    }
  }
  expect(returnItem, 'có việc xử lý hàng còn trên xe').toBeDefined();

  // Điều phối gắn hàng trả vào chuyến đang chạy; việc được đóng
  const resolved = await post(dispatcher, `/api/v1/work-items/${returnItem!.id}/resolve-return`, {
    mode: 'ATTACH_TO_TRIP',
    version: returnItem!.version,
  });
  expect(resolved.status).toBe('CLOSED');

  // Khách hẹn lại điểm giao: đơn có lượt giao mới (BR-05)
  const order = await get(dispatcher, `/api/v1/orders/${orderId}`);
  const failedPoint = (order.points as { id: string; type: string; status: string }[]).find(
    (p) => p.type === 'DELIVERY',
  );
  expect(failedPoint).toBeDefined();
  const rescheduled = await post(dispatcher, `/api/v1/orders/${orderId}/reschedule`, {
    pointId: failedPoint!.id,
    reasonCode: 'RECEIVER_CLOSED',
    version: order.order.version,
  });
  expect(rescheduled.order.status).toBe('RESCHEDULED');
});
