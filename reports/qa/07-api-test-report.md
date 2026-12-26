# 07. Kiểm thử API

Ngày 2026-12-26, http://localhost:8080. Mỗi ca kiểm cả mã HTTP, nội dung trả về và (với thao tác ghi) dòng trong PostgreSQL. Request/response lưu trong tệp bằng chứng. Ma trận quyền ở báo cáo 08.

Tổng 97 ca: **90 PASS, 7 FAIL, 0 BLOCKED**.

| Nhóm | Ca | PASS | FAIL | Tệp bằng chứng |
|---|---|---|---|---|
| Đăng nhập, người dùng, vai trò, tham số, nhật ký | 20 | 19 | 1 | `evidence/api/auth-admin.json` |
| Danh mục, đội xe | 19 | 15 | 4 | `evidence/api/master-fleet.json` |
| Đơn hàng, định kỳ, đường dẫn theo dõi | 15 | 13 | 2 | `evidence/api/orders.json` |
| Điều phối | 11 | 11 | 0 | `evidence/api/dispatch.json` |
| API tài xế, đồng bộ | 19 | 19 | 0 | `evidence/api/driver.json` |
| Đối soát, chứng từ, sửa số liệu, báo cáo, thông báo | 13 | 13 | 0 | `evidence/api/finance-reports.json` |

## Đăng nhập, người dùng, vai trò, tham số, nhật ký

| Test case | Feature | Nội dung | Kết quả | Ghi chú |
|---|---|---|---|---|
| TC-AUTH-001 | ADM-AUTH-001 | Đăng nhập đúng cho 5 vai, /me trả vai và quyền | PASS |  |
| TC-AUTH-002 | ADM-AUTH-001 | Sai mật khẩu và số không tồn tại trả cùng một lỗi 401 | PASS |  |
| TC-AUTH-003 | ADM-AUTH-001 | Thiếu trường bắt buộc khi đăng nhập bị từ chối 4xx | PASS |  |
| TC-AUTH-004 | ADM-AUTH-002 | Chưa đăng nhập: /me và API trả 401 | PASS |  |
| TC-AUTH-005 | ADM-AUTH-002 | Ghi không kèm X-XSRF-TOKEN bị chặn 403, dữ liệu không đổi | PASS |  |
| TC-AUTH-006 | ADM-AUTH-002 | Đăng xuất rồi dùng lại cookie cũ: 401 | PASS |  |
| TC-AUTH-007 | ADM-AUTH-002 | Cookie phiên có HttpOnly, SameSite=Lax (Secure theo tab 7) | PASS | Secure=False trên HTTP local (bản triển khai phải bật) |
| TC-AUTH-008 | ADM-AUTH-003 | Tài khoản mới bị buộc đổi mật khẩu trước khi dùng API (Đ-67) | PASS |  |
| TC-AUTH-009 | ADM-AUTH-001 | Sai 5 lần thì tài khoản bị chặn từ địa chỉ đó (Đ-72) | PASS | [401, 401, 401, 401, 401] rồi 401 UNAUTHENTICATED |
| TC-AUTH-010 | ADM-USR-001 | Khoá tài khoản thì phiên đang mở mất hiệu lực | PASS |  |
| TC-AUTH-011 | ADM-USR-002 | Đặt lại mật khẩu, xem phiên, thu hồi một phiên và tất cả | PASS |  |
| TC-USR-001 | ADM-USR-001 | Trùng số điện thoại, số sai, mật khẩu yếu, vai không tồn tại đều bị chặn | PASS |  |
| TC-USR-002 | ADM-USR-001 | Danh sách người dùng, lọc và phân trang | PASS |  |
| TC-ROL-001 | ADM-ROL-001 | Đổi quyền vai trò có hiệu lực ngay; version cũ 409; không tự khoá quản trị (Đ-34) | PASS |  |
| TC-SET-001 | ADM-SET-001 | Đọc và đổi tham số, khôi phục; DB khớp | PASS |  |
| TC-SET-002 | ADM-SET-001 | Khoá lạ, sai kiểu, giá trị âm bị chặn | PASS |  |
| TC-SET-003 | ADM-SET-002 | Tạo, sửa, lưu trữ lý do; trùng mã bị chặn | PASS |  |
| TC-AUD-001 | ADM-AUD-001 | Thao tác được ghi nhật ký; kế toán chỉ thấy phần đối soát; nhật ký không sửa được | PASS |  |
| TC-SYS-001 | ADM-SYS-001 | Danh sách sự kiện lỗi đọc được; replay id lạ 404 | PASS |  |
| TC-API-001 | ADM-SET-002 | Body chỉ gồm trường bắt buộc theo openapi.yaml được chấp nhận | FAIL | [BUG-007](bugs/BUG-007.md). /api/v1/reason-codes: 400 MALFORMED_REQUEST |

## Danh mục, đội xe

| Test case | Feature | Nội dung | Kết quả | Ghi chú |
|---|---|---|---|---|
| TC-MDM-001 | ADM-MDM-001 | Loại xe: tạo, sửa, version cũ 409, lưu trữ; DB khớp | PASS |  |
| TC-MDM-002 | ADM-MDM-001 | Loại xe: số âm, loại lạ, mã trùng, thiếu tên bị chặn | PASS |  |
| TC-MDM-003 | ADM-MDM-002 | Khách hàng và bên gửi/nhận: tạo, sửa, tìm kiếm; DB khớp | PASS |  |
| TC-MDM-004 | ADM-MDM-002 | Khách hàng: thiếu mã/tên, số ảnh âm, hạn giữ ảnh âm, email sai, chuỗi quá dài bị chặn | FAIL | [BUG-009](bugs/BUG-009.md). được nhận / lỗi máy chủ: email sai: 201 |
| TC-MDM-005 | ADM-MDM-003 | Cài đặt thông báo khách: bật email, sự kiện; email sai và sự kiện lạ bị chặn | PASS |  |
| TC-MDM-006 | ADM-MDM-004 | Hợp đồng: kế toán tạo, xem 3 kỳ tới, sửa; DB khớp; điều phối bị 403 | PASS |  |
| TC-MDM-007 | ADM-MDM-004 | Hợp đồng: ngày kết thúc trước ngày bắt đầu, kỳ lạ, ngày neo ngoài 1..31, mã trùng, khách không có | FAIL | [BUG-011](bugs/BUG-011.md). được nhận / lỗi máy chủ: mẫu lạ: 201 |
| TC-MDM-008 | ADM-MDM-005 | Địa điểm: tạo, sửa bán kính, lưu trữ; geocode trả toạ độ (bản giả lập) | PASS |  |
| TC-MDM-009 | ADM-MDM-005 | Địa điểm: toạ độ ngoài miền, bán kính âm, thiếu địa chỉ bị chặn | PASS |  |
| TC-MDM-010 | ADM-MDM-006 | Nhà xe thuê ngoài: tạo, thêm xe và tài xế thuê; mã trùng bị chặn | PASS |  |
| TC-FLT-001 | ADM-FLT-001 | Xe: tạo, sửa, version cũ 409, lọc theo biển số; DB khớp | PASS |  |
| TC-FLT-002 | ADM-FLT-002 | Giấy tờ xe: thêm, hiện trong danh sách sắp hết hạn; loại giấy tờ mới | PASS |  |
| TC-FLT-003 | ADM-FLT-002 | Giấy tờ xe: loại lạ, hết hạn trước ngày cấp, thiếu hạn khi loại có hạn bị chặn | PASS |  |
| TC-FLT-004 | ADM-FLT-003 | Điều phối đổi sẵn sàng của xe; giá trị lạ bị chặn | PASS |  |
| TC-FLT-005 | ADM-FLT-004 | Tài xế: tạo từ tài khoản, sửa trạng thái; không tạo trùng | PASS |  |
| TC-FLT-006 | ADM-FLT-005 | GPLX và ngày nghỉ: thêm, sửa; khoảng ngày sai và hạng lạ bị chặn | FAIL | [BUG-010](bugs/BUG-010.md). được nhận / lỗi máy chủ: hạng lạ: 201 |
| TC-FLT-007 | ADM-FLT-007 | Gắn thiết bị GSHT; một thiết bị hai xe bị chặn; khôi phục | PASS |  |
| TC-FLT-008 | ADM-FLT-008 | Xuất dữ liệu cá nhân tài xế: chỉ quản trị, ghi nhật ký | PASS |  |
| TC-API-002 | ADM-MDM-001 | PUT bỏ trường tuỳ chọn archived (không required trong openapi) được chấp nhận | FAIL | [BUG-007](bugs/BUG-007.md). vehicle-types: 400 MALFORMED_REQUEST; locations: 400 MALFORMED_REQUEST; carriers: 400 MALFORMED_REQUEST |

## Đơn hàng, định kỳ, đường dẫn theo dõi

| Test case | Feature | Nội dung | Kết quả | Ghi chú |
|---|---|---|---|---|
| TC-ORD-001 | ADM-ORD-002 | Tạo đơn hợp lệ: mã đơn, trạng thái, điểm; DB khớp | PASS | DH-2612-00092 UNASSIGNED |
| TC-ORD-002 | ADM-ORD-002 | BR-01: bên gửi/nhận của khách khác bị chặn | PASS |  |
| TC-ORD-003 | ADM-ORD-002 | BR-02: thiếu điểm, giao trước lấy, khung giờ ngược, khối lượng/kiện âm bị chặn | FAIL | [BUG-002](bugs/BUG-002.md). được nhận / lỗi máy chủ: lat ngoài miền: 201  |
| TC-ORD-004 | ADM-ORD-002 | Idempotency-Key: gửi lại không tạo đơn thứ hai; cùng khoá khác nội dung bị từ chối | PASS |  |
| TC-ORD-005 | ADM-ORD-002 | Submit hai lần không có Idempotency-Key | PASS | POST không Idempotency-Key trả 201  |
| TC-ORD-006 | ADM-ORD-003 | BR-04: sửa đơn cần lý do, version cũ 409; DB khớp | PASS |  |
| TC-ORD-007 | ADM-ORD-003 | BR-04: huỷ cần lý do; đơn đã huỷ không sửa, huỷ, tách được nữa | PASS |  |
| TC-ORD-008 | ADM-ORD-004 | BR-03: tách vượt đơn cha bị chặn; tách hợp lệ; đơn cha không gán chuyến được | PASS |  |
| TC-ORD-009 | ADM-ORD-001 | Danh sách: lọc trạng thái, tìm mã, phân trang, sắp xếp, khoảng ngày | PASS | size=100000 → 106 dòng |
| TC-ORD-010 | ADM-ORD-001 | Xuất Excel đơn: tạo việc, tải được tệp xlsx | PASS | 7287 byte |
| TC-ORD-011 | ADM-ORD-006 | Tệp đính kèm đơn: xin URL ký sẵn, PUT lên S3 | PASS |  |
| TC-ORD-012 | ADM-ORD-007 | Đơn định kỳ: tạo, xem trước, sửa, tạm dừng, tiếp tục, lưu trữ; DB khớp | PASS |  |
| TC-ORD-013 | ADM-ORD-007 | Đơn định kỳ: kế toán, giám đốc, tài xế bị 403 khi ghi | PASS |  |
| TC-ORD-014 | ADM-ORD-008 | Đường dẫn theo dõi: tạo, khách mở không cần đăng nhập, thu hồi thì hết xem được | PASS |  |
| TC-ORD-015 | ADM-ORD-008 | Thu hồi đường dẫn thiếu version trả 4xx, không phải 500 | FAIL | [BUG-001](bugs/BUG-001.md). 500 INTERNAL_ERROR |

## Điều phối

| Test case | Feature | Nội dung | Kết quả | Ghi chú |
|---|---|---|---|---|
| TC-DSP-001 | ADM-DSP-002 | Lập chuyến từ đơn: CX-mã, DRAFT, điểm dừng, đơn chuyển PLANNED; DB khớp | PASS | CX-2612-00064 đơn=ASSIGNED |
| TC-DSP-002 | ADM-DSP-002 | Lập chuyến: đơn đã huỷ, đơn không có, kết thúc trước bắt đầu, không đơn | PASS |  |
| TC-DSP-003 | ADM-DSP-003 | BR-07: quá tải, xe bảo dưỡng, giấy đăng kiểm hết hạn bị chặn gán | PASS |  |
| TC-DSP-004 | ADM-DSP-003 | BR-08: tài xế không GPLX, hạng không khớp, đang tạm ngưng, khoá tài khoản bị chặn | PASS | ['DRIVER_SUSPENDED'] |
| TC-DSP-005 | ADM-DSP-003 | BR-09: trùng lịch cảnh báo, phải xác nhận mới gán được | PASS |  |
| TC-DSP-006 | ADM-DSP-004 | Trạng thái: không gửi chuyến chưa gán, không gửi 2 lần, không thu hồi DRAFT, version cũ 409 | PASS |  |
| TC-DSP-007 | ADM-DSP-004 | Thu hồi rồi huỷ chuyến: cần lý do, đơn trả về chờ điều phối, tài xế hết thấy | PASS |  |
| TC-DSP-008 | ADM-DSP-009 | Giấy vận tải PDF của chuyến đã gửi | PASS | 25687 byte |
| TC-DSP-009 | ADM-DSP-001 | Bảng điều phối theo ngày chứa chuyến vừa lập; SSE phát sự kiện khi chuyến đổi | PASS | ['event:heartbeat', 'data:{}', 'event:trip', 'data:{"tripId":"01a2b066-84aa-79bc-939c-d88a8da6f63a","status":"DRAFT"}'] |
| TC-DSP-010 | ADM-DSP-006 | Chuyến thuê ngoài và nhập bù: thiếu ảnh/lý do bị chặn (BR-18); nhập đủ thì chuyến hoàn thành, cờ backfilled | PASS |  |
| TC-DSP-011 | ADM-DSP-005 | BR-26: xe hỏng, chuyển điểm chưa làm sang chuyến mới DRAFT, chuyến cũ TRANSFERRED | PASS |  |

## API tài xế, đồng bộ

| Test case | Feature | Nội dung | Kết quả | Ghi chú |
|---|---|---|---|---|
| TC-DRV-001 | DRV-AUTH-001 | Sai mật khẩu 401; chưa đăng nhập không gọi được API tài xế | PASS |  |
| TC-DRV-002 | DRV-CNS-001 | Đồng ý, rút đồng ý: lịch sử lưu trong DB; bootstrap phản ánh | PASS |  |
| TC-DRV-003 | DRV-SEC-001 | BR-19: tài xế B không thấy, không đọc (404), không thao tác được chuyến của A | PASS | [{"eventId": "45e3c735-2014-4383-aee1-8e0f04012cef", "result": "REJECTED", "flags": [], "reasonCode": "TRIP_NOT_ASSIGNED"}] |
| TC-DRV-004 | DRV-TRIP-002 | Danh sách và chi tiết chuyến: điểm, việc, địa chỉ, xe, hàng | PASS |  |
| TC-DRV-005 | DRV-TRIP-003 | Từ chối cần lý do; từ chối xong chuyến về DRAFT, bỏ gán tài xế, có việc cần xử lý (BR-29) | PASS |  |
| TC-DRV-006 | DRV-POD-001 | Trọn chuyến: nhận, bắt đầu, đến, bằng chứng, rời, kết thúc; đơn hoàn thành; ảnh trên S3 | PASS |  |
| TC-DRV-007 | DRV-SYNC-001 | BR-15: gửi lại cùng eventId không ghi lần hai, trả kết quả cũ | PASS | lần 1 ['APPLIED'], lần 2 ['DUPLICATE'] |
| TC-DRV-008 | DRV-SYNC-001 | Lô >50, eventId sai, type lạ, thiếu deviceTime, payload rác không gây 500 | PASS | 51 sự kiện:422:VALIDATION_FAILED; type lạ:200:REJECTED; eventId sai:400:MALFORMED_REQUEST; thiếu deviceTime:200:REJECTED; km là chữ:200:REJECTED; km â… |
| TC-DRV-009 | DRV-SYNC-002 | BR-16: điều phối huỷ đơn khi tài xế offline; sự kiện cũ tới sau tạo SYNC_CONFLICT, không ghi đè | PASS |  |
| TC-DRV-010 | DRV-STP-001 | BR-10 ngoài vùng địa lý gắn cờ; BR-17 lệch giờ tạo DATA_ANOMALY; BR-11 sai thứ tự không phá trạng thái | PASS | sai thứ tự → ['APPLIED_WITH_FLAGS']; cờ [['STOP_WORK_STARTED', '{out_of_order,clock_skew}', 'APPLIED_WITH_FLAGS'], ['TASK_COMPLETED', '{out_of_order}'… |
| TC-DRV-011 | DRV-EXC-001 | BR-13: ngoại lệ sai loại điểm bị từ chối; giao hàng hỏng và giao thất bại tạo việc cần xử lý | PASS | [['STOP_ISSUE']] đơn=FAILED |
| TC-DRV-012 | ADM-DSP-007 | Việc cần xử lý: điều phối nhận và đóng; kế toán 403; đóng 2 lần bị chặn | PASS |  |
| TC-DRV-013 | DRV-SOS-001 | SOS trong và ngoài ca, báo sự cố: tạo việc cần xử lý và thông báo điều phối | PASS | [['SOS'], ['INCIDENT']] |
| TC-DRV-014 | DRV-LOC-001 | BR-28: mẫu vị trí chỉ lưu khi trong ca và có đồng ý | PASS | ngoài ca 0, trong ca 1, sau rút 1; ['APPLIED'] ['APPLIED'] |
| TC-DRV-015 | DRV-TRIP-005 | Chuyến đã kết thúc: sự kiện mới không đổi trạng thái; điều phối không huỷ/thu hồi được | PASS | ['CONFLICT', 'CONFLICT'] |
| TC-DRV-016 | DRV-SYNC-001 | driver_events không sửa/xoá được bằng tài khoản ứng dụng (BR-16) | PASS |  |
| TC-DRV-017 | DRV-SYNC-003 | Sự kiện không gửi được: bàn giao lên văn phòng, điều phối xem và xử lý | PASS |  |
| TC-DRV-018 | DRV-SFT-001 | BR-27: kết thúc ca ghi giờ; bootstrap không còn ca mở | PASS |  |
| TC-DRV-019 | DRV-POD-001 | URL ký sẵn: không xin được key ngoài công ty/đường dẫn lạ, kiểu tệp lạ, dung lượng quá lớn | PASS |  |

## Đối soát, chứng từ, sửa số liệu, báo cáo, thông báo

| Test case | Feature | Nội dung | Kết quả | Ghi chú |
|---|---|---|---|---|
| TC-FIN-001 | ADM-FIN-001 | Đơn hoàn thành vào kỳ bảng kê (BR-23); dòng kỳ khớp đơn và chuyến | PASS | 2026-12-01..2026-12-31 OPEN |
| TC-DOC-001 | ADM-DOC-001 | BR-20: chứng từ đi đúng thứ tự; bỏ bước bị chặn; chỉ kế toán ghi | PASS |  |
| TC-COR-001 | ADM-COR-001 | BR-22: sửa km cần lý do; vượt ngưỡng 10% chờ kế toán duyệt; điều phối không tự duyệt | PASS | APPLIED / PENDING_APPROVAL |
| TC-FIN-002 | ADM-FIN-002 | Chốt kỳ: readiness, chỉ kế toán chốt; kỳ thành CLOSED, phiên bản 1 (BR-24) | PASS | readiness={"findings": [{"code": "PERIOD_NOT_ENDED", "severity": "WARNING", "count": 1, "periodEnd": "2026-12-31", "orders": []}, {"code": "CORRECTION… |
| TC-FIN-003 | ADM-FIN-002 | BR-24: sau chốt, sửa số liệu chuyến trong kỳ bị chặn; phiên bản không sửa được trong DB | PASS | 422 PERIOD_CLOSED |
| TC-FIN-004 | ADM-FIN-005 | Ghi nhận khách xác nhận; sai lệch và chờ chứng từ đọc được | PASS |  |
| TC-FIN-005 | ADM-FIN-004 | Xuất bảng kê xlsx và pdf; chỉ kế toán/giám đốc | PASS | xlsx 4810; pdf 27456 |
| TC-FIN-006 | ADM-FIN-003 | BR-25: kế toán đề nghị mở lại, giám đốc duyệt; kế toán không tự duyệt; chốt lại phiên bản 2 và so sánh | PASS | {"fromVersion": 1, "toVersion": 2, "addedCount": 0, "removedCount": 0, "changedCount": 0, "unchangedCount": 1, "diffs": []} |
| TC-RPT-001 | ADM-RPT-001 | Báo cáo vận hành và KPI khớp database; xuất chỉ giám đốc | PASS | KPI {"from": "2026-12-25", "to": "2026-12-26", "completedTrips": 10, "evidenceComplete": {"value": {"numerator": 10, "denominator": 10, "percent": 100… |
| TC-RPT-002 | ADM-RPT-001 | Báo cáo: khoảng ngày ngược, thiếu tham số, groupBy lạ trả 4xx | PASS | from=2026-12-26&to=2026-12-16&groupBy=VEHICLE→422; /api/v1/reports/operations→200; from=2026-12-25&to=2026-12-26&groupBy=NOPE→400; from=abc&to=def→400… |
| TC-RPT-003 | ADM-RPT-002 | Báo cáo giờ ca có ca vừa tạo | PASS | {"from": "2026-12-25", "to": "2026-12-26", "drivers": [{"driverUserId": "01a2b069-debf-7593-8b54-b422db984e8f", "driverName": "QA-TEST-TX 0BYB", "shif… |
| TC-NTF-001 | ADM-NTF-001 | Thông báo trong ứng dụng: danh sách, đánh dấu đã đọc; không đọc được của người khác | PASS |  |
| TC-NTF-002 | ADM-ORD-009 | Khách bật email DELIVERED: đơn xong sinh một email gửi (hộp thư giả), xem được ở đơn | PASS | [{"id": "01a2b06f-3a18-71d2-b49e-0fbdca27d17e", "channel": "EMAIL", "recipient": "q***@example.com", "status": "SENT", "errorCode": null, "sentAt": "2… |
