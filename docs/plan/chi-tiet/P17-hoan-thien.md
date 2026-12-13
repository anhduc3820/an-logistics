# P17 · Plan chi tiết: dọn dữ liệu, tải, 10 luồng, khôi phục thử, tài liệu

> **Trạng thái: mã đã merge vào `master` (PR #85, 2026-12-13, CI xanh); phần còn lại xem dòng P17 ở `docs/plan/README.md`.** Viết ngày 2026-12-13; chủ dự án chốt các điểm hỏi ngày 2026-12-13 (xem Đ-45) và yêu cầu làm hết P17. Plan phase: `docs/plan/P17-hoan-thien.md`. Nhánh: `chore/P17-<tên>`, mỗi task một PR (< ~400 dòng không tính mã sinh).

**Goal:** đưa hệ thống tới trạng thái phát hành M6: dữ liệu quá hạn được dọn đúng giờ và có cảnh báo, xuất được dữ liệu một tài xế, truy vấn chính chạy tốt trên dữ liệu 1 năm, k6 đạt, đủ 10 luồng Playwright, khôi phục thử đạt RTO, tài liệu khớp mã.

**Architecture:** mỗi phân hệ sở hữu việc dọn bảng của mình (`@Scheduled` + ShedLock + `@SystemOnly`, như `PhotoLinkCleanupJob`); không phân hệ nào xoá bảng phân hệ khác (tab 1, Đ-24). Xoá phân vùng chỉ qua hàm `SECURITY DEFINER`. Xuất dữ liệu tài xế gom từ các phân hệ qua `*Api` hợp lệ hoặc từ sự kiện, không JOIN xuyên schema.

**Tech Stack:** Spring `@Scheduled`, ShedLock, JdbcClient, Micrometer → CloudWatch (số đo `tms.*`), Terraform (`alarms.tf`), k6, Playwright, pgBackRest.

**Global Constraints:** không sửa migration đã commit; không UPDATE/DELETE `driver_events`, `audit_log`, `statement_versions`; không đoán nghiệp vụ; thư viện/hạ tầng mới cần lý do/ADR; không `terraform apply`; tên kiểm thử mang mã (BR/NFR/Đ).

## Điều kiện vào phase (đã kiểm 2026-12-13)

| Phụ thuộc | Thực tế | Xử lý |
| --- | --- | --- |
| P16 | PR #84 đã merge vào `master`; bảng README còn ghi "ĐANG LÀM" | Cập nhật README thành `XONG` ở PR đầu của P17 (cần xác nhận run `main` #35 xanh) |
| P03 | `CHẶN`: chủ dự án chưa `apply`, chưa triển khai, chưa khôi phục thử | **Chặn T04 (k6 trên máy mức A), T06 (khôi phục thử, phát hành)**; làm trước được T01, T02, T03, T05 |
| P08…P15 Playwright | Nhiều phase còn nợ Playwright vì chưa có stack chạy thật (máy chưa có Docker) | T05 gom lại; cần stack thật |

## Căn cứ

- Việc dọn: `docs/01-kien-truc.md:89-105` (bảng Việc chạy nền, dòng 03:00); `docs/03-co-so-du-lieu.md:366-381` (thời hạn lưu); Đ-09 (`docs/dinh-chinh-dac-ta.md:404`), Đ-29 (`:1202`), Đ-31 (`:1317`).
- Quyền `DELETE` của `tms_app` chỉ trên bảng kỹ thuật + 4 hàm phân vùng: `docs/03-co-so-du-lieu.md` § Quyền cơ sở dữ liệu.
- Cảnh báo dọn 48 giờ: `docs/08-ha-tang-van-hanh.md:154`. Xoá đúng hạn bắt buộc: `docs/07-bao-mat.md:98`.
- Xuất dữ liệu tài xế: `docs/07-bao-mat.md:96,99`; `export_jobs.kind` có `DRIVER_DATA_ZIP`: `docs/dinh-chinh-dac-ta.md:272`; bucket `…-proofs`, tiền tố `exports/`: Đ-35.
- Dữ liệu giả lập, 10 luồng, k6: `docs/09-quy-chuan-phat-trien.md:60-90`.
- Chỉ mục và `EXPLAIN ANALYZE`: `docs/03-co-so-du-lieu.md` § Chỉ mục cần có ngay từ đầu.
- RPO/RTO, khôi phục thử: `docs/08-ha-tang-van-hanh.md:117`, `ops/restore-check/README.md`, `docs/runbooks/restore.md`.

## Hiện trạng mã (đã dò)

- Đã có: `PhotoLinkCleanupJob` (03:00, `photo_links`); `LocationPartitionJob` (02:00, tạo phân vùng + xoá `provider_raw_samples` > 7 ngày, **nhầm giờ/chỗ so với tab 1 nhưng chạy được**); `EventLocationPartitionJob` (02:00); `tracking.drop_location_partition` đã từ chối xoá khi còn chuyến chưa có `trip_tracks` (V202612111000), nên không cần migration mới; `tracking.trip_tracks` đã có (V202612111000).
- Chưa có: dọn `idempotency_keys` hàng loạt (hiện chỉ xoá lẻ trong `IdempotencyStore`), `export_jobs`, `user_sessions`, `rate_limit_buckets`, `event_publication`, `processed_events`; xoá phân vùng `location_points` và `event_locations`; xoá ảnh S3; số đo/cảnh báo dọn; `DRIVER_DATA_ZIP`; `ops/seed --days`; k6; Playwright luồng 4, 5, 6, 7 (và chạy thật luồng 1–3, 8–10).

## Task

### P17-T01 · Việc dọn dữ liệu hằng ngày 03:00 (chia 3 PR)

**T01a · Bảng kỹ thuật** (`chore/P17-cleanup-technical-tables`)
1. Đỏ trước, mỗi bảng một IT (`CleanupIT`, đặt mỗi phân hệ cạnh bảng của nó): chèn dòng quá hạn + dòng còn hạn, chạy job, chỉ dòng quá hạn mất. Tên: `P17_cleansIdempotencyKeysOlderThan24h`, `…ProviderRawSamplesOlder7d`, `…ExportJobsOlder7d`, `…UserSessionsOlder90d`, `…RateLimitBuckets`, `…CompletedEventPublicationOlder30d` (không xoá bản chưa hoàn tất), `…ProcessedEventsOlder30d`, `…ExpiredPhotoLinks`.
2. Mỗi phân hệ một job `@SystemOnly @Scheduled(cron "0 0 3 * * *", zone Asia/Ho_Chi_Minh) @SchedulerLock`: `shared` (idempotency, export_jobs, rate_limit_buckets, event_publication, processed_events), `identity` (user_sessions), `tracking` (chuyển xoá `provider_raw_samples` từ `LocationPartitionJob` sang job 03:00 để khớp tab 1), `settlement` (đã có).
3. Ngưỡng ngày là hằng số trong job (tab 3 cố định); hạn theo tháng đọc từ `SettingKey` (T01b).
4. Kiểm thử bảo vệ: `P17_neverTouchesDriverEventsAuditLogStatementVersions` (ArchUnit hoặc IT: `tms_app` vẫn không có `DELETE` trên 3 bảng; job không tham chiếu chúng).
5. Chạy `./mvnw -o verify` (+ IT trên PG16 tạm theo `localit.sh`), commit.

**T01b · Dữ liệu vị trí và ảnh theo tháng** (`chore/P17-cleanup-retention`)
1. Đỏ: `P17_dropLocationPartitionSavesSimplifiedTrackFirst` (phân vùng cũ có điểm của 2 chuyến → sau dọn có 2 dòng `trip_tracks`, `ST_NumPoints` ≤ gốc, phân vùng mất); `P17_keepsPartitionWithinRetention`; `P17_refusesDropWhenTripHasNoTrack` (hàm SQL từ chối khi có chuyến trong tháng chưa có `trip_tracks`).
2. Migration mới (không sửa cũ): thay `tracking.drop_location_partition` để kiểm mọi `trip_id` có điểm trong tháng đã có `trip_tracks`; thêm hàm `tracking.save_trip_tracks(month)` `SECURITY DEFINER` nếu cần (`ST_Simplify` ~20 m, ghi `tolerance_m`, `point_count`). **Điểm hỏi:** làm `ST_Simplify` trên `geometry` rồi ép `geography`; cần xác nhận cách với PostGIS 3.6 (kiểm bằng Context7/IT thật vì PG16 tạm không có PostGIS → IT này chỉ chạy được trên CI).
3. `EventLocationPartitionJob`/job mới: gọi `execution.drop_event_location_partition` cho tháng cũ hơn `retention.photo_months` (hàm đã có theo Đ-29).
4. Ảnh S3 quá `retention.photo_months`, bỏ qua khách có hạn riêng: **chưa làm, xem Điểm hỏi #2 (cập nhật)**.
5. Số đo `tms.cleanup.last_success_epoch` (gauge theo `job`) đẩy qua `CloudWatchMetricsConfig`.

**T01c · Cảnh báo 48 giờ** (`chore/P17-cleanup-alarm`)
1. Test Terraform (`infra/terraform/modules/tms-env/tests`, mock provider): có `aws_cloudwatch_metric_alarm.cleanup_stale` mức "Thường", `treat_missing_data = breaching`, ngưỡng 48 giờ.
2. Thêm vào `alarms.tf`; cập nhật `docs/08` (đã ghi sẵn dòng cảnh báo) nếu lệch; `bash infra/tests/terraform-check.sh`.

### P17-T02 · Xuất dữ liệu một tài xế (`feat/PLT-05-driver-data-export`)
Chưa rõ mã chức năng (`PLT-05` = đồng ý/dữ liệu cá nhân?) → tra `tms-spec` trước khi đặt tên nhánh.
1. Đỏ: IT `P17_exportsDriverDataZip` (hồ sơ, chuyến, vị trí, đồng ý có trong ZIP), `P17_exportWritesPersonalDataExportedAudit`, `P17_onlyAdminMayExport` (ma trận quyền), `P17_zipExcludesOtherDrivers`.
2. Endpoint kiểu `POST /api/v1/drivers/{id}/data-export` (tạo `export_jobs` `DRIVER_DATA_ZIP`, tải qua `GET /exports/{id}` có sẵn). Quyền: **Điểm hỏi #3** (mã quyền nào; spec ghi "Quản trị" nhưng danh sách 32 quyền cần tra).
3. Gom dữ liệu: mỗi phân hệ cung cấp phần của mình qua `*Api` trong bảng phụ thuộc Đ-24 (nếu bảng phụ thuộc không cho phép thì dùng sự kiện/sao chép, **không** thêm lời gọi); nếu không đủ đường hợp lệ → dừng, hỏi.
4. Ghi `PERSONAL_DATA_EXPORTED` (`AuditActions`), cập nhật `openapi.yaml`, permission test đủ 5 vai trò.

### P17-T03 · Dữ liệu 1 năm và hiệu năng (`chore/P17-seed-year-explain`)
1. `ops/seed/run.sh --days=365`: sinh 250 chuyến/ngày, vị trí theo tuyến thật (cần bộ tuyến mẫu; dùng đường nội suy qua các `locations` đã có, ghi rõ giả lập, **Điểm hỏi #4**), không số điện thoại/tên thật. Dùng `generate_series` trong SQL cho nhanh, idempotent.
2. Script `ops/perf/explain.sql`: `EXPLAIN (ANALYZE, BUFFERS)` cho danh sách đơn, dispatch-board, fleet-map, bảng kê, báo cáo RPT-03 (cả `v_dispatch_times`/`v_stop_times` đã ghi chú ở P16), danh sách tìm kiếm trgm.
3. Mỗi truy vấn chậm (> ~100 ms) → migration chỉ mục mới + ghi kết quả trước/sau vào runbook. Cần PostGIS và máy tương đương mức A → chạy trên staging/CI hoặc máy có Docker.

### P17-T04 · Kiểm thử tải k6 (`chore/P17-k6`) — **CHẶN bởi P03 (máy mức A)**
- Phần không chặn: kịch bản `ops/perf/k6/*.js` (60 tài xế `events:batch`, 15 người dùng web, 30 xe 15 giây/lần, 1 giờ; ngưỡng `http_req_duration p(95)<300`, `http_req_failed rate==0`), tài khoản test lấy từ seed.
- Phần chặn: chạy 1 giờ trên staging mức A, ghi kết quả vào `docs/runbooks/` hoặc tab 8.

### P17-T05 · Rà soát đủ kiểm thử bắt buộc (`chore/P17-test-audit`)
1. Script `ops/audit/br-coverage.sh`: với mỗi BR-01…BR-30 tìm `BRxx_` trong `backend/src/test` và đối chiếu tab 2; xuất bảng ca đúng/ca vi phạm; thiếu thì bổ sung kiểm thử (kèm mã).
2. Ma trận quyền: kiểm `EndpointPermissionIT` phủ mọi endpoint trong `api/openapi.yaml` (test tự so danh sách endpoint của spec với danh sách đã gọi, đỏ nếu thiếu); ma trận 5 × 32; bốn ca ADR-21.
3. Playwright: ánh xạ hiện có → luồng 1 `orders`, 2 `dispatch`, 3 `driver-trip-execution`, 8 `outsourced-backfill`, 9 `settlement`, 10 `expiring-documents`; **thiếu 4, 5, 6, 7** (tab 9 dòng 73-84). Viết 4 spec còn thiếu + chạy thật cả 10 trên stack Compose (cần Docker). Luồng 5 và 7 phụ thuộc mã P12; 4, 6 phụ thuộc P13.
4. Semgrep/Trivy không còn High (xem kết quả CI; riêng `tms-postgres` chỉ lỗ hổng có bản vá, Đ-33). Lưu ý đã thấy một dòng log lạ từ jqwik trong lúc build (không phải lệnh của người dùng); cân nhắc ghim/kiểm tra nguồn jqwik trước phát hành.

### P17-T06 · Khôi phục thử, tài liệu, phát hành — **CHẶN bởi P03 (chủ dự án chạy)**
- Chủ dự án chạy `ops/restore-check/restore-check.sh`; tôi ghi kết quả vào bảng cuối `docs/runbooks/restore.md` (RTO ≤ 4 giờ).
- Tài liệu: `openapi.yaml` có mô tả, runbook sự cố bảo mật (tab 7), hướng dẫn sử dụng tiếng Việt cho 5 vai trò (`docs/huong-dan/*.md`), chạy `spec-reviewer` toàn repo; cập nhật `CLAUDE.md` § Current state, README plan.
- Phát hành theo `deploy-prod`: chỉ chủ dự án bấm.

## Thứ tự và song song

T01a → T01b → T01c (một chuỗi, cùng chạm job/migration); T02 độc lập; T03 → T04; T05 sau T03 (cần stack); T06 cuối. T01, T02, T03 (phần seed) và viết kịch bản T04 làm được ngay không cần AWS.

## Lệch so với đặc tả / Điểm cần chủ dự án quyết

0. **Đã làm trong PR (T01a–T05):** xem Đ-45.
1. **Giờ xoá `provider_raw_samples`:** hiện ở job 02:00 của `tracking`, tab 1 ghi 03:00 → chuyển sang job 03:00 (không cần Đ-xx, chỉ khớp tab).
2. **Xoá ảnh S3 + "khách có hạn riêng" (CÒN MỞ):** cột `masterdata.customers.photo_retention_months` đã có (Đ-05), nhưng `execution.proofs` (append-only, không có khách) không biết hạn riêng của khách và `execution` không được gọi `masterdata`; `FileStorage` cũng chưa có thao tác xoá. Cần chủ dự án quyết cách: sao chép hạn riêng vào `StopTask` lúc lập chuyến (như yêu cầu bằng chứng, Đ-22) rồi `execution` đọc qua sự kiện, hay để quy tắc vòng đời S3 lo phần ảnh. Chưa làm; ảnh hiện không bị xoá bởi ứng dụng.
3. **Quyền xuất dữ liệu tài xế:** mã quyền nào (có trong 32 quyền hay thêm mới → ảnh hưởng ma trận 5 × 32)?
4. **Tuyến thật cho seed:** dùng nội suy đường thẳng/hình học giữa các địa điểm (đơn giản, kém thật) hay có file tuyến (OSRM/GPX) chủ dự án cung cấp?
5. **`ST_Simplify` ở PG16 tạm:** IT liên quan PostGIS chỉ chạy trên CI.
