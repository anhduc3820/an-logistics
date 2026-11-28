---
name: tms-phase
description: Thực hiện một phase (P00…P17) hoặc một task (Pxx-Tyy) trong docs/plan theo đúng đặc tả. Dùng khi người dùng gõ /tms-phase Pxx hoặc /tms-phase Pxx-Tyy, hoặc bảo "làm phase/task tiếp theo".
---

# Thực hiện phase / task theo plan

Đối số: `Pxx` (cả phase) hoặc `Pxx-Tyy` (một task). Không có đối số: lấy phase đầu tiên trong `docs/plan/README.md` có trạng thái `TODO` hoặc `ĐANG LÀM`, và hỏi người dùng xác nhận trước khi làm.

## 1. Định hướng (không viết mã ở bước này)

1. Đọc `docs/plan/README.md`: bảng trạng thái, phụ thuộc, "Một chỗ khác thứ tự", "Điểm cần chủ dự án quyết".
2. Đọc file phase `docs/plan/Pxx-*.md` toàn bộ.
3. Kiểm tra các phase ở cột "Cần xong trước" đã `XONG`, và mã của chúng thật sự có trong repo (đừng chỉ tin cột trạng thái). Chưa xong thì dừng và báo.
4. Đọc **mọi** mục trong "Đọc trước" của phase, đọc thật (Read/Grep), không lướt. Dùng skill `tms-spec` để biết tra gì ở đâu; câu hỏi cần đọc nhiều file thì giao subagent `spec-navigator`.
5. Xem "Điểm chặn / câu hỏi" của phase. Điểm chặn chạm tới task sắp làm mà chưa gỡ: hỏi người dùng (AskUserQuestion), không làm vòng qua. Làm trước phần không bị chặn (interface, bản giả lập, kiểm thử).
6. Nếu có `docs/plan/chi-tiet/Pxx-*.md` thì đọc; đó là plan chi tiết đã duyệt.

## 2. Plan chi tiết (một lần mỗi phase)

Chưa có file plan chi tiết: dùng skill `superpowers:writing-plans` viết `docs/plan/chi-tiet/Pxx-<tên>.md` theo `docs/plan/chi-tiet/README.md` (có mục **Căn cứ** với trích dẫn `docs/<file>.md:<dòng>` và mục **Lệch so với đặc tả**). Trình người dùng xem trước khi viết mã. Plan chi tiết không được thêm phạm vi ngoài file phase.

## 3. Làm từng task

Với mỗi task `Pxx-Tyy`, theo thứ tự trong file phase (máy chủ và kiểm thử quy tắc trước, API sau, giao diện cuối):

1. Tạo nhánh theo quy ước ở `docs/plan/README.md` § Quy ước task (hỏi trước nếu đang ở nhánh chính và chưa được phép tạo nhánh).
2. Đặt task `ĐANG LÀM (Pxx-Tyy)` trong bảng README (sửa trong cùng nhánh).
3. TDD bằng `superpowers:test-driven-development`: kiểm thử ở mục "Kiểm thử" của task viết trước, tên mang mã BR (`BR07_…`), chạy thấy đỏ, viết mã tối thiểu, chạy xanh.
4. Ngay trước khi viết một migration, entity, endpoint, sự kiện, đánh dấu quyền hay khoá cài đặt: Grep lại đúng định nghĩa trong `docs/` (skill `tms-spec`) và chép đúng tên, kiểu, ràng buộc. Không dựa vào trí nhớ hay vào plan.
5. Gặp chỗ tài liệu im lặng hoặc mâu thuẫn: dừng task, hỏi người dùng. Khi được chốt: sửa tab + thêm Đ-xx (hoặc ADR) trong cùng PR.
6. Chạy kiểm tra: `cd backend && ./mvnw verify`; có giao diện thì thêm `cd frontend && pnpm -r lint typecheck test`. Đỏ thì sửa (dùng `superpowers:systematic-debugging`), không bỏ qua, không tắt kiểm thử.
7. Chạy subagent `spec-reviewer` trên diff của nhánh; sửa mọi phát hiện mức "vi phạm".
8. Chạy skill `tms-done-check` cho task.
9. Commit theo Conventional Commits có mã (`feat(dispatch): DSP-02 … (BR-07)`). Hỏi người dùng trước khi push hoặc mở PR. Mô tả PR theo `.github/pull_request_template.md` (khi đã có), kèm mục Căn cứ.

Task vượt ~400 dòng thay đổi (không tính mã sinh): tách tiếp trong plan chi tiết, mỗi phần một PR.

## 4. Kết thúc phase

1. Kiểm từng ô "Tiêu chí ra phase" bằng bằng chứng (lệnh chạy và kết quả), dùng `superpowers:verification-before-completion`.
2. Đặt trạng thái phase `XONG (yyyy-mm-dd)` trong `docs/plan/README.md`; ghi lại điểm chặn còn mở.
3. Nếu trong phase đã phát hiện plan sai so với tài liệu: sửa file phase (và các phase sau bị ảnh hưởng) trong PR cuối.
4. Báo người dùng: đã xong gì, kiểm thử nào xanh, điểm chặn nào còn, phase kế tiếp là gì.

## Không được

- Không đoán nghiệp vụ, tên, mã lỗi, mã quyền, khoá cài đặt.
- Không thêm lời gọi giữa phân hệ ngoài bảng phụ thuộc ở `docs/01-kien-truc.md`; không JOIN xuyên schema (trừ view `reporting`).
- Không sửa migration đã commit; không sửa ADR cũ.
- Không thêm thư viện mà không ghi lý do trong PR; không thêm hạ tầng mà không có ADR mới.
- Không `terraform apply`, không đặt khoá bí mật, không push lên nhánh chính khi chưa được người dùng cho phép.
