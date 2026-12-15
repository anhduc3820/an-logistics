# Mẫu bảng kê đối soát theo khách hàng (bản chờ duyệt, M3)

Hai file này để chủ dự án gửi Kế toán của khách hàng duyệt. Số liệu là giả. Kết quả duyệt là đầu vào bắt buộc của P15-T04; giai đoạn 1 có tối đa hai mẫu (tab 6 § Xuất file).

| File | Một dòng là | Dùng khi |
| --- | --- | --- |
| `bang-ke-mau-1-theo-don.xlsx` | một đơn hàng | đối soát khối lượng và quãng đường |
| `bang-ke-mau-2-theo-diem.xlsx` | một điểm lấy/giao của đơn | đối soát thời gian chờ, bốc xếp, bằng chứng |

Khi bảng kê có điểm mang số pallet (khách bật thu hồi vỏ, BR-33, Đ-50) cả hai mẫu thêm ba cột "Pallet giao", "Vỏ pallet thu về", "Chênh lệch vỏ" trước cột "Ghi chú dữ liệu"; hai file mẫu ở đây là bản không có cột này.

Giai đoạn 1 không tính tiền (tab 2 § Dữ kiện phát sinh), nên mẫu không có cột đơn giá hay thành tiền.

## Cần Kế toán trả lời

1. Dùng mẫu 1, mẫu 2, hay cả hai?
2. Cột nào thừa, cột nào thiếu, thứ tự nào?
3. Đơn huỷ muộn và đơn trả hàng hiện chung bảng hay tách bảng riêng?
4. Cột "Ghi chú dữ liệu" (số liệu đã sửa, nhập bù, vào kỳ muộn) có gửi cho khách không?

## Cách các cột được tính

Theo bảng ở `docs/02-nghiep-vu.md` § Dữ kiện phát sinh. Ô trống nghĩa là thiếu dữ liệu (ví dụ không có quãng đường từ thiết bị).

## Sinh lại file

Cần Apache POI trên classpath (đã có trong `backend/pom.xml`):

```bash
cd backend
./mvnw -q dependency:build-classpath -Dmdep.outputFile=target/classpath.txt
java -cp "$(cat target/classpath.txt)" ../ops/seed/MauBangKe.java ../docs/mau-bang-ke
```
