-- Bốn loại cảnh báo mới (BR-08, BR-29; Đ-74). Bảng nhỏ nên đổi ràng buộc trong một bước; bản ứng dụng cũ chỉ ghi giá trị cũ.
alter table dispatch.work_items drop constraint work_items_type_check;
alter table dispatch.work_items add constraint work_items_type_check
    check (type in ('STOP_ISSUE','INCIDENT','SOS','SYNC_CONFLICT','DATA_ANOMALY','TRIP_UNSEEN','EDIT_APPROVAL',
                    'TRIP_NOT_ACCEPTED','TRIP_NOT_STARTED','STOP_LATE','DRIVER_UNAVAILABLE'));

-- Mỗi chuyến, mỗi điểm hoặc mỗi bản ghi lệch chỉ có một việc đang mở cho một loại
create unique index ux_work_items_open_trip_alert on dispatch.work_items (trip_id, type)
    where status <> 'CLOSED' and type in ('TRIP_NOT_ACCEPTED','TRIP_NOT_STARTED','DRIVER_UNAVAILABLE');
create unique index ux_work_items_open_stop_late on dispatch.work_items (stop_id)
    where status <> 'CLOSED' and type = 'STOP_LATE';
create unique index ux_work_items_open_consistency on dispatch.work_items (source_ref_type, source_ref_id)
    where status <> 'CLOSED' and source_ref_type like 'Consistency.%';
