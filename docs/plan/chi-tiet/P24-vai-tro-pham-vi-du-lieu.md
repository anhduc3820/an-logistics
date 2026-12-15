# P24 · Vai trò thực tế và phạm vi xem dữ liệu: plan chi tiết

> Lập 2026-12-15, **chưa duyệt**. Theo Đ-46 chỉ làm **T01** (bảng người → vai trò, không viết mã). T02 (giới hạn chi nhánh) hoãn, T03 (phạm vi theo khách) bỏ, phần chi nhánh của T04 hoãn. Nên phase này gần như chỉ là tài liệu và một bước cấu hình khi có tài khoản `prod`.

**Goal:** khách có bảng người → vai trò được xác nhận trước khi tạo tài khoản `prod`; điều phối viên kiêm lập bảng kê dùng được `statement.export`, mà người sửa số liệu vẫn không tự duyệt (BR-22, BR-25).

**Architecture:** không đổi mã, không đổi ma trận mặc định (Đ-46 điểm 3). Quyền thêm làm qua màn **Vai trò & Quyền** (đã có, ghi `audit_log` và tăng `authz_policy_version`).

**Global Constraints:** không ghi số điện thoại, chỉ chức danh; không sửa dữ liệu khởi tạo `R__` (nếu chủ dự án muốn đổi mặc định thì thêm Đ-xx và sửa tab 7); không tạo tài khoản `prod` khi khách chưa xác nhận bảng.

## Căn cứ

| Việc | Nguồn |
| --- | --- |
| Quyết định vai trò cho khách này, người sửa không tự duyệt | `docs/dinh-chinh-dac-ta.md:1917` (Đ-46 điểm 3); `docs/khao-sat/2026-12-quyet-dinh.md:14` |
| Hoãn chi nhánh, bỏ phạm vi theo khách | Đ-46 điểm 4; `docs/khao-sat/2026-12-quyet-dinh.md:15` |
| Ma trận mặc định: `statement.export` chỉ Kế toán, BGĐ; `edit.approve` chỉ Kế toán; `period.reopen.approve` chỉ BGĐ | `docs/07-bao-mat.md:55`, `:49`, `:59` |
| Người duyệt sửa số liệu khác người đề nghị | BR-22, `docs/02-nghiep-vu.md:169` |
| Mở lại kỳ: Kế toán đề nghị, BGĐ duyệt, không tự duyệt | BR-25, `docs/02-nghiep-vu.md:172` |
| Mã vai trò, một người nhiều vai trò, vai trò hệ thống sửa được tập quyền | `docs/07-bao-mat.md` sau ma trận; `docs/huong-dan/quan-tri.md` § Tài khoản và quyền |
| Việc bị chặn: người giữ vai trò | `docs/khao-sat/2026-12-quyet-dinh.md:46` |

## Điều kiện bắt đầu (chờ khách, không đoán)

Khách chưa nêu tên người giữ vai trò (câu 3). Cần ba chức danh: điều phối viên (kiêm lập bảng kê), người giữ vai trò Kế toán (HCNS hoặc kế toán), người thuộc Ban giám đốc; thêm Quản trị là ai (chủ dự án hay người của khách). Hỏi: ai là người sửa số liệu sau hoàn thành, và liệu người đó đồng thời là người duyệt (không được).

## T01 · các bước

- [ ] 1. Soạn `docs/huong-dan/nguoi-vai-tro.md` (bản nháp có sẵn trong PR chuẩn bị): bảng chức danh → vai trò → quyền thêm; ô tên để `[chờ khách]`; không số điện thoại.
- [ ] 2. Kiểm hai cặp tách nhiệm vụ trong bảng khi có người thật: (a) người sửa số liệu (`trip.edit_completed`, điều phối) khác người giữ `edit.approve` (Kế toán); một người giữ cả hai vai trò vẫn bị chặn tự duyệt nhưng không có ai khác duyệt thì lần sửa vượt ngưỡng kẹt ở `PENDING_APPROVAL`; (b) người đề nghị mở kỳ (`period.reopen.request`, Kế toán) khác người duyệt (`period.reopen.approve`, BGĐ).
- [ ] 3. Hướng dẫn cấu hình quyền thêm cho Quản trị (thêm vào `docs/huong-dan/quan-tri.md`): mở **Vai trò & Quyền** → `DISPATCHER` → bật `statement.export`. Vì chỉ có một điều phối nên sửa tập quyền của vai trò là đủ; có từ hai điều phối mà chỉ một người được xuất thì tạo vai trò mới (ví dụ "Điều phối kiêm bảng kê") và gán thêm cho người đó.
- [ ] 4. Thử trên `staging` bằng tài khoản thật chưa có dữ liệu cá nhân: điều phối có `statement.export` xuất được bảng kê (`POST /statements/{id}/export`), vẫn **không** chốt được kỳ (`period.close`), không duyệt được `edit.approve`; kiểm `audit_log` có dòng đổi quyền. Chưa chạy được ở đây (cần `staging`).
- [ ] 5. Gửi bảng cho khách xác nhận bằng văn bản; có xác nhận thì đối chiếu với `docs/khao-sat/2026-12-quyet-dinh.md` dòng 3 và sửa bằng Đ-xx mới nếu khác.
- [ ] 6. Cập nhật `docs/plan/README.md`: P24 XONG phần T01 khi có xác nhận; đổi dòng "Người giữ vai trò" ở danh sách chờ khách.

## Lệch so với đặc tả

Chưa có. Nếu khách muốn HCNS và điều phối là một người, hoặc không có ai để duyệt BR-22, thì bảng này không đạt tách nhiệm vụ: hỏi chủ dự án trước khi đổi ma trận (khi đó thêm Đ-xx và sửa tab 7).

## Tiêu chí ra phase (từ file phase, còn lại sau Đ-46)

- [ ] Bảng người → vai trò được khách xác nhận trước khi tạo tài khoản `prod`.
- Hai tiêu chí còn lại ("không màn danh sách nào bỏ qua `AccessScope`", gạch điểm chặn chi nhánh) thuộc T02, hoãn.
