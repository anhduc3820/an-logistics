-- Báo cáo việc còn dở trước khi chốt kỳ (BR-24, Đ-71). settlement không đọc dispatch nên tự theo dõi qua sự kiện.
create table settlement.pending_corrections (
  correction_id uuid primary key,
  company_id uuid not null,
  trip_id uuid not null,
  field text,
  requested_at timestamptz,
  state text not null check (state in ('PENDING','APPLIED','REJECTED')),
  updated_at timestamptz not null default now()
);

create index ix_pending_corrections_trip
  on settlement.pending_corrections (company_id, trip_id) where state = 'PENDING';

-- Trạng thái hiện tại của đơn, để biết đơn đã lên bảng kê đang được giao lại; dòng cũ để trống, không sinh cảnh báo.
alter table settlement.order_snapshots
  add column current_status text,
  add column current_status_at timestamptz;

-- Chỉ mã bất thường, không lưu mô tả vì mô tả có thể chứa toạ độ.
alter table settlement.trip_snapshots
  add column anomaly_codes text[] not null default '{}';
