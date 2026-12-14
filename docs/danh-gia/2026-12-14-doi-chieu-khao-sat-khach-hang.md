# Đối chiếu câu trả lời khảo sát của khách hàng với dự án TMS

Ngày: 14/12/2026. Nguồn: bản scan "Bảng câu hỏi khảo sát – hệ thống quản lý và điều phối vận tải" (5 trang, 68 câu) khách gửi lại; đối chiếu với các tab đặc tả `docs/00…11`, kế hoạch `docs/ke-hoach-phat-trien-du-an.pdf` và mã trên `master` (sau PR #87).

> Lưu ý về nguồn: bản scan có hai trang bị lật ngược và nhiều câu trả lời viết tay. Các câu viết tay mình đọc như sau, cần xác nhận lại với khách nếu dùng làm căn cứ: câu 6 ("vị trí xe, giá cước, khách hàng đánh giá tốt hay không?"), 7 ("có nhiều đơn hàng, có nhiều xe, giá nhập(?), khách hàng đánh giá tốt dịch vụ"), 9 ("Vietmap, Misa AMIS"), 25 ("có (xe ngoài)"), 28 ("xe hỏng có xe lên thay thế, bốc hàng sang"), 45 ("có, đang dùng Misa AMIS"), 46 ("Vmap, có thể"), 52 ("BGĐ + HCNS"), 56 ("tải trên kho ứng dụng"), 57 ("tất cả"), 60 ("từ đầu"), 62 ("hỏi lại giới hạn bao lâu tối đa"), 63 ("hỏi lại"), 65 ("bất kỳ khi nào, báo trước"), 66 ("8h → 21h ảnh hưởng"), 67 ("Cty").

## 1. Kết luận

Phần lõi vận hành (nhận đơn, tách đơn, nhiều điểm lấy/giao, gán xe có kiểm tra tải trọng, xe thuê ngoài, bằng chứng giao hàng, km đầu/cuối, ngoại lệ, chứng từ gốc, bảng kê tháng, sửa sai và chốt kỳ) **khớp tốt** với cách khách đang làm việc. Dữ liệu khách hay tranh chấp (giờ chờ, bốc xếp) đã được ghi đủ và hiện trên bảng kê.

Nhưng có **5 điểm lệch lớn** giữa mong muốn của khách và phạm vi giai đoạn 1 đã chốt, cần chủ dự án quyết trước khi phát hành:

1. **Khách muốn tính cước "từ đầu"** (câu 60), trong khi giai đoạn 1 loại hẳn tính cước, phụ phí, lương chuyến.
2. **Khách muốn ứng dụng tài xế tải trên kho ứng dụng** (câu 56), trong khi thiết kế là PWA (ADR, tab 5).
3. **Khách muốn thông báo qua Zalo + Mail + WeChat** (câu 55) và nhận đơn qua WeChat (câu 11); giai đoạn 1 không gửi Zalo/SMS, danh sách kênh nhận đơn không có WeChat, và bộ gửi Web Push hiện vẫn là bản giả.
4. **60% chuyến là tuyến cố định** (câu 14) nhưng đơn định kỳ (ORD-06) nằm ở giai đoạn 2, và hiện chưa có cả chức năng sao chép đơn.
5. **Khách hàng của công ty muốn tự theo dõi đơn** (câu 54) và **phân quyền theo nhóm khách hàng** (câu 53): tài khoản khách là giai đoạn 3; giới hạn theo chi nhánh chưa làm xong, theo nhóm khách hàng thì chưa có trong mô hình.

Ngoài ra, các câu trả lời làm thay đổi giả định thiết kế (quy mô 7 xe thay vì 20–30, ca đêm 17h–2h, một người điều phối kiêm lập bảng kê) và mở khoá hai ADR đang chờ (Vietmap cho định vị và tìm địa chỉ).

## 2. Bảng đối chiếu từng câu

Ký hiệu: ✅ đáp ứng · 🟡 đáp ứng một phần · ❌ chưa đáp ứng / lệch phạm vi · ❔ khách chưa trả lời hoặc cần hỏi lại.

### A. Tổng quan

| # | Khách trả lời | Đánh giá | Ghi chú |
| --- | --- | --- | --- |
| 1 | Nguyên chuyến, ghép hàng, liên tỉnh | ✅ | Đơn nhiều điểm, ghép đơn vào chuyến, cảnh báo `NO_SHARE_CUSTOMER` (BR-09) |
| 2 | 7 xe sở hữu: 4×2,5T, 1×3,5T, 1×7,1T, 1×7,9T | 🟡 | Giả định thiết kế là 20–30 xe (tab 00). Hệ thống dư sức; xem mục 3.10 về chi phí vận hành |
| 3 | 7 tài xế, không phụ xe; tài xế cố định theo xe, ai nghỉ thì điều người khác | 🟡 | Có cột `fleet.vehicles.default_driver_id` nhưng không dùng ở đâu: màn hình quản trị không hiện, màn gán chuyến không gợi ý sẵn. Xem 3.9 |
| 4 | 12–15 chuyến/ngày, cao điểm > 20 | ✅ | Thấp hơn nhiều mức thiết kế 300 chuyến/ngày |
| 5 | 3 khách thường xuyên, khách lớn nhất 70% | ✅ | Ủng hộ giới hạn 2 mẫu bảng kê |
| 6 | Vị trí xe, giá cước, khách đánh giá dịch vụ | 🟡/❌ | Vị trí xe: có màn bản đồ nhưng nguồn thiết bị (TRK-02) mới là adapter giả. Giá cước: ngoài phạm vi GĐ1. Đánh giá của khách: không có chức năng nào (khiếu nại CLM-01 ở GĐ2) |
| 7 | Nhiều đơn, nhiều xe, khách đánh giá tốt | 🟡 | Không đo được "khách đánh giá" bằng hệ thống. Nên chốt KPI đo được (tab 2, mục Chỉ số vận hành) làm tiêu chí nghiệm thu |
| 8 | 1 bãi xe, 1 điều phối viên | ✅ | Khớp giả định 1 chi nhánh |
| 9 | Vietmap, Misa AMIS | 🟡 | Mở khoá ADR-08 (GPS) và ADR-15 (tìm địa chỉ). Kết nối AMIS ngoài phạm vi GĐ1 (xem 3.8) |
| 10 | "Ngay khi có thể" | ❔ | Không có mốc cứng. Nhưng P03 (AWS) còn chặn, chưa phát hành được |

### B. Tiếp nhận đơn

| # | Khách trả lời | Đánh giá | Ghi chú |
| --- | --- | --- | --- |
| 11 | Zalo, điện thoại, WeChat | 🟡 | `ordering.orders.source_channel` chỉ cho `PHONE, ZALO, EMAIL, OTHER`; thiếu `WECHAT` (đơn WeChat sẽ rơi vào `OTHER`, báo cáo theo kênh mất ý nghĩa) |
| 12 | Điểm lấy, điểm giao, tải trọng xe, số pallet, dài × rộng pallet, giờ lấy/giao | 🟡 | Có `total_pallets`, có `pallet_capacity` của loại xe (cảnh báo `OVER_PALLET_CAPACITY`). **Không có kích thước pallet**, nên không kiểm được pallet ngoại cỡ có xếp vừa thùng không |
| 13 | Báo trước 1 ngày; gấp thì trước ≥ 1 giờ, không thường xuyên | ✅ | Điều phối tạo đơn và gửi chuyến tức thời |
| 14 | Có tuyến cố định, ~60% số chuyến | ❌ | Đơn định kỳ (ORD-06) ở GĐ2; chưa có "sao chép đơn". Xem 3.4 |
| 15 | Phần lớn 1 điểm lấy, có khi 2; giao 1–5 điểm | ✅ | Đơn nhiều điểm, BR-02 |
| 16 | Một khách vừa gửi vừa nhận; còn lại khác nhau | ✅ | BR-01: bên gửi/nhận thuộc khách hoặc nhập tay |
| 17 | Chỉ quản lý tổng kiện | ✅ | Đúng mặc định (tổng kg, m³, kiện) |
| 18 | Đơn lớn: xe nào chạy ghi xe đó | ✅ | Tách đơn ORD-02, BR-03, gom lại trên bảng kê |
| 19 | Ít huỷ; xe đã đến điểm lấy mà huỷ thì tính 50% giá chuyến | 🟡 | Cờ `LATE_CANCEL` kèm km đã chạy đã có (BR-04). Tỷ lệ 50% chưa lưu ở đâu vì chưa có cước |

### C. Điều phối

| # | Khách trả lời | Đánh giá | Ghi chú |
| --- | --- | --- | --- |
| 20 | 1 điều phối viên, làm từ 8h sáng | 🟡 | Ca đêm của tài xế chạy tới 2h (câu 51) mà không ai trực: SOS, việc cần xử lý ban đêm đi đâu? `sos.oncall_user_ids` mặc định rỗng. Xem 3.6 |
| 21 | Chọn theo tải trọng đủ | ✅ | BR-07 |
| 22 | Thiếu xe thì ghép, tối đa 2 khách/xe | 🟡 | Không có giới hạn số khách trên một chuyến; có thể thêm cảnh báo (không chặn) |
| 23 | Thuê ngoài 2–5 chuyến/tháng khi thiếu xe | ✅ | DSP-05 |
| 24 | 1–4 chuyến/xe/ngày, không qua đêm, không liên tỉnh nhiều ngày | 🟡 | Nhưng ca đêm 17h–2h sẽ bị tính `OVERNIGHT_COUNT = 1`. Xem 3.6 |
| 25 | Đầu kéo, xe lạnh, bửng nâng: có (xe ngoài) | ✅ | Chuyến thuê ngoài ghi được loại xe thực dùng |
| 26 | Giờ cấm tải, đường giới hạn tải trọng, kho yêu cầu đặt lịch | 🟡 | Chỉ có giờ nhận hàng của địa điểm (MDM-06). Ràng buộc nâng cao (DSP-08) ở GĐ2 |
| 27 | Điều 5–10 phút nếu có sẵn xe | ✅ | Có chỉ số "Thời gian điều phối"; cần đảm bảo nhập đơn + gửi chuyến không chậm hơn 10 phút (thử khi nghiệm thu) |
| 28 | Xe hỏng có xe khác lên thay, bốc hàng sang | 🟡 | BR-26 chuyển việc chưa làm sang chuyến mới ✅; biên bản bàn giao giữa hai xe (DSP-10) ở GĐ2 |

### D. Thực hiện chuyến

| # | Khách trả lời | Đánh giá | Ghi chú |
| --- | --- | --- | --- |
| 29 | Gọi điện, nhắn Zalo, gửi ảnh | ✅ | Ứng dụng tài xế thay thế; cần quy định "hệ thống là kênh giao việc duy nhất" |
| 30 | Ảnh, phiếu giao có chữ ký hoặc đóng dấu bên nhận | ✅ | BR-12: số ảnh, chữ ký, ảnh biên bản theo từng khách |
| 31 | Ghi nhận và tính phí chờ sau 2 tiếng | 🟡 | `WAIT_MIN` theo điểm ✅, hiện trên bảng kê ✅. **Không có ngưỡng "miễn phí 2 giờ"** để đánh dấu dòng phải tính phí |
| 32 | Tài xế bốc; bên nhận có người/xe nâng thì không tính phí, tài xế tự bốc thì tính | ✅ | `HANDLED_BY` (`DRIVER/WAREHOUSE/HIRED`), ứng dụng mặc định `DRIVER`. Lưu ý: nhập bù/thuê ngoài thiếu giá trị thì máy chủ mặc định `WAREHOUSE`, tức "không tính phí" |
| 33 | Khách Gaoqi cần thu hồi vỏ pallet | ❌ | Thông tin riêng theo khách (MDM-09) ở GĐ2. Nếu Gaoqi là khách 70% thì cần đưa lên. Xem 3.7 |
| 34 | Không thu hộ | ✅ | Đúng phạm vi |
| 35 | Có ghi km, tài xế ghi vào lịch trình xe | ✅ | DRV-07, BR-14 |
| 36 | Giao thừa, khách hẹn lại, kho chưa có hàng, xe hỏng; ít xảy ra | ✅ | `OVER`, `NOT_READY` (BR-13), hẹn lại (BR-05), xe hỏng (BR-26) |
| 37 | Không mất sóng nhiều | ✅ | Thiết kế ngoại tuyến vẫn giữ, chỉ là dư |

### E. Chứng từ & đối soát

| # | Khách trả lời | Đánh giá | Ghi chú |
| --- | --- | --- | --- |
| 38 | Phiếu xuất hàng, biên bản giao nhận; ca ngày trả kho cuối ngày, ca đêm sáng hôm sau | 🟡 | Luồng chứng từ BR-20 ✅. Nhưng chỉ số "chứng từ gốc đúng hạn" cứng **7 ngày** trong view `reporting` (`interval '7 days'`), lỏng hơn nhiều quy định thật (≤ 1 ngày); không có tham số cài đặt |
| 39 | Theo tháng, mẫu tương tự nhau | ✅ | Kỳ tháng, mẫu `STANDARD` |
| 40 | "Ngày lấy, ngày giao xong" | 🟡❔ | Hợp đồng chọn được `FIRST_PICKUP_DONE` hoặc `LAST_DELIVERY_DONE` ✅. Câu trả lời nêu cả hai: cần hỏi từng khách dùng ngày nào |
| 41 | ~2 ngày, điều phối viên làm | 🟡 | Quyền `statement.export`, `period.close`, `period.reopen.request` chỉ có ở vai trò Kế toán (tab 7). Xem 3.5 |
| 42 | Gửi bảng kê đối chiếu; hay tranh chấp phí chờ và bốc vác | ✅ | Đúng chỗ mạnh của hệ thống: giờ đến/bắt đầu có toạ độ và cờ geofence, người bốc xếp, ảnh |
| 43 | Kiểm tra lại và điều chỉnh luôn | ✅ | Sửa sau hoàn thành (BR-22), mở lại kỳ (BR-25), phiên bản |
| 44 | Cước theo chuyến, km, tấn, tuyến; hàng quay đầu, phí chờ, bốc xếp, thêm điểm | 🟡 | Dữ kiện km, tấn, số điểm, chờ, bốc xếp ✅. **Không có khái niệm "tuyến"** và không có dữ kiện "hàng quay đầu" (chiều về có hàng) |
| 45 | Có, đang dùng Misa AMIS | ❌ | Kết nối kế toán ngoài GĐ1. Xem 3.8 |

### F. Đội xe & tài xế

| # | Khách trả lời | Đánh giá | Ghi chú |
| --- | --- | --- | --- |
| 46 | Vietmap, có thể giới thiệu đầu mối | 🟡 | Mở khoá ADR-08. Hiện chỉ có `SimulatedPositionProvider`; km rỗng/km có hàng (câu 57) phụ thuộc phần này |
| 47 | Đăng kiểm, bảo hiểm; tài xế tự kiểm tra rồi báo điều phối | ✅ | FLM-01, BR-21: nhắc 30/15/7 ngày, chặn khi hết hạn |
| 48 | Samsung và iPhone | 🟡 | PWA trên iPhone phải cài vào màn hình chính, thông báo đẩy cần iOS 16.4+; thử thiết bị chưa làm (P17) |
| 49 | Quen dùng điện thoại | ✅ | |
| 50 | Lương theo chuyến | 🟡 | RPT-03 đếm được số chuyến theo tài xế ✅; tính lương ngoài GĐ1 |
| 51 | Ca ngày 8h–20h nghỉ trưa 1h; ca đêm 17h–2h nghỉ 1h; quá giờ tính tăng ca | 🟡 | Ca (`Shift`) chỉ tự mở/đóng theo chuyến, không có khái niệm ca ngày/đêm và giờ chuẩn, nên không ra được giờ tăng ca. Giờ lái (FLM-03) ở GĐ2. Xem 3.6 |

### G. Mong muốn với hệ thống

| # | Khách trả lời | Đánh giá | Ghi chú |
| --- | --- | --- | --- |
| 52 | Ban giám đốc + HCNS | ❔ | Không nhắc Kế toán. Cần ánh xạ người thật vào 5 vai trò. Xem 3.5 |
| 53 | Có phân quyền theo chi nhánh/nhóm khách | ❌ | Lọc theo chi nhánh cho đơn/chuyến chưa làm (đánh giá 13/12, mục 2.4); nhóm khách hàng không có trong mô hình |
| 54 | Khách tự theo dõi đơn, tải chứng từ: có | ❌ | Đường dẫn theo dõi (GĐ2), tài khoản khách CUS-01/03 (GĐ3). GĐ1 chỉ có đường dẫn ảnh `/p/{code}` trên bảng kê |
| 55 | Thông báo tự động: Zalo + Mail + WeChat | ❌ | GĐ1 không gửi Zalo/SMS; thông báo cho khách (GĐ2) chỉ tính SMS/Zalo; chưa có email, chưa có WeChat. Xem 3.3 |
| 56 | Ứng dụng tải trên kho ứng dụng | ❌ | Lệch với quyết định PWA. Xem 3.2 |
| 57 | Ban giám đốc cần tất cả: chuyến/ngày, tỷ lệ đúng hẹn, xe chạy rỗng, sản lượng theo khách | 🟡 | RPT-03 có đủ chỉ số; riêng km rỗng cần thiết bị Vietmap thật |
| 58 | "Chưa hiểu" | ❔ | Cần giải thích danh sách GĐ2 trực tiếp, có thể kèm ví dụ màn hình |
| 59 | (bỏ trống) | ❔ | Chưa xác nhận danh sách GĐ1 là đủ |
| 60 | Tính cước: "từ đầu" | ❌ | Lệch lớn nhất. Xem 3.1 |
| 61 | Sau này đối tác/khách kết nối: có | ✅ | Đã tính ở GĐ3 (PTN-04) |

### H. Dữ liệu, hạ tầng & phối hợp

| # | Khách trả lời | Đánh giá | Ghi chú |
| --- | --- | --- | --- |
| 62 | "Hỏi lại giới hạn bao lâu tối đa" | ❔ | Đang dùng 24 tháng cho ảnh. Gắn với quyết định còn mở Đ-45 |
| 63 | "Hỏi lại" (AWS Singapore) | ❔ | Chưa đồng ý đặt dữ liệu ở Singapore. Chặn P03 |
| 64 | (bỏ trống) | ❔ | Chưa có đầu mối và nhóm nghiệm thu |
| 65 | Bất kỳ lúc nào, báo trước | ✅ | Nên đi theo 1–2 chuyến thật trước khi phát hành |
| 66 | Ảnh hưởng nhất 8h–21h | 🟡 | RTO 4 giờ (tab 8) là dài nếu sự cố rơi vào giờ làm. Ca đêm chạy tới 2h, trùng giờ sao lưu 02:00 |
| 67 | Công ty đứng tên tài khoản AWS | ✅ | Khớp runbook `aws-first-apply.md` (chủ dự án tự làm) |
| 68 | (bỏ trống) | ❔ | Chưa có hình thức bảo trì sau bảo hành |

## 3. Các điểm chưa đáp ứng hoặc chưa tốt, xếp theo mức độ

### Mức cao: lệch phạm vi, cần chủ dự án quyết với khách

#### 3.1 Tính cước "từ đầu" (câu 60, 44, 31, 19, 6)

- **Khách nói:** cần tính cước ngay từ đầu; cước theo chuyến, km, tấn, tuyến; phụ phí hàng quay đầu, chờ (sau 2 giờ), bốc xếp (khi tài xế tự bốc), thêm điểm; huỷ khi xe đã đến tính 50%.
- **Dự án:** tab 00 ghi rõ GĐ1 "không tính cước, phụ phí, chi phí chuyến, lương chuyến". Chỉ ghi dữ kiện (`billable_facts`) để sau này tính.
- **Đã có sẵn:** km, tấn, m³, kiện, pallet, số điểm, phút chờ, phút bốc dỡ, người bốc xếp, huỷ muộn, giao lại, hàng hoàn. Bảng kê đã hiện các cột này.
- **Còn thiếu ngay cả ở mức dữ liệu:**
  - không có **tuyến** (Route), trong khi khách tính cước theo tuyến và 60% chuyến là tuyến cố định;
  - không có dữ kiện **hàng quay đầu** (chuyến về có hàng hay rỗng);
  - không có **ngưỡng miễn phí chờ** (2 giờ) và **tỷ lệ phí huỷ** (50%) theo hợp đồng.
- **Đề xuất:** nói rõ với khách GĐ1 đã có đủ số liệu để kế toán tính tay trên Excel xuất ra. Nếu khách vẫn cần tính trong hệ thống ngay, làm một bản "bảng giá theo hợp đồng" tối thiểu: bảng giá theo tuyến/loại xe + 4 phụ phí, tính ra cột thành tiền trên bảng kê, chưa xuất hoá đơn. Việc này cần ADR mới, phân hệ cước (tab 1), bảng mới và Đ-xx, nên phải ước lượng và đổi lại tiến độ.

#### 3.2 Ứng dụng tài xế trên kho ứng dụng (câu 56, 48)

- **Khách nói:** muốn tải trên kho ứng dụng, không dùng bản web cài lên màn hình.
- **Dự án:** PWA (tab 5); "ứng dụng Android/iOS" nằm trong danh sách không làm ở GĐ1.
- **Rủi ro nếu giữ PWA:** iPhone bắt buộc thêm vào màn hình chính mới đăng nhập được, thông báo đẩy chỉ có từ iOS 16.4, không gửi nền được. Tài xế dùng cả Samsung lẫn iPhone.
- **Đề xuất:** đóng gói chính PWA hiện có, không viết lại. Trên Android dùng Trusted Web Activity để đưa lên Google Play, chi phí thấp. Trên iOS dùng một vỏ native (ví dụ Capacitor) có thêm vài tính năng native như camera và thông báo, vì Apple hay từ chối app chỉ bọc web. Cần ADR mới, tài khoản nhà phát triển do công ty đứng tên, và thêm thời gian duyệt app. Nếu khách chỉ cần "biểu tượng trên máy" thì giải thích PWA đã đáp ứng và để vỏ native sang GĐ2.

#### 3.3 Kênh thông báo và nhận đơn: Zalo, Mail, WeChat (câu 11, 55)

- **Khách nói:** đặt xe qua Zalo, điện thoại, WeChat; muốn thông báo tự động qua Zalo, Mail, WeChat.
- **Hiện trạng:**
  - `source_channel` không có `WECHAT` (migration `V202612061200__ordering_create_tables.sql`, form `orderForm.ts`);
  - GĐ1 không gửi Zalo/SMS; thông báo cho khách (GĐ2) chỉ tính SMS/Zalo, không có email và WeChat;
  - thông báo nội bộ chỉ qua Web Push, và bộ gửi vẫn là `InMemoryPushSender` (ADR-16 chưa chốt).
- **Đề xuất:**
  - thêm `WECHAT` vào CHECK bằng migration mới (không sửa migration cũ), sửa enum frontend và `api/openapi.yaml`;
  - email là kênh rẻ nhất (Amazon SES), có thể đưa vào GĐ1 cho bảng kê và thông báo đơn;
  - Zalo OA và WeChat cần tài khoản doanh nghiệp, phí tin và duyệt mẫu, nên giữ ở GĐ2 nhưng báo khách chi phí;
  - chốt ADR-16 và làm bộ gửi Web Push thật trước khi phát hành, nếu không tài xế sẽ không nhận được báo chuyến mới.

#### 3.4 Tuyến cố định chiếm 60% (câu 14)

- **Hiện trạng:** đơn định kỳ (ORD-06) ở GĐ2. Không có use case hay nút "sao chép đơn". Điều phối viên (chỉ một người, câu 20) sẽ phải nhập lại 60% đơn mỗi ngày.
- **Đề xuất:** làm ngay một bước rẻ trước GĐ2: nút "Tạo đơn tương tự" ở màn chi tiết đơn, điền sẵn khách, điểm và hàng; chỉ sửa ngày giờ. Phần này chỉ ở frontend, dùng lại `CreateOrderUseCase`. Đơn định kỳ thật (lịch lặp) nên đưa lên đầu GĐ2, mức Cao.

#### 3.5 Vai trò và phân quyền thực tế (câu 41, 52, 53)

- **Thực tế của khách:** 1 điều phối viên kiêm lập bảng kê; người dùng là Ban giám đốc và HCNS; không nhắc tới kế toán.
- **Ma trận quyền hiện tại (tab 7):**
  - xuất bảng kê, chốt kỳ, đề nghị mở lại kỳ chỉ có ở `ACCOUNTANT`;
  - duyệt sửa km/giờ chờ vượt ngưỡng (BR-22) do Kế toán làm, và người duyệt phải khác người đề nghị;
  - duyệt mở lại kỳ do Ban giám đốc làm.
- **Hệ quả:** nếu điều phối viên vừa sửa số liệu vừa là "kế toán" thì không tự duyệt được (đúng thiết kế); phải có người thứ hai, ví dụ HCNS hoặc Ban giám đốc, giữ vai trò Kế toán.
- **Phân quyền theo chi nhánh/nhóm khách (câu 53):** lọc theo chi nhánh cho đơn và chuyến chưa có (đã nêu trong đánh giá 13/12, mục 2.4); "nhóm khách hàng" không có trong mô hình. Với 1 bãi xe và 3 khách, cần hỏi lại khách thật sự muốn giới hạn ai không được xem gì (có thể chỉ là "tài xế không thấy giá", "HCNS không thấy bảng kê").
- **Đề xuất:** lập bảng "người thật → vai trò" cùng khách trước khi tạo tài khoản; chỉnh tập quyền qua màn quản trị vai trò (không phải sửa mã). Nếu cần phạm vi theo khách hàng thì đó là ADR/Đ-xx mới.

### Mức trung bình: khớp chưa đúng thực tế vận hành

#### 3.6 Ca đêm 17h–2h và không có người trực (câu 20, 24, 51, 66)

- **Qua đêm sai nghĩa:** `BillableFactsCalculator.overnights()` đếm số lần chuyến chạy qua 00:00. Mọi chuyến ca đêm kết thúc sau nửa đêm sẽ có `OVERNIGHT_COUNT = 1`, trong khi khách nói không có chuyến qua đêm. Nếu sau này có phụ phí qua đêm thì sẽ tính sai. Nên định nghĩa lại thành "qua đêm có nghỉ" hoặc dựa vào ngưỡng giờ (ví dụ chỉ tính khi chuyến còn chạy sau giờ hết ca đêm), làm thành tham số cài đặt.
- **Ngày nghiệp vụ:** chuyến ca đêm xong lúc 1h sẽ rơi sang ngày hôm sau trong báo cáo "chuyến theo ngày" và khi xếp kỳ (BR-23). Cuối tháng, chuyến đêm 31 có thể sang kỳ sau. Cần hỏi khách: chuyến ca đêm thuộc ngày bắt đầu ca hay ngày kết thúc.
- **Tăng ca:** `Shift` không biết giờ chuẩn của ca ngày/đêm, nên không ra được giờ tăng ca mà khách đang trả. Tối thiểu nên có báo cáo giờ ca theo tài xế (giờ mở/đóng ca đã có) để HCNS tự tính.
- **Không ai trực đêm:** điều phối làm từ 8h; SOS và việc cần xử lý từ 17h–2h không có người nhận. `sos.oncall_user_ids` mặc định rỗng, `sos.hotline` rỗng. Phải cấu hình người trực và số hotline trước khi chạy ca đêm, và ghi vào hướng dẫn vận hành.
- **Giờ bảo trì:** khách chịu ảnh hưởng nhất 8h–21h, nhưng tài xế ca đêm còn dùng tới 2h. Lịch triển khai nên là 3h–6h. Sao lưu full lúc 02:00 sát giờ kết thúc ca đêm (không gây gián đoạn, chỉ cần biết). RTO 4 giờ nên được nói rõ với khách.

#### 3.7 Thu hồi vỏ pallet cho khách Gaoqi (câu 33)

Thông tin riêng theo khách (MDM-09) ở GĐ2. Tab 00 đã ghi: "nếu nhiều khách bắt buộc thì đưa lên GĐ1". Cần hỏi Gaoqi có phải khách 70% không. Nếu đúng, làm bản tối thiểu: số pallet giao, số vỏ thu về và chênh lệch trên việc tại điểm và trên bảng kê của khách đó.

#### 3.8 Misa AMIS (câu 9, 45)

Kết nối kế toán ngoài GĐ1. Cách rẻ: thêm một mẫu xuất Excel của bảng kê theo đúng file mẫu nhập liệu của AMIS (danh mục khách theo mã số thuế, dòng dịch vụ), để kế toán nhập vào AMIS không phải gõ lại. Kết nối API AMIS để GĐ2/3.

#### 3.9 Tài xế cố định theo xe (câu 3)

Đã có `default_driver_id` trong DB và API (`VehicleStore`, `VehicleDto`), nhưng:

- frontend quản trị không có trường này (không tìm thấy `defaultDriver` trong `frontend/apps`);
- màn gán chuyến không điền sẵn tài xế mặc định của xe.

Đây là việc nhỏ, giá trị cao với cách làm "xe nào tài xế nấy": hiện trường trong form xe và điền sẵn khi chọn xe ở DSP-02 (vẫn qua kiểm tra BR-08).

#### 3.10 Quy mô thật nhỏ hơn giả định nhiều (câu 2, 3, 4, 8, 20)

7 xe, 7 tài xế, 1 điều phối, 12–15 chuyến/ngày, so với giả định 20–30 xe, ≤ 60 tài xế, ≤ 300 chuyến/ngày. Thiết kế không sai: chạy dư sức trên một máy. Nhưng nên:

- cập nhật bảng giả định ở tab 00 (Đ-xx mới);
- xem lại chi phí AWS hằng tháng ở kế hoạch theo quy mô này (máy nhỏ hơn có đủ không);
- hạ kỳ vọng các phép thử tải k6 còn treo ở P17 cho đúng quy mô thật.

#### 3.11 Chỉ số chứng từ gốc đúng hạn cứng 7 ngày (câu 38)

`V202612121000__reporting_create_views.sql` dùng `interval '7 days'`. Quy định thật của khách: ca ngày nộp cuối ngày, ca đêm nộp sáng hôm sau. Nên đưa thành khoá cài đặt (ví dụ `paperwork.on_time_days = 1`) để chỉ số phản ánh đúng kỷ luật nộp chứng từ.

### Mức thấp: bổ sung nhỏ

- **Kích thước pallet (câu 12):** khách gửi kèm dài × rộng pallet. Có thể thêm vào đơn (tuỳ chọn), chưa cần kiểm tra.
- **Tối đa 2 khách/xe khi ghép (câu 22):** thêm cảnh báo không chặn, theo tham số.
- **Ràng buộc giờ cấm tải, kho đặt lịch (câu 26):** dùng tạm ghi chú và giờ nhận hàng ở địa điểm; ràng buộc thật ở GĐ2 (DSP-08).
- **Biên bản chuyển hàng khi xe hỏng (câu 28):** BR-26 đủ cho vận hành; biên bản DSP-10 ở GĐ2.
- **Mặc định người bốc xếp khi nhập bù/thuê ngoài (câu 32):** máy chủ đặt `WAREHOUSE` khi thiếu giá trị, tức "không tính phí". Theo khách, tài xế mới là người bốc thường xuyên; nên bắt buộc chọn khi nhập bù thay vì mặc định.
- **Đánh giá của khách (câu 6, 7):** không có chức năng nào. Có thể đưa một câu hỏi hài lòng vào đường dẫn theo dõi ở GĐ2.

## 4. Giả định trong tab 00 cần sửa theo câu trả lời

| Giả định hiện tại | Thực tế theo khảo sát | Việc cần làm |
| --- | --- | --- |
| 20–30 xe, ≤ 60 tài xế, ≤ 300 chuyến/ngày | 7 xe, 7 tài xế, 12–20 chuyến/ngày | Đ-xx mới, chỉnh chi phí AWS |
| Nhà cung cấp GSHT chưa biết | Vietmap | Chốt ADR-08, xin đầu mối kỹ thuật Vietmap (khách đồng ý giới thiệu) |
| Tìm địa chỉ: Google / Vietmap / Goong | Khách đang dùng Vietmap | Ưu tiên Vietmap khi chốt ADR-15 |
| Kỳ bảng kê theo ngày hoàn thành điểm giao cuối | Ngày lấy hoặc ngày giao xong | Hỏi từng khách, cấu hình theo hợp đồng |
| Mẫu bảng kê tối đa 2 | Các mẫu tương tự nhau | Giữ nguyên |
| Hàng lạnh, niêm phong, vỏ/pallet để GĐ2 | Gaoqi cần thu hồi pallet; xe lạnh chỉ thuê ngoài | Xem 3.7 |
| AWS Singapore | Khách chưa đồng ý ("hỏi lại") | Hỏi lại trước P03 |
| Không có ứng dụng Android/iOS, không Zalo/SMS, không tính cước | Khách muốn cả ba | Quyết với khách (3.1–3.3) |
| Điện thoại tài xế Android 10+ / iOS 16.4+ | Samsung và iPhone | Thử đúng máy tài xế (P17) |

## 5. Câu hỏi cần hỏi lại khách

1. Tính cước "từ đầu" là cần hệ thống tự ra thành tiền trên bảng kê ngay khi phát hành, hay chỉ cần đủ số liệu để kế toán tính? Bảng giá hiện có theo tuyến/loại xe không, có gửi mẫu được không?
2. Ứng dụng tài xế trên kho ứng dụng là yêu cầu bắt buộc khi phát hành, hay chấp nhận bản cài từ trình duyệt ở GĐ1?
3. Thông báo cho ai, khi nào: cho khách (đã lấy, sắp đến, đã giao) hay cho nội bộ? Zalo OA và WeChat đã có tài khoản doanh nghiệp chưa?
4. Ai làm kế toán, ai duyệt sửa số liệu, ai chốt kỳ? HCNS dùng hệ thống để làm gì?
5. "Phân quyền theo nhóm khách hàng" cụ thể là ai không được xem thông tin gì?
6. Chuyến ca đêm (17h–2h) tính vào ngày nào? Ban đêm ai nhận SOS?
7. Gaoqi có phải khách chiếm 70% không? Thu hồi pallet ghi những gì?
8. Kỳ bảng kê của từng khách tính theo ngày lấy hay ngày giao xong?
9. Có đồng ý lưu dữ liệu trên AWS Singapore không? Ảnh và chứng từ lưu tối đa bao lâu (khách hỏi lại giới hạn tối đa)?
10. Các câu còn trống: 58 (cần giải thích lại danh sách GĐ2), 59, 64 (đầu mối, nhóm nghiệm thu), 68 (bảo trì sau bảo hành).

## 6. Thứ tự đề xuất

> Đã chuyển thành các phase P18…P26 trong `docs/plan/` (2026-12-14), bỏ tính cước theo quyết định chủ dự án. Thứ tự chi tiết xem `docs/plan/README.md` § Các phase sau khảo sát khách hàng.

1. Gặp khách chốt 3.1, 3.2, 3.3, 3.5 và các câu ở mục 5. Đây là thay đổi phạm vi, cần ghi biên bản và cập nhật kế hoạch (Đ-xx, ADR mới) trước khi viết mã.
2. Việc nhỏ làm ngay, không đổi phạm vi: thêm `WECHAT` (3.3), tài xế mặc định theo xe (3.9), "tạo đơn tương tự" (3.4), tham số chứng từ đúng hạn (3.11), sửa định nghĩa qua đêm (3.6), bắt buộc chọn người bốc xếp khi nhập bù.
3. Chốt ADR-08/ADR-15 với Vietmap, làm adapter thật; chốt ADR-16 và làm bộ gửi Web Push thật. Thiếu những phần này thì bản đồ, km rỗng và báo chuyến cho tài xế không dùng được khi phát hành.
4. Cấu hình vận hành ca đêm (người trực SOS, hotline) và lịch bảo trì 3h–6h.
5. Cập nhật bảng giả định tab 00 và chi phí AWS theo quy mô 7 xe.
