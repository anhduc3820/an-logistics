# P25 · Thu hồi vỏ pallet và xuất bảng kê cho Misa AMIS

> Sau khảo sát · Chức năng: một phần MDM-09 (kéo lên từ giai đoạn 2), RPT-01 (thêm mẫu xuất) · Cần xong trước: P18-T05 (đặc tả thu hồi pallet), file mẫu nhập liệu AMIS từ kế toán của khách · Nhánh gợi ý: `feat/MDM-09-pallet-return`, `feat/RPT-01-amis-export`

> **Cập nhật 2026-12-14 (ưu tiên hơn nội dung bên dưới nếu vênh):** Đ-50, BR-33: thu ở việc giao, nhập `palletsDelivered` và `palletsReturned`, không theo dõi công nợ vỏ, không thêm `billable_facts`. Lên trước phát hành nếu Gaoqi là khách chiếm 70%.

## Mục tiêu

- Khách Gaoqi yêu cầu thu hồi vỏ pallet (câu 33). Tài xế ghi số vỏ thu về ngay tại điểm, và bảng kê của khách đó có cột giao/thu/chênh lệch.
- Kế toán dùng Misa AMIS (câu 9, 45). Bảng kê xuất được file đúng mẫu nhập của AMIS để không phải gõ lại. Kết nối API AMIS vẫn để sau.

## Đọc trước (bắt buộc)

- Đ-xx của P18-T05 cho thu hồi pallet và các mục tab đã sửa theo nó.
- `docs/02-nghiep-vu.md` BR-12 (yêu cầu theo khách được chép vào việc tại điểm lúc gửi chuyến), BR-13, § Dữ kiện phát sinh.
- `docs/dinh-chinh-dac-ta.md` Đ-07, Đ-08 (sự kiện mang đủ dữ liệu cho bảng kê), Đ-24 (chép lúc xảy ra), Đ-43 (dòng bảng kê, mẫu xuất).
- `docs/06-tich-hop-ben-ngoai.md` § Xuất file (`StatementTemplate`, tối đa 2 mẫu ở giai đoạn 1).
- `docs/mau-bang-ke/` (mẫu bảng kê hiện có).

## Task

### P25-T01 · Thu hồi vỏ pallet

- `masterdata`: cờ "cần thu hồi vỏ pallet" trên khách hàng (migration mới, form khách).
- `dispatch`: lúc gửi chuyến, chép cờ vào việc tại điểm, như yêu cầu bằng chứng (BR-12, Đ-24); khách đổi cờ sau đó thì chuyến đã gửi không đổi.
- Ứng dụng tài xế: ở việc giao (và việc lấy nếu đặc tả nói vậy) của điểm có cờ, bắt buộc nhập "số vỏ pallet thu về" trước khi hoàn thành; đi trong `DriverEvent` (thêm trường cộng thêm, sự kiện cũ vẫn hợp lệ); nhập bù nhập được.
- `execution`: dữ kiện mới (ví dụ `PALLETS_RETURNED`) vào `billable_facts`, cập nhật CHECK bằng migration mới; phát trong `BillableFactsRecorded`.
- `settlement`: cột "pallet giao / vỏ thu / chênh lệch" trên dòng bảng kê và mẫu xuất của khách có cờ.
- `reporting`: danh sách chênh lệch vỏ pallet theo khách, theo tài xế (tuỳ chọn, nếu đặc tả có).
- Kiểm thử: BR mới (ví dụ "điểm có cờ thì không hoàn thành khi thiếu số vỏ") ca đúng và vi phạm; jqwik cho bộ đồng bộ nếu đổi định dạng sự kiện; IT từ sự kiện tới dòng bảng kê.

### P25-T02 · Mẫu xuất bảng kê cho Misa AMIS

- Chủ dự án xin kế toán của khách file mẫu nhập liệu AMIS họ đang dùng (bán hàng/dịch vụ), kèm danh mục mã khách, mã dịch vụ trong AMIS.
- Thêm trường mã khách AMIS trên khách hàng (nếu mẫu cần), và mẫu xuất `AmisStatementExport` cạnh hai mẫu bảng kê hiện có (đây là file nhập liệu, không phải mẫu bảng kê gửi khách, nên không tính vào giới hạn 2 mẫu; ghi vào Đ-xx).
- Không có giá tiền (tính cước đang gác): file chỉ có số lượng theo đơn vị tính AMIS (chuyến, km, tấn); kế toán điền đơn giá trong AMIS. Ghi rõ giới hạn này trong hướng dẫn.
- Kiểm thử: so file xuất với file mẫu (tên cột, định dạng số và ngày Việt Nam); kế toán nhập thử vào AMIS trên một kỳ thật.

## Tiêu chí ra phase

- [ ] Gaoqi xác nhận bảng kê có đủ số vỏ thu về cho một tháng thử.
- [ ] Kế toán nhập được file AMIS không sửa tay.
- [ ] Migration, `openapi.yaml`, tab 2/3/4 cập nhật trong cùng PR.

## Điểm chặn / câu hỏi

- Đặc tả thu hồi pallet (P18-T05): thu ở điểm giao hay điểm lấy, có cần ảnh không, có theo dõi tồn vỏ theo bên nhận không.
- File mẫu AMIS từ khách.
