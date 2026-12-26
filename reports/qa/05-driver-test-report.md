# 05. Kiểm thử Driver PWA

Ngày 2026-12-26. Bản build production (`vite build` + `vite preview`, cổng 5174 vì CORS của RustFS local chỉ cho 5173/5174), Chromium giả lập điện thoại 390×844, camera giả, định vị giả lập. Ngữ cảnh trình duyệt tách khỏi Admin.

Tổng 15 ca: **14 PASS, 1 FAIL, 0 BLOCKED**.

| Test case | Feature | Nội dung | Kết quả | Ghi chú |
|---|---|---|---|---|
| UI-DRV-001 | DRV-AUTH-001 | Sai mật khẩu: báo lỗi | PASS |  |
| UI-DRV-002 | DRV-CNS-001 | Đăng nhập, màn đồng ý vị trí, đồng ý, ghi DB | PASS | consent rows=1 |
| UI-DRV-003 | DRV-TRIP-002 | Mở chuyến, nhận chuyến, xem giấy vận tải | PASS | TRIP_SEEN,TRIP_ACCEPTED |
| UI-DRV-004 | DRV-TRIP-003 | Bắt đầu chuyến: thiếu km/ảnh bị chặn; đủ thì ghi DB | PASS |  |
| UI-DRV-005 | DRV-POD-001 | Điểm lấy hàng online: đủ bước, đủ bằng chứng, ghi DB | PASS | TRIP_SEEN,TRIP_ACCEPTED,TRIP_STARTED,STOP_ARRIVED,STOP_WORK_STARTED,TASK_COMPLETED,STOP_DEPARTED |
| UI-DRV-006 | DRV-PWA-002 | Ngoại tuyến: tải lại ứng dụng vẫn mở được và còn chuyến (service worker) | PASS |  |
| UI-DRV-007 | DRV-SYNC-001 | Ngoại tuyến: làm điểm giao đủ bằng chứng, lưu hàng chờ, chưa ghi DB | PASS | Còn 4 mục chờ gửi; thời gian chờ ghi 'Rời điểm' (ms) online,offline=606,10176 |
| UI-DRV-008 | DRV-SYNC-002 | Ngoại tuyến rồi tải lại: hàng chờ không mất | PASS | Còn 4 mục chờ gửi |
| UI-DRV-009 | DRV-SYNC-001 | Có mạng lại: tự đồng bộ, DB đủ sự kiện, không trùng, ảnh đã tải | PASS | events=11; proofs=ODOMETER_PHOTO/1 PHOTO/2 SIGNATURE/1 |
| UI-DRV-010 | DRV-TRIP-005 | Kết thúc chuyến: km cuối nhỏ hơn km đầu bị chặn; đúng thì chuyến hoàn thành, đơn DONE | PASS | COMPLETED/DONE |
| UI-DRV-011 | DRV-SFT-001 | Kết thúc ca và đăng xuất | PASS | shifts open/total=0/1; kết thúc ca ghi nhận sau 11125 ms |
| UI-DRV-012 | DRV-SYNC-002 | Bấm mốc rồi ứng dụng bị tải lại khi đang chờ GPS: thao tác không được mất | FAIL | [BUG-005](bugs/BUG-005.md). sau khi tải lại: không có STOP_ARRIVED trong DB; giao diện: QA-TEST-TX W5J5 Đang trong ca làm việc Đã kết nối mạng Đã đồng bộ tất cả Đồng bộ ngay CHUY… |
| UI-DRV-013 | DRV-SOS-001 | SOS khi ngoại tuyến: báo chưa gửi được và số trực; có mạng thì tới văn phòng | PASS | g · QA-TEST · 1.000 kg Dẫn đường Gọi QA Báo sự cố Chưa gửi được – hãy gọi văn phòng Đã hiểu Chuyến Ca của tôi SOS |
| UI-DRV-014 | DRV-PWA-001 | Màn hình 360px và chế độ chữ to không tràn ngang | PASS |  |
| UI-DRV-015 | DRV-PWA-001 | Manifest và biểu tượng cài đặt PWA tải được | PASS | {"name":"An Logistics – Tài xế","display":"standalone","start":"/driver/","icons":[["any",200]]} |

Ghi nhận thêm:

- Camera không bị khung đen lần nào trong đợt này (spec Playwright của dự án có ghi chú lỗi cũ ENG-206).
- Trên Chromium giả lập, ghi "Rời điểm" khi ngoại tuyến mất khoảng 10 giây (chờ GPS), online khoảng 0,6 giây. Kết thúc ca ghi nhận sau khoảng 11 giây.
- Chưa kiểm trên Android/iOS thật, cài lên màn hình chính, Web Push, camera/GPS thật, hết bộ nhớ máy.
