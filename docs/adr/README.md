# Quyết định kiến trúc (ADR)

Thư mục này chứa mỗi quyết định kiến trúc trong một file. Mục lục và trạng thái tổng hợp nằm ở [tab 11](../11-adr.md).

## Khi nào phải viết ADR

- Chọn hoặc đổi một công nghệ, thư viện nền, dịch vụ hạ tầng (AGENTS.md: không thêm dịch vụ hạ tầng khi chưa có ADR).
- Đổi một nguyên tắc kiến trúc ở tab 1: ranh giới phân hệ, cách giao tiếp giữa phân hệ, nơi lưu trạng thái.
- Đổi một quyết định đã có ADR, kể cả khi chỉ đổi một phần.
- Sau mốc M1, mọi thay đổi quyết định kỹ thuật đều cần ADR mới (tab 0, mục "Hiệu lực").

Không cần ADR cho:
- quy tắc nghiệp vụ: ghi ở tab 2, mã BR-xx;
- sửa chỗ vênh trong tài liệu: ghi ở [đính chính](../dinh-chinh-dac-ta.md), mã Đ-xx;
- thư viện nhỏ dùng ở một chỗ: ghi lý do trong PR.

Khi một mục Đ-xx làm đổi quyết định kỹ thuật thì phải có ADR đi kèm (ví dụ Đ-20 → ADR-18, Đ-24 → ADR-22).

## Trạng thái

| Trạng thái | Nghĩa |
| --- | --- |
| Đề xuất | Đã có phương án, chờ chốt ở mốc ghi kèm (M1, M2…). Vẫn lập trình theo phương án này |
| Chờ thử nghiệm | Chưa chọn được; có tiêu chí và thời điểm chọn. Mã phải đi qua interface để đổi được |
| Đã chốt | Có hiệu lực. Muốn đổi thì viết ADR mới |
| Thay thế một phần bởi ADR-NN | Phần ghi trong đầu file đã hết hiệu lực; phần còn lại vẫn đúng |
| Thay thế bởi ADR-NN | Hết hiệu lực, giữ lại để biết lý do lúc đó |

Chuyển trạng thái thì sửa dòng **Trạng thái** và thêm một dòng vào mục **Lịch sử**. Không viết lại phần Bối cảnh, Quyết định đã chốt: nếu nội dung đổi thì viết ADR mới, rồi ghi chú ở chỗ bị thay (dạng `> Thay bởi ADR-NN: …`).

## Đặt tên và đánh số

- File: `ADR-NN-ten-ngan-khong-dau.md`, số tăng dần, không dùng lại số.
- Tên ADR là một câu quyết định ("Sao lưu bằng pgBackRest…"), không phải tên chủ đề ("Sao lưu").
- Thêm ADR thì thêm một dòng vào bảng ở tab 11 trong cùng PR.
- Mã ADR ghi trong commit và PR liên quan, ví dụ `docs(adr): ADR-24 …`.

## Mẫu

```markdown
# ADR-NN: <tên quyết định>

- **Ngày:** YYYY-MM-DD
- **Trạng thái:** Đề xuất (chốt ở Mx) | Chờ thử nghiệm (chọn ở …) | Đã chốt | Thay thế một phần bởi ADR-MM | Thay thế bởi ADR-MM
- **Thay thế:** ADR/đoạn đặc tả bị thay, hoặc –
- **Liên quan:** ADR-xx · Đ-xx · BR-xx, NFR-xx · tab x

## Bối cảnh
Vấn đề gì, ràng buộc gì (chi phí, một người vận hành, pháp lý, quy mô 20–30 xe…).

## Quyết định
Chọn gì, trong phạm vi nào. Đủ cụ thể để người lập trình làm theo được.

## Phương án đã xem xét
- **A:** ưu / nhược, lý do không chọn.
- **B:** …

## Hệ quả
Phải làm thêm gì, đánh đổi gì, kiểm thử nào bảo vệ quyết định này.

## Xem lại khi
Dấu hiệu cụ thể (số đo, sự kiện) cho thấy quyết định cần xem lại.

## Lịch sử
- YYYY-MM-DD: tạo, trạng thái …
```

Với ADR ở trạng thái **Chờ thử nghiệm**, thêm hai mục trước **Hệ quả**:
- **Tiêu chí chọn:** đo cái gì, ngưỡng nào, ai quyết.
- **Kết quả:** để trống cho tới khi thử xong; điền số liệu thật và phương án được chọn.
