# P25 · Thu hồi vỏ pallet và xuất bảng kê cho Misa AMIS: plan chi tiết

> Lập 2026-12-15, **chưa duyệt**. Dựa trên Đ-50/BR-33 (ưu tiên hơn file phase): thu ở việc giao, nhập `palletsDelivered` và `palletsReturned`, không theo dõi công nợ vỏ, **không** thêm `billable_facts`. T01 viết mã được ngay (không bị chặn). T02 bị chặn vì chưa có file mẫu AMIS.

**Goal:** tài xế nhập số pallet giao và số vỏ thu về tại điểm giao của khách bật cờ; bảng kê của khách đó có cột giao, thu, chênh lệch. Kế toán nhập được file xuất cho AMIS không sửa tay.

**Architecture:** dữ liệu chảy theo đường có sẵn: cờ chép từ `masterdata.customers` vào `dispatch.stop_tasks` lúc gửi chuyến (như BR-12, Đ-24) → `execution` kiểm payload `TASK_COMPLETED`/`TASK_ISSUE_REPORTED` → `StopTaskCompleted` mang hai số → `settlement` chép vào dòng bảng kê. Không phân hệ nào gọi thêm phân hệ khác.

**Global Constraints:** thay đổi payload chỉ cộng thêm (sự kiện cũ vẫn hợp lệ, `schemaVersion` của `StopTaskCompleted` xem bước 5); không sửa migration đã commit; không thêm hạ tầng; tên theo thuật ngữ (`pallet_return_required`, `pallets_delivered`, `pallets_returned`); không ghi số điện thoại hay toạ độ vào log.

## Căn cứ

| Việc | Nguồn |
| --- | --- |
| BR-33 (chặn `PROOF_REQUIRED`) | `docs/02-nghiep-vu.md:180` |
| Cột, payload, sự kiện, bảng kê | `docs/dinh-chinh-dac-ta.md:2033` (Đ-50) |
| Chép yêu cầu theo khách vào việc lúc gửi chuyến | BR-12; Đ-24; `dispatch/domain/TaskProofPolicy.java`, `dispatch/domain/ProofRequirements` |
| Điểm kiểm trong `execution` | `execution/application/TaskCompletedEventHandler.java:40-80`, `StopIssueEventHandler.java:147` |
| Sự kiện mang dữ liệu cho bảng kê | `shared/events/dispatch/StopTaskCompleted.java`; Đ-07, Đ-08 |
| Mẫu bảng kê | `settlement/domain/StatementTemplate.java`, `ByOrderTemplate.java`, `ByStopTemplate.java`; `docs/mau-bang-ke/`; `docs/06-tich-hop-ben-ngoai.md:81` |
| Điểm chặn còn lại | `docs/khao-sat/2026-12-quyet-dinh.md` (Gaoqi 70%, file mẫu AMIS) |

## Điều kiện bắt đầu

- T01: không bị chặn. Nên làm trước phát hành nếu khách xác nhận Gaoqi chiếm 70%; nếu chưa, làm sau phát hành.
- T02: cần file mẫu nhập liệu AMIS (bán hàng/dịch vụ) và danh mục mã khách, mã dịch vụ từ kế toán của khách. Chưa có thì **không** đoán cột.

## T01 · Thu hồi vỏ pallet (nhánh `feat/MDM-09-pallet-return`, tách tối đa 3 PR dưới ~400 dòng)

PR A, nền dữ liệu và quy tắc:

- [ ] 1. Migration mới `V<ts>__masterdata_customers_add_pallet_return.sql` (cột `pallet_return_required boolean not null default false`) và `V<ts>__dispatch_stop_tasks_add_pallets.sql` (`pallet_return_required`, `pallets_delivered int`, `pallets_returned int`, CHECK `>= 0`). Chép đúng DDL từ Đ-50, không sửa migration cũ.
- [ ] 2. Kiểm thử đỏ `BR33_blocksDeliveryWithoutPalletCounts`, `BR33_allowsZeroReturned`, `BR33_appliesToDoneWithIssues`, `BR33_notRequiredWhenFlagOff`, `BR33_rejectsNegative` ở `TaskCompletedEventHandlerTest`/`StopIssueEventHandlerTest` (cùng kiểu các test BR-12 đang có). Chạy `cd backend && ./mvnw -q test -Dtest=TaskCompletedEventHandlerTest` thấy đỏ.
- [ ] 3. `ProofRequirements` thêm `palletReturnRequired`; `DispatchApi.findTaskRequirements` trả cờ; hai handler từ chối `PROOF_REQUIRED` khi thiếu số (việc **giao** `DELIVERY`; việc lấy không áp dụng). Nhập bù (`ctx.backfill()`) vẫn nhập được số.
- [ ] 4. Lúc gửi chuyến, chép cờ khách vào `stop_tasks` (tìm nơi đang chép yêu cầu bằng chứng: `rg "documentPhotoRequired" backend/src/main`); `masterdata` thêm cờ vào API khách (`CustomerApi` đang cung cấp yêu cầu theo khách cho `dispatch`? xác minh trước khi viết, không thêm lời gọi ngoài bảng phụ thuộc). Test `BR12_pallet_flag_copied_at_dispatch_and_frozen_after_customer_change`.
- [ ] 5. `StopTaskCompleted` thêm `@Nullable Integer palletsDelivered, palletsReturned`; tăng `SCHEMA_VERSION` nếu người nghe cũ phân biệt theo phiên bản (xem `CarriedStateEvent`); cập nhật mọi nơi dựng bản ghi (`rg "new StopTaskCompleted"`).
- [ ] 6. `./mvnw verify`; `spec-reviewer`; `tms-done-check`; commit `feat(dispatch): MDM-09 chép cờ thu hồi vỏ pallet và kiểm BR-33`.

PR B, bảng kê:

- [ ] 7. Migration `settlement` thêm `pallets_delivered`, `pallets_returned` vào dòng bảng kê (tên bảng xem `StatementStore`); `TripLineListener`/`StatementLineAssembler` chép từ sự kiện. Chênh lệch tính khi hiển thị, không lưu.
- [ ] 8. Kiểm thử đỏ → xanh: dòng bảng kê của khách có cờ có ba số; khách không cờ không có cột; kỳ đã chốt không đổi (BR-24); IT từ `StopTaskCompleted` tới dòng bảng kê.
- [ ] 9. `ByOrderTemplate`/`ByStopTemplate` + `StatementExcelWriter`/`StatementPdfWriter`: thêm ba cột **chỉ khi** bảng kê có ít nhất một dòng mang số pallet (khách khác không đổi hình thức). Định dạng số Việt Nam (`StatementCells`). Cập nhật `docs/mau-bang-ke/README.md`.

PR C, giao diện và tài liệu:

- [ ] 10. Form khách (admin): công tắc "Thu hồi vỏ pallet" (`vi.ts`, Zod). Ứng dụng tài xế: hai ô số nguyên ở việc giao của điểm có cờ, chặn nút hoàn thành khi trống, đi trong payload `TASK_COMPLETED`/`TASK_ISSUE_REPORTED`; nhập bù cũng có hai ô. Hàng đợi Dexie cũ không lỗi (trường tuỳ chọn). Vitest cho form; thêm bước vào Playwright luồng giao hàng nếu CI cho phép.
- [ ] 11. Cập nhật `api/openapi.yaml` (qua `OpenApiExportIT` trên CI), `pnpm gen:api`, tab 2 (BR-33 đã có), tab 3 (DDL), tab 4 (payload, sự kiện), tab 5 (màn tài xế); đổi Đ-50 "Chưa hiện thực" thành đã hiện thực.
- [ ] 12. jqwik cho bộ đồng bộ **chỉ khi** đổi định dạng sự kiện ngoài trường tuỳ chọn (không đổi thì ghi lý do vào PR).

## T02 · Mẫu xuất AMIS (bị chặn, chờ file mẫu)

Khi có file mẫu:

- [ ] 13. Đặt file mẫu vào `docs/mau-bang-ke/amis/` (đã gỡ thông tin thật), liệt kê tên cột, kiểu, định dạng số/ngày.
- [ ] 14. Đ-xx mới: `AmisStatementExport` là file nhập liệu, không tính vào giới hạn 2 mẫu; trường `amis_customer_code` trên khách (nếu mẫu cần); giới hạn "không có đơn giá" (tính cước gác).
- [ ] 15. TDD: so file xuất với file mẫu (tên cột, thứ tự, định dạng); lớp mới cạnh `ByOrderTemplate`; quyền dùng `statement.export` hiện có (không thêm mã quyền, giữ ma trận 5 × 32).
- [ ] 16. Hướng dẫn cho kế toán trong `docs/huong-dan/ke-toan.md`; kế toán nhập thử một kỳ thật vào AMIS (việc ngoài mã).

## Lệch so với đặc tả

- File phase P25-T01 nói thêm `PALLETS_RETURNED` vào `billable_facts` và CHECK; **bỏ** theo Đ-50 (không thêm `billable_facts`). Không phải lệch, chỉ ghi để người duyệt khỏi hỏi.
- Chưa rõ: việc **lấy** có cần số pallet không. Đ-50 chỉ nói việc giao; làm đúng Đ-50, hỏi chủ dự án nếu khách cần cả hai chiều.

## Tiêu chí ra phase

- [ ] Gaoqi xác nhận bảng kê đủ số vỏ thu về cho một tháng thử (chờ khách, cần dữ liệu thật).
- [ ] Kế toán nhập được file AMIS không sửa tay (chờ file mẫu).
- [ ] Migration, `openapi.yaml`, tab 2/3/4 cập nhật cùng PR (kiểm được ngay khi làm T01).
