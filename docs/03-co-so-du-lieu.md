# 3. Cơ sở dữ liệu

Một cơ sở dữ liệu PostgreSQL 18 + PostGIS 3.6, **mỗi phân hệ một schema**, mọi thay đổi cấu trúc qua Flyway. Thiết kế đủ cho đơn nhiều điểm, chuyến nhiều ngày, rơ-moóc, dòng hàng và nhiều công ty ngay từ đầu, dù giao diện giai đoạn 1 chỉ dùng một phần.

## Quy ước

| Hạng mục | Quy ước |
| --- | --- |
| Schema | Trùng tên phân hệ: `shared`, `identity`, `audit`, `settings`, `notification`, `masterdata`, `fleet`, `ordering`, `dispatch`, `execution`, `tracking`, `documents`, `settlement`, `reporting`. Riêng phân hệ `order` dùng schema `ordering` vì `order` là từ khoá SQL |
| Tên bảng, cột | snake_case, bảng số nhiều (`orders`, `stop_tasks`); khoá ngoại `<bảng số ít>_id` |
| Khoá chính | `id uuid`, sinh UUIDv7 ở ứng dụng (có thứ tự thời gian, không lộ số lượng); mặc định `uuidv7()` của PostgreSQL 18 khi chèn tay. Riêng `driver_events.id` là mã do điện thoại tạo |
| Mã hiển thị | Cột `code` riêng cho người dùng đọc: `DH-2611-00123` (đơn), `CX-2611-00045` (chuyến); duy nhất theo `company_id`; đếm lại theo tháng bằng bảng `shared.code_counters` (sequence của PostgreSQL không tự đếm lại theo tháng) |
| Cột bắt buộc | `company_id`, `created_at`, `created_by`, `updated_at`, `updated_by`, `version` trên mọi bảng nghiệp vụ có thể sửa. Bảng chỉ ghi thêm (sự kiện, vị trí, nhật ký) không có `updated_*`, `version`. Bảng của thư viện (`casbin_rule`, `shedlock`, `spring_session*`, `event_publication`, `flyway_schema_history`) theo cấu trúc của thư viện |
| Thời gian | `timestamptz`, lưu UTC. Ngày nghiệp vụ (ngày kỳ, ngày hết hạn giấy tờ) dùng `date` theo giờ Việt Nam. Không dùng `timestamp` không múi giờ |
| Liệt kê | `text` kèm `CHECK (... IN (...))`, không dùng kiểu `enum` của PostgreSQL (khó đổi khi thêm giá trị) |
| Số đo | `numeric(12,2)` kg, `numeric(12,3)` m³, `numeric(10,1)` km; không dùng `float` cho số liệu đối soát |
| Toạ độ | `geography(Point, 4326)` cột `geo`; đo khoảng cách bằng mét |
| Xoá | Danh mục dùng `archived_at` (ẩn, không xoá). Dữ liệu giao dịch không bao giờ bị xoá, chỉ chuyển trạng thái |
| Khoá ngoại | Có khoá ngoại trong cùng schema. Tham chiếu sang schema khác chỉ là cột `uuid`, kiểm tra qua API của phân hệ kia; nhờ vậy tách phân hệ sau này không vướng ràng buộc |
| JSONB | Chỉ cho dữ liệu không truy vấn theo cột: nội dung sự kiện, ảnh chụp dòng bảng kê đã chốt, giá trị trước/sau trong nhật ký |

## Quan hệ các bảng vận hành

*Quan hệ bảng vận hành · 11 bảng*

```mermaid
erDiagram
  orders ||--o{ order_points : "có điểm lấy/giao"
  orders ||--o{ order_items : "có dòng hàng (tuỳ chọn)"
  orders |o--o{ orders : "đơn cha / đơn trả hàng"
  order_points ||--o| stop_tasks : "tối đa một việc còn hiệu lực"
  trips ||--o{ stops : "có điểm dừng theo seq"
  stops ||--o{ stop_tasks : "có việc tại điểm"
  trips |o--o{ trips : "chuyển từ chuyến gốc"
  trips ||--o{ driver_events : "nhận sự kiện tài xế"
  driver_events ||--o{ proofs : "sinh bằng chứng"
  driver_events ||--o{ stop_issues : "sinh ngoại lệ"
  driver_events ||--o{ incidents : "sinh sự cố"
  trips ||--o{ work_items : "sinh việc cần xử lý"
```

Cột giữa là trục chính: đơn sinh ra các điểm cần lấy/giao, điều phối đặt mỗi điểm vào đúng một việc của một điểm dừng, tài xế ghi sự kiện và bằng chứng vào điểm dừng đó. Quan hệ giữa các schema khác nhau (ví dụ `stop_tasks.order_point_id`) chỉ là cột `uuid`, không có khoá ngoại.

## Bảng chính (DDL tham chiếu)

DDL dưới đây là bản thiết kế; migration thật viết theo đúng cấu trúc này và cập nhật lại tab khi đổi. `<cột chung>` thay cho khối cột bắt buộc:

```sql
id uuid primary key default uuidv7(),
company_id uuid not null,
created_at timestamptz not null default now(), created_by uuid,
updated_at timestamptz not null default now(), updated_by uuid,
version bigint not null default 0
```

### Đơn hàng (`ordering`)

```sql
create table ordering.orders (
  <cột chung>,
  branch_id uuid,
  code text not null,
  type text not null check (type in ('DELIVERY','RETURN','TRANSFER')),
  customer_id uuid not null,            -- masterdata.customers
  contract_id uuid,                     -- masterdata.contracts, không bắt buộc
  customer_ref text,                    -- PO, số phiếu xuất kho của khách
  source_channel text not null check (source_channel in ('PHONE','ZALO','WECHAT','EMAIL','OTHER')),  -- WECHAT: Đ-48
  requested_by text, requested_at timestamptz,
  required_vehicle_type_id uuid, required_body_type text,
  cargo_description text,               -- tên, loại hàng; in trên giấy vận tải (Đ-18)
  total_weight_kg numeric(12,2), total_volume_m3 numeric(12,3),
  total_packages int, total_pallets int,
  paperwork_required boolean not null default false,
  paperwork_return_required boolean not null default false,  -- chép từ khách lúc tạo đơn (Đ-24)
  status text not null default 'UNASSIGNED' check (status in
    ('UNASSIGNED','RESCHEDULED','ASSIGNED','PICKING_UP','IN_TRANSIT','PARTIALLY_DONE',
     'FAILED','DONE_WITH_ISSUES','DONE','CANCELLED')),      -- tính tự động (tab 2)
  parent_order_id uuid references ordering.orders(id),
  return_of_order_id uuid references ordering.orders(id),
  cancelled_at timestamptz, cancel_reason_code text, late_cancel boolean not null default false,
  notes text,
  unique (company_id, code)
);

create table ordering.order_points (
  <cột chung>,
  order_id uuid not null references ordering.orders(id),
  seq smallint not null,
  type text not null check (type in ('PICKUP','DELIVERY')),
  attempt_no smallint not null default 1,
  previous_point_id uuid references ordering.order_points(id),  -- lượt trước khi hẹn lại
  party_id uuid, location_id uuid,      -- masterdata
  address_text text, geo geography(Point,4326),
  contact_name text, contact_phone text,
  stop_task_changed_at timestamptz,   -- occurredAt của StopTaskChanged đã áp dụng; sự kiện cũ hơn bị bỏ qua (Đ-37)
  window_from timestamptz, window_to timestamptz,
  status text not null default 'UNPLANNED' check (status in
    ('UNPLANNED','PLANNED','IN_PROGRESS','DONE','DONE_WITH_ISSUES','FAILED','CANCELLED')),
                                        -- bản chép từ StopTaskChanged (Đ-29); order không đọc dispatch
  trip_id uuid,                         -- chuyến đang giữ việc của điểm này (chép từ StopTaskChanged)
  failure_party text check (failure_party in ('COMPANY','CUSTOMER','OTHER')),
  check (window_from is null or window_to is null or window_from < window_to),
  unique (order_id, seq, attempt_no)
);

create table ordering.order_items (
  <cột chung>,
  order_id uuid not null references ordering.orders(id),
  seq smallint not null,
  sku text, name text not null, unit text not null,
  quantity numeric(12,3) not null check (quantity > 0),
  weight_kg numeric(12,2), volume_m3 numeric(12,3),
  archived_at timestamptz               -- dòng bị gỡ khi sửa đơn, không xoá (Đ-35)
);
```

### Điều phối (`dispatch`)

```sql
create table dispatch.trips (
  <cột chung>,
  branch_id uuid,
  code text not null,
  kind text not null check (kind in ('OWN','OUTSOURCED')),
  status text not null default 'DRAFT' check (status in
    ('DRAFT','DISPATCHED','ACCEPTED','IN_PROGRESS','TRANSFERRED','COMPLETED','CANCELLED')),
  vehicle_id uuid, trailer_id uuid, driver_id uuid,          -- fleet
  driver_user_id uuid,                                       -- chép từ fleet.drivers.user_id lúc gán; AccessScope BR-19 lọc theo cột này (Đ-27)
  carrier_id uuid, carrier_plate text,                       -- masterdata, xe thuê ngoài
  carrier_driver_name text, carrier_driver_phone text,
  planned_start_at timestamptz, planned_end_at timestamptz,
  dispatched_at timestamptz, first_seen_at timestamptz, accepted_at timestamptz,
  started_at timestamptz, completed_at timestamptz, cancelled_at timestamptz,
  late_cancel boolean not null default false,
  odometer_start_km numeric(10,1), odometer_end_km numeric(10,1),
  transferred_from_trip_id uuid references dispatch.trips(id),
  notes text,
  waybill_version int not null default 1,                    -- số phiên bản giấy vận tải, tăng khi xe, tài xế hoặc điểm đổi (Đ-18, Đ-37)
  unique (company_id, code),
  check ((kind = 'OWN' and carrier_id is null) or (kind = 'OUTSOURCED' and driver_id is null))
);

create table dispatch.stops (
  <cột chung>,
  trip_id uuid not null references dispatch.trips(id),
  seq smallint not null,
  actual_seq smallint,                                       -- thứ tự thực tế khi tài xế đổi thứ tự, giữ seq kế hoạch (Đ-39)
  location_id uuid, address_text text, geo geography(Point,4326),
  geofence_radius_m int,
  status text not null default 'PENDING' check (status in
    ('PENDING','EN_ROUTE','ARRIVED','IN_SERVICE','DONE','DONE_WITH_ISSUES',
     'FAILED','SKIPPED','CANCELLED','TRANSFERRED')),          -- TRANSFERRED: Đ-04
  arrived_at timestamptz, work_started_at timestamptz, done_at timestamptz, departed_at timestamptz,
  handled_by text check (handled_by in ('DRIVER','WAREHOUSE','HIRED')),
  geofence_mismatch boolean not null default false,
  backfilled boolean not null default false,
  skip_reason_code text
);

create table dispatch.stop_tasks (
  <cột chung>,
  stop_id uuid not null references dispatch.stops(id),
  order_id uuid not null, order_point_id uuid not null,      -- ordering
  status text not null default 'PENDING' check (status in
    ('PENDING','DONE','DONE_WITH_ISSUES','FAILED','CANCELLED','TRANSFERRED')),
  completed_at timestamptz, recipient_name text,
  backfilled boolean not null default false,
  -- yêu cầu bằng chứng chép từ khách lúc gửi chuyến (Đ-24)
  required_photos smallint not null default 0,
  signature_required boolean not null default false,
  document_photo_required boolean not null default false,
  recipient_name_required boolean not null default false,
  paperwork_collect_required boolean not null default false,
  origin_event_id uuid,  -- việc lấy tự DONE của đơn trả gắn vào chuyến (Đ-17)
  pallet_return_required boolean not null default false,  -- chép lúc gửi chuyến (Đ-50)
  pallets_delivered int, pallets_returned int,            -- Đ-50
  photo_retention_months smallint                         -- chép lúc gửi chuyến (Đ-51)
);
-- mỗi điểm của đơn chỉ có một việc đang hiệu lực
create unique index uq_stop_tasks_active on dispatch.stop_tasks (order_point_id)
  where status not in ('CANCELLED','TRANSFERRED');

create table dispatch.work_items (
  <cột chung>,
  type text not null check (type in ('STOP_ISSUE','INCIDENT','SOS','SYNC_CONFLICT',
        'DATA_ANOMALY','TRIP_UNSEEN','EDIT_APPROVAL',
        'TRIP_NOT_ACCEPTED','TRIP_NOT_STARTED','STOP_LATE','DRIVER_UNAVAILABLE')),  -- bốn loại cuối: Đ-74
  severity text not null check (severity in ('LOW','NORMAL','HIGH','CRITICAL')),
  status text not null default 'OPEN' check (status in ('OPEN','IN_PROGRESS','CLOSED')),
  title text not null,
  trip_id uuid, stop_id uuid, order_id uuid,
  source_ref_type text, source_ref_id uuid,     -- vd. 'StopIssue', id
  stop_task_id uuid, issue_type text,           -- việc và loại ngoại lệ (Đ-41); trống khi huỷ muộn
  issue_items jsonb,                            -- số lượng theo dòng hàng, chép từ sự kiện (dispatch không gọi execution)
  return_order_id uuid,                         -- đơn trả hệ thống đã tạo cho việc này (Đ-17)
  escalated_at timestamptz,                     -- SOS đã leo thang (Đ-19)
  driver_user_id uuid,                          -- tài khoản tài xế gây ra việc (Đ-66); tên, số điện thoại không lưu
  assignee_user_id uuid,
  opened_at timestamptz not null default now(), closed_at timestamptz,
  resolution_note text
);
```

### Thực hiện chuyến (`execution`)

```sql
create table execution.driver_events (
  id uuid primary key,                  -- event_id do điện thoại sinh (UUIDv7)
  company_id uuid not null,
  driver_id uuid, driver_user_id uuid, device_id uuid,     -- driver_user_id: người đăng nhập (Đ-29)
  trip_id uuid not null, stop_id uuid, stop_task_id uuid,
  type text not null check (type in
    ('TRIP_SEEN','TRIP_ACCEPTED','TRIP_REJECTED','CHANGE_ACKNOWLEDGED','TRIP_STARTED',
     'STOP_ARRIVED','STOP_WORK_STARTED','TASK_COMPLETED','TASK_ISSUE_REPORTED','TASK_FAILED',
     'STOP_SKIPPED','STOPS_REORDERED','STOP_DEPARTED','TRIP_COMPLETED','INCIDENT_REPORTED',
     'SOS_RAISED','SHIFT_ENDED')),     -- tab 5; LOCATION_SAMPLES không lưu ở đây (chuyển sang tracking)
  payload jsonb not null default '{}',
  device_time timestamptz not null,
  server_time timestamptz not null default now(),
  -- không có cột toạ độ: toạ độ tại thao tác nằm ở execution.event_locations để xoá được theo hạn (Đ-29)
  source text not null check (source in ('DRIVER_APP','BACKFILL')),
  entered_by uuid,                      -- người nhập bù
  result text not null check (result in ('APPLIED','APPLIED_WITH_FLAGS','CONFLICT')),
                                        -- DUPLICATE, REJECTED không lưu ở bảng này (Đ-02)
  flags text[] not null default '{}'    -- clock_skew, geofence_mismatch, out_of_order, outside_shift…
);
create index ix_driver_events_trip on execution.driver_events (trip_id, device_time);

create table execution.proofs (
  id uuid primary key default uuidv7(), company_id uuid not null,
  event_id uuid not null references execution.driver_events(id),
  stop_task_id uuid,
  kind text not null check (kind in ('PHOTO','SIGNATURE','DOCUMENT_PHOTO','ODOMETER_PHOTO')),
  s3_key text not null, sha256 text not null, content_type text not null, bytes int not null,
  capture_fallback boolean not null default false,  -- chụp qua <input capture> (Đ-03)
  captured_at timestamptz not null,     -- toạ độ của ảnh là toạ độ của sự kiện, ở event_locations (Đ-29)
  created_at timestamptz not null default now()
);

-- toạ độ điện thoại tại từng thao tác; tách khỏi driver_events (bất biến) để xoá theo retention.photo_months (Đ-29)
create table execution.event_locations (
  event_id uuid not null,               -- execution.driver_events.id
  company_id uuid not null,
  device_time timestamptz not null,
  geo geography(Point,4326) not null, accuracy_m real,
  primary key (event_id, device_time)
) partition by range (device_time);    -- phân vùng tháng, cùng cách với tracking.location_points

create table execution.shifts (
  <cột chung>,
  driver_id uuid not null,
  driver_user_id uuid not null,         -- tìm ca đang mở theo người đăng nhập, không cần gọi fleet (Đ-29)
  started_at timestamptz not null, ended_at timestamptz,
  end_reason text check (end_reason in ('DRIVER','AUTO_IDLE','DISPATCHER'))
);
```

`stop_issues`, `incidents`, `billable_facts` theo cùng mẫu: có `event_id` trỏ về sự kiện sinh ra chúng. DDL đầy đủ ở [Đ-05](dinh-chinh-dac-ta.md#đ-05-các-bảng-chưa-có-ddl).

### Vị trí (`tracking`)

```sql
create table tracking.location_points (
  id bigint generated always as identity,
  company_id uuid not null,
  vehicle_id uuid, driver_id uuid, trip_id uuid,
  source text not null check (source in ('DEVICE','PHONE')),
  recorded_at timestamptz not null,
  received_at timestamptz not null default now(),
  geo geography(Point,4326) not null,
  speed_kmh real, heading_deg smallint, accuracy_m real, device_odometer_km numeric(10,1),
  primary key (id, recorded_at)
) partition by range (recorded_at);

create unique index uq_lp_device on tracking.location_points (vehicle_id, recorded_at)
  where source = 'DEVICE';                      -- không ghi trùng khi hỏi lại API
create index ix_lp_vehicle_time on tracking.location_points (vehicle_id, recorded_at desc);
create index ix_lp_time_brin on tracking.location_points using brin (recorded_at);

-- vị trí mới nhất của từng xe cho bản đồ đội xe (upsert)
create table tracking.vehicle_last_positions (
  vehicle_id uuid primary key, company_id uuid not null,
  source text not null, recorded_at timestamptz not null,
  geo geography(Point,4326) not null, speed_kmh real, heading_deg smallint
);
```

### Đối soát (`settlement`)

```sql
create table settlement.settlement_periods (
  <cột chung>,
  customer_id uuid not null, contract_id uuid,
  period_start date not null, period_end date not null,
  status text not null default 'OPEN' check (status in ('OPEN','CLOSED','REOPEN_REQUESTED')),
  current_version int not null default 0,
  customer_confirmed_on date, customer_confirmed_by text, customer_confirmation_note text,  -- Đ-05
  unique nulls not distinct (company_id, customer_id, contract_id, period_start)  -- Đ-43
);

create table settlement.statement_lines (       -- dòng đang làm việc, sửa được khi kỳ mở
  <cột chung>,
  period_id uuid references settlement.settlement_periods(id),  -- trống khi chờ chứng từ gốc (Đ-43)
  customer_id uuid not null, contract_id uuid,
  order_id uuid not null, trip_id uuid,          -- chuyến cuối của đơn
  data jsonb not null,                          -- các cột bảng kê đã tính
  flags text[] not null default '{}',           -- edited, backfilled, late_entry
  unique (company_id, order_id),
  unique nulls not distinct (period_id, order_id)
);

create table settlement.statement_versions (     -- bất biến sau khi ghi
  id uuid primary key default uuidv7(), company_id uuid not null,
  period_id uuid not null references settlement.settlement_periods(id),
  version_no int not null,
  closed_at timestamptz not null, closed_by uuid not null,
  line_count int not null, checksum text not null,
  lines jsonb not null,                         -- toàn bộ dòng tại thời điểm chốt
  unique (period_id, version_no)
);

create table settlement.period_discrepancies (   -- thay đổi đến sau khi chốt (BR-24, Đ-68)
  <cột chung>,
  period_id uuid not null references settlement.settlement_periods(id),
  period_version int not null,                  -- phiên bản đã chốt mà dòng này so với
  order_id uuid not null,
  source_event_id uuid not null, source_event_type text not null,  -- sự kiện gần nhất làm đổi
  changed_fields jsonb not null,                -- [{field, before, after}]; không chứa tên người nhận
  line_checksum text not null,                  -- băm của dòng dựng lại, phân biệt hai thay đổi nêu giống nhau
  detected_at timestamptz not null,
  status text not null default 'OPEN' check (status in ('OPEN','RESOLVED','IGNORED')),
  resolved_by uuid, resolved_at timestamptz, note text,
  check ((status = 'OPEN') = (resolved_at is null))
);
create index on settlement.period_discrepancies (company_id, status, detected_at);
create unique index on settlement.period_discrepancies (period_id, order_id) where status = 'OPEN';

create table settlement.pending_corrections (    -- lần sửa số liệu theo sự kiện của dispatch (Đ-71)
  correction_id uuid primary key, company_id uuid not null, trip_id uuid not null,
  field text, requested_at timestamptz,         -- trống khi lần sửa có hiệu lực ngay, không qua chờ duyệt
  state text not null check (state in ('PENDING','APPLIED','REJECTED')),
  updated_at timestamptz not null default now()
);
create index on settlement.pending_corrections (company_id, trip_id) where state = 'PENDING';

-- Khoá kỳ đã chốt (BR-24, Đ-43): order và dispatch ghi theo PeriodClosed, PeriodReopened.
alter table ordering.orders add column locked_period_ids uuid[] not null default '{}';
alter table dispatch.trips add column locked_period_ids uuid[] not null default '{}';
```

`settlement.trip_snapshots` và `settlement.order_snapshots` là bảng chiếu sự kiện, giữ dữ liệu đến trước `OrderCompleted` để dòng bảng kê ghép đúng dù sự kiện tới theo thứ tự nào (Đ-43; DDL trong migration `V202612111100`). `order_snapshots.current_status`, `current_status_at` giữ trạng thái đơn mới nhất; `trip_snapshots.anomaly_codes` giữ mã bất thường của chuyến, không giữ mô tả vì có thể chứa toạ độ (Đ-71).

### Nhật ký thao tác (`audit`)

```sql
create table audit.audit_log (
  id bigint generated always as identity primary key,
  company_id uuid not null,
  occurred_at timestamptz not null default now(),
  actor_user_id uuid, actor_roles text[],
  action text not null,                 -- vd. ORDER_CANCELLED, PERIOD_CLOSED
  entity_type text not null, entity_id uuid,
  before jsonb, after jsonb,
  reason_code text, reason_text text,
  request_id text, ip inet, user_agent text
);
-- chặn sửa, xoá ở mức cơ sở dữ liệu
create function audit.forbid_change() returns trigger language plpgsql as
  $$ begin raise exception 'audit_log is append-only'; end $$;
create trigger audit_log_no_update before update or delete on audit.audit_log
  for each row execute function audit.forbid_change();
```

Bảng của thư viện: `event_publication` (Spring Modulith, outbox), `shedlock`, `spring_session` và `spring_session_attributes` (phiên đăng nhập), `flyway_schema_history`, bộ đếm của Bucket4j (`rate_limit_buckets`). Các bảng này nằm ở schema `shared`. Riêng `casbin_rule` (Casbin) nằm ở schema `identity` (Đ-23).

### Các bảng còn lại

DDL của các bảng dưới đây nằm trong [file đính chính](dinh-chinh-dac-ta.md), theo đúng quy ước của tab này:

| Phân hệ | Bảng | Ở mục |
| --- | --- | --- |
| `shared` | `companies`, `branches`, `idempotency_keys`, `export_jobs`, `code_counters`, `processed_events` | Đ-05, Đ-13, Đ-31 |
| `identity` | `users`, `permissions`, `roles`, `casbin_rule`, `authz_policy_version`, `user_branches`, `user_sessions`, `consents`, `push_subscriptions` | Đ-05, Đ-13, Đ-23 |
| `settings` | `settings`, `reason_codes` | Đ-13 |
| `notification` | `notifications` | Đ-13 |
| `masterdata` | `customers`, `parties`, `locations`, `contracts`, `vehicle_types`, `carriers`, `carrier_vehicles`, `carrier_drivers` | Đ-14 |
| `fleet` | `vehicles`, `drivers`, `driver_leaves`, `compliance_documents`, `compliance_document_types`, `license_class_rules` | Đ-05, Đ-14 |
| `dispatch` | `trip_assignments`, `corrections` | Đ-05 |
| `execution` | `stop_issues`, `stop_issue_items`, `incidents`, `billable_facts`, `shift_trips` | Đ-05 |
| `execution` | `undelivered_events` (sự kiện điện thoại không gửi được, bàn giao cho văn phòng) | Đ-62 |
| `tracking` | `device_mappings`, `trip_tracks`, `provider_raw_samples` | Đ-05 |
| `tracking` | `active_trips` (chuyến đang chạy, dựng từ sự kiện; `stale_notified_at`), `poll_state` (con trỏ nguồn thiết bị) | Đ-42 |
| `documents` | `paperwork` | Đ-05 |
| `settlement` | `period_reopen_requests`, `photo_links` | Đ-05 |
| `ordering` | `recurring_orders`, `recurring_order_runs` | Đ-49 |
| `notification` | `customer_notification_settings`, `tracking_links`, `tracked_orders`, `outbound_messages` | Đ-47 |

Các cột của Đ-50 đã có migration (P25-T01: `customers.pallet_return_required`, `stop_tasks.pallet_return_required/pallets_delivered/pallets_returned`); các cột của Đ-51 cũng đã có (P26-T04: `dispatch.stop_tasks.photo_retention_months`, bảng `execution.proof_purges` ghi ảnh S3 đã xoá, chỉ thêm); bốn bảng `notification` của Đ-47 và ba cột `masterdata.customers` đã có (P22, Đ-54; `tracked_orders` thêm `finished_at`).

## Khối lượng, phân vùng và thời hạn lưu

Với 30 xe, thiết bị gửi 15 giây một lần và 10 giờ chạy mỗi ngày, bảng vị trí nhận khoảng 72.000 dòng/ngày, 26 triệu dòng/năm (khoảng 4–5 GB kèm chỉ mục). Các bảng còn lại đều nhỏ: dưới 2.000 sự kiện tài xế và 300 chuyến mỗi ngày.

| Dữ liệu | Cách lưu | Thời hạn | Việc dọn |
| --- | --- | --- | --- |
| `tracking.location_points` | Phân vùng theo tháng, tạo trước 2 tháng | 12 tháng chi tiết (`retention.location_months`) | Trước khi xoá phân vùng: lưu đường đi rút gọn của từng chuyến vào `tracking.trip_tracks` (`ST_Simplify`, sai số khoảng 20 m), rồi `DROP` cả phân vùng qua hàm `SECURITY DEFINER` (Đ-09) |
| `execution.event_locations` (toạ độ tại thao tác, gồm cả toạ độ của ảnh) | Phân vùng theo tháng, tạo trước 2 tháng | Cùng hạn với ảnh: 24 tháng (`retention.photo_months`, Đ-29) | Xoá phân vùng quá hạn qua hàm `SECURITY DEFINER`; `driver_events` không bị sửa |
| Ảnh, chữ ký (S3) | Khoá `proofs/{company}/{yyyy}/{mm}/{proof_id}.{jpg\|png}` | 24 tháng (`retention.photo_months`; dài hơn nếu hợp đồng yêu cầu) | Quy tắc vòng đời S3: sang Standard-IA sau 90 ngày; việc nền xoá đối tượng quá hạn theo `stop_tasks.photo_retention_months` hoặc hạn chung (Đ-51) |
| Đơn, chuyến, bảng kê đã chốt, nhật ký, `execution.undelivered_events` (như `driver_events`, Đ-62) | Bảng thường | Không giới hạn | Không dọn |
| `shared.event_publication` | Bảng của Modulith | 30 ngày sau khi hoàn tất | Xoá bản ghi đã hoàn tất cũ hơn 30 ngày |
| `shared.processed_events` | Dấu "đã xử lý" của nơi nhận sự kiện (Đ-31) | 30 ngày, như `event_publication` | Xoá dòng cũ hơn 30 ngày |
| Phiên đăng nhập | `spring_session` | Theo hạn phiên | Spring Session tự dọn |
| Bảng kỹ thuật (Đ-09) | `idempotency_keys`, `provider_raw_samples`, `export_jobs`, `user_sessions`, `photo_links`, `rate_limit_buckets` | 24 giờ đến 90 ngày tuỳ bảng | Việc dọn hằng ngày 03:00 (tab 1) |

## Chỉ mục cần có ngay từ đầu

Ngoài khoá chính, khoá duy nhất và các chỉ mục đã ghi trong DDL:

- Mọi khoá ngoại và cột tham chiếu phân hệ khác đều có chỉ mục (PostgreSQL không tự tạo).
- `ordering.orders (company_id, status, created_at desc)` cho danh sách đơn; `(company_id, customer_id, created_at)` cho tra cứu theo khách; GIN `pg_trgm` trên `code`, `customer_ref` cho ô tìm kiếm.
- `dispatch.trips (company_id, status, planned_start_at)` cho màn hình điều phối trong ngày; `(driver_id, status)` cho ứng dụng tài xế; `(vehicle_id, planned_start_at)` cho kiểm tra trùng lịch.
- `dispatch.work_items (company_id, status, opened_at)` một phần `where status <> 'CLOSED'`.
- `dispatch.work_items`: ba chỉ mục duy nhất một phần trên việc chưa đóng, theo `(trip_id, type)` cho cảnh báo của chuyến, theo `stop_id` cho `STOP_LATE`, theo `(source_ref_type, source_ref_id)` cho bản ghi lệch (Đ-74).
- `masterdata.locations` GiST trên `geo`.
- `audit.audit_log (company_id, occurred_at desc, id desc)`, `(company_id, entity_type, entity_id)`, `(company_id, actor_user_id, occurred_at desc)` cho tra cứu nhật ký (Đ-32).
- `fleet.compliance_documents (expires_on)` cho việc nhắc hạn.

Kiểm tra bằng `EXPLAIN ANALYZE` cho mọi truy vấn màn hình chính trên bộ dữ liệu giả lập 1 năm (tab 9) trước mốc M6.

## View kiểm tra nhất quán

Năm view `reporting.v_check_*` tìm bản ghi lệch nhau giữa các phân hệ (ENG-111). Mỗi dòng là một vi phạm: `company_id`, `item_id`, `related_id`, `changed_at`; không có dữ liệu cá nhân. View không lọc tuổi. Việc nền 04:30 bỏ dòng mới đổi trong 15 phút và, trừ `lost_orders`, dòng cũ hơn 60 ngày; mỗi bản ghi lệch có một việc cần xử lý `DATA_ANOMALY` (Đ-74). Vì `v_check_lost_orders` bỏ đơn đang có việc chưa đóng, số đo của nó giảm từ đêm sau dù đơn vẫn chưa được sửa.

| View | Một dòng là |
| --- | --- |
| `v_check_pending_tasks` | Việc còn `PENDING` trên chuyến `COMPLETED` hoặc `CANCELLED` |
| `v_check_cancelled_orders` | Đơn `CANCELLED` còn việc `PENDING`; việc đã làm xong của huỷ muộn không tính (BR-04) |
| `v_check_lost_orders` | Đơn chưa kết thúc, không phải đơn cha đã tách, không có việc chờ trên chuyến còn mở, không trong danh sách chờ, không có việc cần xử lý chưa đóng |
| `v_check_trip_km` | Chuyến `COMPLETED` có tổng km khác nhau giữa đồng hồ (`dispatch`), `billable_facts` và bản sao của `settlement`; bỏ chuyến có đơn trong kỳ không còn `OPEN` |
| `v_check_shared_resources` | Hai chuyến chưa kết thúc trùng giờ, chung xe, rơ-moóc hoặc tài xế, mà không chuyến nào có xác nhận `SCHEDULE_OVERLAP` (BR-09) |

## Quyền cơ sở dữ liệu

| Vai trò | Dùng cho | Quyền |
| --- | --- | --- |
| `tms_owner` | Flyway khi triển khai | Sở hữu mọi schema; không dùng cho ứng dụng |
| `tms_app` | Ứng dụng lúc chạy | `SELECT, INSERT, UPDATE` trên bảng nghiệp vụ; chỉ `SELECT, INSERT` trên `audit.audit_log`, `execution.driver_events`, `execution.proofs`, `settlement.statement_versions`, `dispatch.trip_assignments` (Đ-37); `DELETE` chỉ trên bảng kỹ thuật (phiên, `shedlock`, `event_publication`, `processed_events`, `push_subscriptions`, `user_sessions`, `idempotency_keys`, `rate_limit_buckets`, `provider_raw_samples`, `export_jobs`, `photo_links`, `outbound_messages`, `tracking_links`, `tracked_orders`), `identity.casbin_rule` (Đ-09, Đ-23) và `identity.user_branches` (Đ-34); `EXECUTE` trên các hàm phân vùng `tracking.ensure_location_partitions`, `tracking.drop_location_partition`, `execution.ensure_event_location_partitions`, `execution.drop_event_location_partition` (Đ-29); `SELECT, INSERT` trên `execution.event_locations` |
| `tms_readonly` | Truy vấn hỗ trợ, báo cáo ad-hoc | `SELECT` trên schema `reporting` và các view (trừ `reporting.v_driver_data_*`, có dữ liệu cá nhân, chỉ `tms_app` đọc; Đ-45); không đọc bảng vị trí chi tiết |

Mật khẩu các vai trò nằm trong SSM Parameter Store (SecureString), không nằm trong repo.

Hai hàm tạo và xoá phân vùng thuộc sở hữu `tms_owner`, khai báo `SECURITY DEFINER` với `search_path` cố định, vì chỉ chủ sở hữu bảng cha mới tạo hoặc xoá được phân vùng (Đ-09).

## Migration

- Flyway, thư mục `backend/src/main/resources/db/migration`, tên file `V{yyyyMMddHHmm}__{schema}_{mô_tả}.sql` (ví dụ `V202612011030__dispatch_create_trips.sql`). Dùng mốc thời gian thay số thứ tự để tránh đụng tên khi làm song song.
- Migration đã chạy trên môi trường thử nghiệm là bất biến; sửa bằng migration mới.
- Thay đổi phá vỡ (đổi tên, xoá cột) làm theo hai bước qua hai lần phát hành: thêm mới và ghi cả hai, sau đó mới bỏ cũ. Nhờ vậy bản ứng dụng cũ vẫn chạy được trong lúc triển khai.
- Kiểm thử tích hợp chạy toàn bộ migration trên PostGIS thật bằng Testcontainers; `spring.jpa.hibernate.ddl-auto=validate` để phát hiện lệch giữa entity và bảng.
- Dữ liệu khởi tạo là migration `R__` (repeatable), theo hai cách (Đ-13):
  - **Ghi đè (upsert)** cho danh mục do hệ thống sở hữu: `identity.permissions`, `fleet.license_class_rules`.
  - **Chỉ thêm khi chưa có** (`insert … on conflict do nothing`) cho dữ liệu quản trị sửa được: vai trò mặc định và các dòng `p` của chúng trong `casbin_rule`, `settings.settings`, `settings.reason_codes`, `fleet.compliance_document_types`. Ghi đè nhóm này thì mỗi lần sửa file, Flyway sẽ xoá mất thay đổi của quản trị. Với dòng `p` của vai trò mặc định, `on conflict do nothing` vẫn thêm lại quyền quản trị đã bỏ, nên chỉ ghi dòng `p` cho vai trò vừa được tạo trong lần chạy đó; thêm quyền mới về sau phải làm cả hai: thêm vào danh sách trong file `R__` (cho cơ sở dữ liệu mới) và viết migration `V` gán cho vai trò đã có, kèm tăng `authz_policy_version`, vì `V` chạy trước `R__` (Đ-32).
- Flyway chạy các file `R__` theo thứ tự tên. Dữ liệu khởi tạo phụ thuộc công ty đặt tên bắt đầu bằng `R__zz_` (ví dụ `R__zz_identity_default_roles.sql`) để chạy sau `R__shared_seed_company.sql` (Đ-32).
- Khi cần nhiều công ty (PTN-01): thêm chính sách Row-Level Security `using (company_id = current_setting('app.company_id')::uuid)` cho mọi bảng; ứng dụng đặt `app.company_id` đầu mỗi giao dịch. Không cần đổi cấu trúc bảng.
