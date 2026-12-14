# P24 · Vai trò thực tế và phạm vi xem dữ liệu

> Sau khảo sát · Chức năng: PLT-02 (vai trò, chi nhánh), các màn danh sách ORD/DSP/RPT · Cần xong trước: P18-T01 (bảng người → vai trò, nghĩa của "nhóm khách hàng"), P18-T05 (đặc tả phạm vi khách) · Nhánh gợi ý: `chore/P24-role-mapping`, `feat/PLT-02-branch-scope`, `feat/PLT-02-customer-scope`

> **Cập nhật 2026-12-14 (ưu tiên hơn nội dung bên dưới nếu vênh):** Đ-46: chỉ làm T01 (điều phối thêm `statement.export`; người khác giữ Kế toán). Bỏ T03, hoãn T02 và phần chi nhánh của T04.

## Mục tiêu

Khách có Ban giám đốc, HCNS và một điều phối viên kiêm lập bảng kê (câu 41, 52); muốn phân quyền theo chi nhánh hoặc nhóm khách hàng (câu 53). Hệ thống hiện có 5 vai trò cố định, quyền đổi được qua màn quản trị, và giới hạn chi nhánh mới làm cho xe và tài xế. Phase này đưa người thật vào vai trò, rồi làm phạm vi xem dữ liệu đúng mức khách cần.

## Đọc trước (bắt buộc)

- `docs/07-bao-mat.md` § Quyền (ma trận), § Phạm vi dòng (`AccessScope`, BR-19).
- `docs/02-nghiep-vu.md` BR-22, BR-25 (người duyệt khác người đề nghị).
- `docs/01-kien-truc.md` bảng phụ thuộc (`order` không được gọi `identity`), ADR-18, ADR-21, ADR-25.
- `docs/plan/README.md` § Điểm cần chủ dự án quyết, dòng "Giới hạn chi nhánh cho đơn (và chuyến)"; đánh giá 13/12 mục 2.4.

## Task

### P24-T01 · Bảng người → vai trò (không viết mã)

- Từ biên bản P18-T01, lập bảng trong `docs/huong-dan/` (không ghi số điện thoại, chỉ chức danh): ai giữ `DISPATCHER`, `ACCOUNTANT`, `DIRECTOR`, `ADMIN`; một người có thể giữ nhiều vai trò.
- Kiểm tra các cặp tách nhiệm vụ còn làm được: người sửa số liệu (BR-22) khác người duyệt; người đề nghị mở kỳ khác người duyệt (BR-25). Với một điều phối viên kiêm lập bảng kê, người duyệt BR-22 phải là HCNS hoặc Ban giám đốc giữ thêm `ACCOUNTANT` hoặc quyền duyệt tương ứng.
- Nếu cần tập quyền khác mặc định (ví dụ điều phối được `statement.export`): chỉnh qua màn quản trị vai trò, ghi lại trong hướng dẫn; **không** sửa dữ liệu khởi tạo trừ khi chủ dự án muốn đổi mặc định (khi đó thêm Đ-xx và sửa tab 7).

### P24-T02 · Giới hạn chi nhánh cho đơn và chuyến

- Chốt cách làm bằng Đ-xx (điểm chặn đang mở trong README). Phương án đề xuất: đưa `branchIds` vào principal lúc đăng nhập (thuộc `shared.security`, mọi phân hệ đọc được) và làm mới khi quản trị đổi chi nhánh của người dùng (cùng cơ chế thu hồi phiên/đổi quyền), để `order`, `dispatch`, `settlement`, `reporting` lọc bằng SQL qua `AccessScope` mà không gọi `identity`.
- Áp cho danh sách và chi tiết đơn, chuyến, bảng điều phối, bảng kê, báo cáo; ngoài phạm vi thì 404 như BR-19.
- Với khách hiện chỉ có một bãi xe, giá trị chính là sẵn sàng cho chi nhánh thứ hai; ưu tiên thấp hơn T03 nếu khách xác nhận "nhóm khách hàng" mới là nhu cầu thật.
- Kiểm thử: IT mỗi màn danh sách với người dùng chỉ có chi nhánh A không thấy dữ liệu chi nhánh B; ma trận quyền không đổi.

### P24-T03 · Phạm vi theo khách hàng (chỉ khi P18-T01 xác nhận)

- Theo đặc tả P18-T05: bảng gán người dùng với khách hàng (ví dụ `identity.user_customers`), đưa vào principal như T02, lọc đơn, chuyến (chuyến ghép nhiều khách: thấy chuyến nhưng chỉ thấy điểm của khách mình), bảng kê, báo cáo.
- Cần ADR hoặc Đ-xx vì đổi mô hình phân quyền; cập nhật tab 3, 7.
- Kiểm thử: không lộ điểm, hàng, bằng chứng của khách khác trên chuyến ghép; xuất Excel chỉ chứa khách được phép.

### P24-T04 · Màn quản trị người dùng

- Gán chi nhánh (đã có) và khách hàng (nếu T03) trên form người dùng; hiện phạm vi hiện tại của người dùng.
- Playwright: tạo người dùng phạm vi hẹp, đăng nhập, kiểm danh sách đơn.

## Tiêu chí ra phase

- [ ] Có bảng người → vai trò được khách xác nhận trước khi tạo tài khoản `prod`.
- [ ] Không còn màn danh sách nào bỏ qua `AccessScope` (grep và IT).
- [ ] Điểm chặn "Giới hạn chi nhánh cho đơn" trong README được gạch, có Đ-xx.

## Điểm chặn / câu hỏi

- Khách giải thích "nhóm khách hàng" (P18-T01). Có thể nhu cầu thật chỉ là "HCNS không xem bảng kê", việc đó làm bằng quyền, không cần T03.
