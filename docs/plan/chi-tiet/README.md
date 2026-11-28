# Plan chi tiết theo phase

Thư mục này chứa plan tầng 2: mỗi phase một file `Pxx-<tên>.md`, do agent viết **khi bắt đầu phase** bằng skill `superpowers:writing-plans`, sau khi đã đọc mọi mục "Đọc trước" của phase đó.

Mỗi file plan chi tiết phải có:

1. Header theo mẫu của `superpowers:writing-plans` (Goal, Architecture, Tech Stack, Global Constraints).
2. Mục **Căn cứ**: danh sách trích dẫn `docs/<file>.md:<dòng>` cho mọi bảng, endpoint, sự kiện, quyền, BR, tham số được dùng trong phase. Đây là chỗ người duyệt kiểm plan có khớp đặc tả không.
3. Từng task của file phase (`Pxx-Tyy`) tách thành các bước TDD 2–5 phút: viết kiểm thử đỏ (tên mang mã BR), chạy, viết mã, chạy xanh, commit. Có đường dẫn file chính xác và lệnh chạy cụ thể.
4. Mục **Lệch so với đặc tả**: rỗng nếu không có. Nếu có thì ghi rõ chỗ nào, đã hỏi chủ dự án chưa, và Đ-xx/ADR nào sẽ được thêm.

Không viết plan chi tiết cho phase chưa tới lượt: tên lớp và chữ ký hàm phải dựa trên mã đã có.
