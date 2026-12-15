# Việc dọn dữ liệu hằng ngày (03:00)

Quy định: `docs/03-co-so-du-lieu.md` § Khối lượng, phân vùng và thời hạn lưu; quyết định hiện thực ở Đ-45. Mọi job dùng ShedLock, chạy lúc 03:00 giờ Việt Nam, mỗi phân hệ dọn bảng của mình.

| Job (phân hệ) | Dọn gì | Hạn |
| --- | --- | --- |
| `TechnicalTablesCleanupJob` (shared) | `idempotency_keys` · `export_jobs` · `event_publication` đã hoàn tất · `processed_events` · `rate_limit_buckets` | 24 giờ · 7 ngày · 30 ngày · 30 ngày · xoá hết |
| `UserSessionCleanupJob` (identity) | `user_sessions` | 90 ngày không hoạt động |
| `ProviderRawSamplesCleanupJob` (tracking) | `provider_raw_samples` | 7 ngày |
| `PhotoLinkCleanupJob` (settlement) | `photo_links` | hết hạn |
| `LocationRetentionJob` (tracking) | phân vùng `location_points` (lưu `trip_tracks` trước) | `retention.location_months` (mặc định 12) |
| `EventLocationRetentionJob` (execution) | phân vùng `event_locations` | `retention.photo_months` (mặc định 24) |
| `ProofObjectRetentionJob` (execution, 03:05) | đối tượng S3 của ảnh (`proofs`), ghi `proof_purges` | `retention.photo_months`, hoặc hạn riêng của khách (Đ-51) |

Không bao giờ dọn: `driver_events`, `audit_log`, `statement_versions` (`tms_app` không có `DELETE`; kiểm bởi `ImmutableTablesProtectedIT`). `spring_session` do Spring Session tự dọn.

## Cảnh báo

Mỗi lần `TechnicalTablesCleanupJob` xong, ứng dụng tăng số đo `tms.cleanup.runs` (`job=technical`). Cảnh báo `*-sev3-cleanup-stale` (chỉ prod) bật khi không có số đo nào trong 48 giờ, kể cả khi ứng dụng tắt.

Khi cảnh báo bật:

1. Xem log ứng dụng quanh 03:00 tìm dòng `Cleanup shared:` hoặc lỗi; kiểm `shared.shedlock` còn khoá treo (`name = 'shared.technicalTablesCleanup'`, `lock_until` ở tương lai xa).
2. Nếu khoá treo sau khi ứng dụng sập: đợi `lockAtMostFor` (10 phút) hoặc xoá dòng đó (bảng kỹ thuật).
3. Chạy lại bằng cách khởi động lại ứng dụng ngoài giờ 03:00 chỉ khi cần gấp; mặc định đợi lượt 03:00 hôm sau, việc dọn có tính idempotent.

## Phân vùng vị trí

`drop_location_partition` từ chối xoá khi còn chuyến chưa có `trip_tracks`; `LocationRetentionJob` lưu đường đi rút gọn (`ST_Simplify` 20 m, UTM 48N) rồi mới xoá. Nếu job báo lỗi `còn chuyến chưa có trip_tracks`, kiểm các điểm có `trip_id` mà chuyến không còn (dữ liệu mồ côi) trước khi xoá tay.
