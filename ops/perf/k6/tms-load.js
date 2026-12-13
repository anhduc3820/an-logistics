// Kiểm thử tải P17-T04 (tab 9 § Chiến lược kiểm thử, dòng Tải): 60 tài xế gửi sự kiện, 15 người dùng web,
// 30 xe gửi vị trí mỗi 15 giây, trong 1 giờ. Đạt khi p95 < 300 ms và không có lỗi.
//
// Chạy trên máy giống mức A (staging) với dữ liệu `ops/seed/run.sh --days=365`:
//   k6 run -e BASE_URL=https://staging.example.vn -e PASSWORD='<mật khẩu demo>' ops/perf/k6/tms-load.js
// Chạy thử ngắn: thêm -e DURATION=2m. Đăng nhập bị giới hạn 20 lần/phút/IP (Đ-13): trước khi chạy đặt
// TMS_SECURITY_LOGIN_RATE_LIMIT_PER_MINUTE=200 cho ứng dụng staging rồi khôi phục sau khi chạy xong.
//
// Tài khoản: tài xế giả lập +84900001001…+84900001060, Quản trị +84900000001, Điều phối +84900000002 (ops/seed).
import http from 'k6/http';
import { check, sleep } from 'k6';
import { uuidv4 } from 'https://jslib.k6.io/k6-utils/1.4.0/index.js';

const BASE = __ENV.BASE_URL || 'http://localhost:8080';
const PASSWORD = __ENV.PASSWORD || 'AnLog!2026#Demo';
const DURATION = __ENV.DURATION || '1h';
const APP_VERSION = __ENV.APP_VERSION || '1.0.0';

export const options = {
  scenarios: {
    // 60 tài xế: gửi lô sự kiện mỗi 15 giây (ca, mẫu vị trí điện thoại); một lần mở app đọc bootstrap
    drivers: { executor: 'constant-vus', vus: 60, duration: DURATION, exec: 'driver' },
    // 15 người dùng web (Điều phối, Quản trị): bảng điều phối, bản đồ đội xe, danh sách đơn
    web: { executor: 'constant-vus', vus: 15, duration: DURATION, exec: 'web' },
    // 30 xe gửi vị trí mỗi 15 giây: mỗi xe một tài xế gửi LOCATION_SAMPLES (vị trí điện thoại, ADR/tab 5)
    vehicles: { executor: 'constant-arrival-rate', rate: 2, timeUnit: '1s', duration: DURATION,
      preAllocatedVUs: 30, maxVUs: 60, exec: 'vehicle' },
  },
  thresholds: {
    http_req_duration: ['p(95)<300'],
    http_req_failed: ['rate==0'],
    checks: ['rate==1'],
  },
};

function login(phone, client) {
  const res = http.post(`${BASE}/api/v1/auth/login`, JSON.stringify({ phone, password: PASSWORD, client }), {
    headers: { 'Content-Type': 'application/json' },
    tags: { name: 'login' },
  });
  check(res, { 'login 200': (r) => r.status === 200 });
  let xsrf = res.cookies['XSRF-TOKEN'] && res.cookies['XSRF-TOKEN'][0].value;
  if (!xsrf) {
    const me = http.get(`${BASE}/api/v1/me`, { tags: { name: 'me' } });
    xsrf = me.cookies['XSRF-TOKEN'] && me.cookies['XSRF-TOKEN'][0].value;
  }
  return xsrf || '';
}

function writeHeaders(xsrf) {
  return { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': xsrf, 'X-App-Version': APP_VERSION };
}

function driverPhone(index) {
  return `+84900001${String(index).padStart(3, '0')}`;
}

// mỗi VU giữ phiên (cookie jar riêng) và token CSRF trong biến toàn cục của VU
let xsrfToken = '';
let deviceId = '';

export function driver() {
  if (!xsrfToken) {
    xsrfToken = login(driverPhone(((__VU - 1) % 60) + 1), 'DRIVER_PWA');
    deviceId = uuidv4();
    const boot = http.get(`${BASE}/api/v1/driver/bootstrap`, { tags: { name: 'driver_bootstrap' } });
    check(boot, { 'bootstrap 200': (r) => r.status === 200 });
  }
  const trips = http.get(`${BASE}/api/v1/driver/trips`, { tags: { name: 'driver_trips' } });
  check(trips, { 'trips 200': (r) => r.status === 200 });

  // sự kiện kết thúc ca không điều kiện: kết quả APPLIED hoặc DUPLICATE đều hợp lệ, đo đường ghi của lô sự kiện
  const body = JSON.stringify({
    deviceId,
    events: [
      { eventId: uuidv4(), type: 'SHIFT_ENDED', deviceTime: new Date().toISOString(), appVersion: APP_VERSION, payload: {} },
    ],
  });
  const res = http.post(`${BASE}/api/v1/driver/events:batch`, body, {
    headers: writeHeaders(xsrfToken),
    tags: { name: 'driver_events_batch' },
  });
  check(res, { 'events 200': (r) => r.status === 200 });
  sleep(15);
}

let webXsrf = '';

export function web() {
  if (!webXsrf) {
    webXsrf = login(__VU % 2 === 0 ? '+84900000002' : '+84900000001', 'WEB');
  }
  const today = new Date().toISOString().slice(0, 10);
  for (const [name, path] of [
    ['dispatch_board', `/api/v1/dispatch-board?date=${today}`],
    ['fleet_map', '/api/v1/fleet-map'],
    ['orders_list', '/api/v1/orders?limit=50'],
  ]) {
    const res = http.get(`${BASE}${path}`, { tags: { name } });
    check(res, { [`${name} 200`]: (r) => r.status === 200 });
    sleep(2);
  }
  sleep(10);
}

let vehicleXsrf = '';
let vehicleDevice = '';

export function vehicle() {
  if (!vehicleXsrf) {
    vehicleXsrf = login(driverPhone(((__VU - 1) % 30) + 1), 'DRIVER_PWA');
    vehicleDevice = uuidv4();
  }
  const now = Date.now();
  const points = [0, 1, 2].map((i) => ({
    t: new Date(now - i * 5000).toISOString(),
    lat: 10.8 + Math.random() * 0.1,
    lon: 106.6 + Math.random() * 0.1,
    accuracyM: 12,
  }));
  const res = http.post(
    `${BASE}/api/v1/driver/events:batch`,
    JSON.stringify({
      deviceId: vehicleDevice,
      events: [
        { eventId: uuidv4(), type: 'LOCATION_SAMPLES', deviceTime: new Date().toISOString(), appVersion: APP_VERSION, payload: { points } },
      ],
    }),
    { headers: writeHeaders(vehicleXsrf), tags: { name: 'vehicle_location_samples' } },
  );
  // ngoài ca hoặc chưa đồng ý thì REJECTED nhưng vẫn là HTTP 200; chỉ HTTP lỗi mới tính là lỗi tải
  check(res, { 'location 200': (r) => r.status === 200 });
}
