# 09. Kiểm thử ngoại tuyến và đồng bộ

Ngày 2026-12-26. Bản build production có service worker; ngắt mạng bằng `context.setOffline` của Chromium.

Tổng 10 ca: **9 PASS, 1 FAIL, 0 BLOCKED**.

| Test case | Feature | Nội dung | Kết quả | Ghi chú |
|---|---|---|---|---|
| UI-DRV-006 | DRV-PWA-002 | Ngoại tuyến: tải lại ứng dụng vẫn mở được và còn chuyến (service worker) | PASS |  |
| UI-DRV-007 | DRV-SYNC-001 | Ngoại tuyến: làm điểm giao đủ bằng chứng, lưu hàng chờ, chưa ghi DB | PASS | Còn 4 mục chờ gửi; thời gian chờ ghi 'Rời điểm' (ms) online,offline=606,10176 |
| UI-DRV-008 | DRV-SYNC-002 | Ngoại tuyến rồi tải lại: hàng chờ không mất | PASS | Còn 4 mục chờ gửi |
| UI-DRV-009 | DRV-SYNC-001 | Có mạng lại: tự đồng bộ, DB đủ sự kiện, không trùng, ảnh đã tải | PASS | events=11; proofs=ODOMETER_PHOTO/1 PHOTO/2 SIGNATURE/1 |
| UI-DRV-012 | DRV-SYNC-002 | Bấm mốc rồi ứng dụng bị tải lại khi đang chờ GPS: thao tác không được mất | FAIL | [BUG-005](bugs/BUG-005.md). sau khi tải lại: không có STOP_ARRIVED trong DB; giao diện: QA-TEST-TX W5J5 Đang trong ca làm việc Đã kết nối mạng Đã đồng bộ tất cả Đồng bộ ngay CHUY… |
| UI-DRV-013 | DRV-SOS-001 | SOS khi ngoại tuyến: báo chưa gửi được và số trực; có mạng thì tới văn phòng | PASS | g · QA-TEST · 1.000 kg Dẫn đường Gọi QA Báo sự cố Chưa gửi được – hãy gọi văn phòng Đã hiểu Chuyến Ca của tôi SOS |
| E2E-003 | DRV-SYNC-003 | Mất phản hồi sau khi máy chủ đã nhận: gửi lại không tạo bản ghi trùng | PASS | phản hồi bị cắt 2 lần, không trùng, tự gửi lại xong sau 67s |
| TC-DRV-007 | DRV-SYNC-001 | BR-15: gửi lại cùng eventId không ghi lần hai, trả kết quả cũ | PASS | lần 1 ['APPLIED'], lần 2 ['DUPLICATE'] |
| TC-DRV-009 | DRV-SYNC-002 | BR-16: điều phối huỷ đơn khi tài xế offline; sự kiện cũ tới sau tạo SYNC_CONFLICT, không ghi đè | PASS |  |
| TC-DRV-017 | DRV-SYNC-003 | Sự kiện không gửi được: bàn giao lên văn phòng, điều phối xem và xử lý | PASS |  |

Spec Playwright của dự án về ngoại tuyến (tải lại khi mất mạng, đồng bộ lại, sự kiện bị từ chối, hai tài xế một máy, huỷ khi mất mạng) đều đạt.

Đánh giá: hàng chờ, bền qua tải lại, gửi lại và chống trùng hoạt động đúng. Điểm yếu là khoảng chờ GPS trước khi ghi ([BUG-005](bugs/BUG-005.md)). Chưa kiểm trên thiết bị thật, mạng chập chờn lâu ngày, iOS xoá bộ nhớ, hết dung lượng.
