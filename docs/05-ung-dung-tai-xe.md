# 5. Ứng dụng tài xế (PWA) & đồng bộ

Ứng dụng tài xế là một PWA **ghi trước trên máy, gửi sau**: mọi thao tác được lưu vào IndexedDB và hiện kết quả ngay, sau đó bộ đồng bộ gửi lên máy chủ khi có mạng. Nhờ vậy tài xế làm việc bình thường ở nơi mất sóng, và gửi lại nhiều lần cũng không ghi trùng.

## Thành phần

| Thành phần | Công nghệ | Vai trò |
| --- | --- | --- |
| Vỏ ứng dụng | React 19 + Vite 8, `vite-plugin-pwa` (Workbox, chiến lược `injectManifest`), đường dẫn gốc `/driver/`; build thành file tĩnh, Caddy phục vụ | File giao diện được lưu sẵn (precache) nên mở được khi không có mạng |
| Dữ liệu trên máy | IndexedDB qua Dexie; giao diện đọc bằng `useLiveQuery` | Bảng `trips`, `stops`, `tasks`, `outbox` (sự kiện chờ gửi), `blobs` (ảnh chờ tải), `handedOver` (việc đã bàn giao cho văn phòng), `meta` (người đang có chuyến trên máy, cursor đồng bộ, tham số, số gọi trực SOS) |
| Bộ đồng bộ | Mã TypeScript chạy trong trang, không dựa vào Background Sync | Gửi ảnh, gửi sự kiện, kéo thay đổi; chạy khi có mạng và ứng dụng đang mở |
| Service Worker | Workbox | Precache giao diện, nhận thông báo đẩy, mở đúng chuyến khi bấm thông báo. Không lưu phản hồi API vào cache |
| Camera, chữ ký | `getUserMedia` + canvas; `signature_pad` | Chụp trực tiếp, nén, in giờ và toạ độ lên ảnh |

Android Chrome có Background Sync, iPhone thì không. Vì vậy thiết kế không phụ thuộc vào nó; nếu trình duyệt hỗ trợ thì đăng ký thêm như một lợi ích phụ.

## Luồng đồng bộ

*Luồng đồng bộ · ghi trước, gửi sau*

```mermaid
sequenceDiagram
  actor TX as Tài xế
  participant UI as Giao diện PWA
  participant IDB as IndexedDB (outbox, blobs)
  participant SY as Bộ đồng bộ
  participant S3 as Amazon S3
  participant API as Máy chủ /api/v1/driver
  TX->>UI: bấm thao tác
  UI->>IDB: ghi sự kiện + cập nhật bản sao (một giao dịch)
  UI-->>TX: hiện kết quả ngay
  SY->>API: POST /driver/uploads (xin URL ký sẵn)
  SY->>S3: PUT ảnh kèm SHA-256
  SY->>API: POST /driver/events:batch (≤ 50, theo deviceTime)
  API-->>SY: kết quả từng sự kiện
  SY->>IDB: xoá sự kiện đã nhận khỏi outbox
  SY->>API: GET /driver/trips?since=
  API-->>SY: thay đổi từ điều phối
  SY->>IDB: ghi đè bản sao bằng trạng thái máy chủ
```

1. Khi tài xế bấm, ứng dụng tạo sự kiện có `eventId` (UUIDv7), `deviceTime` và vị trí; lưu vào `outbox` cùng giao dịch IndexedDB với việc cập nhật bản sao trạng thái trên máy, rồi hiện kết quả ngay.
2. Bộ đồng bộ chạy ngay sau thao tác, khi trang hiện lại (`visibilitychange`), khi có mạng (`online`), và mỗi 20 giây nếu còn việc chờ. Chỉ một vòng đồng bộ chạy tại một thời điểm (khoá bằng Web Locks API). Sau lỗi mạng hoặc lỗi máy chủ, ứng dụng chờ 20, 40, 80, 160 rồi 300 giây (lệch ngẫu nhiên tối đa 10 %, theo `Retry-After` nếu có, không quá 300 giây) trước khi tự gửi lại; thời gian chờ lưu trên máy nên tắt mở ứng dụng không làm mất. Chỉ nút "Đồng bộ ngay", lúc có mạng lại và SOS bỏ qua thời gian chờ. Mỗi yêu cầu có thời hạn (sự kiện và chuyến 30 giây, ảnh 120 giây); quá hạn tính như lỗi mạng.
3. Ảnh được tải trước: xin URL ký sẵn, `PUT` thẳng lên S3 kèm checksum SHA-256, đánh dấu đã tải. Sự kiện chỉ được gửi khi mọi ảnh nó tham chiếu đã lên S3. Lỗi mạng, `5xx` và địa chỉ hết hạn là tạm thời, thử lại mãi. Lỗi mạng hoặc quá thời hạn dừng việc tải ảnh của lượt đó, để các sự kiện không phải chờ thêm. Ảnh thành `FAILED` khi dữ liệu trên máy không đọc được hoặc khác mã SHA-256 lúc chụp, khi yêu cầu xin địa chỉ bị từ chối (`400`, `413`, `422`), hoặc khi S3 trả `403` ở hai địa chỉ mới liên tiếp: sự kiện của nó bị cách ly như ở bước 4 và các sự kiện sau vẫn được gửi.
4. Sự kiện gửi theo lô tối đa 50, đúng thứ tự `deviceTime`. Sự kiện còn chờ ảnh thì mọi sự kiện sau nó cũng chờ. Riêng `LOCATION_SAMPLES` được gửi vượt hàng; nếu bị từ chối khi đang vượt hàng thì ứng dụng giữ lại để gửi tiếp (Đ-41). `SOS_RAISED` đi trước tất cả, một mình trong yêu cầu (xem mục SOS). Máy chủ xử lý từng sự kiện trong giao dịch riêng và trả kết quả cho từng cái; sự kiện đã nhận (kể cả trùng) bị xoá khỏi `outbox`.
   - Khi máy chủ từ chối cả yêu cầu (`400`, `413`, `422`), hoặc trả `500` ba lần liền cho cùng một sự kiện đầu lô, ứng dụng gửi từng sự kiện rồi chia đôi lô để tìm sự kiện hỏng. Sự kiện đó thành `QUARANTINED`: nằm lại trên máy, không tự gửi nữa, không chặn sự kiện sau, việc tài xế đã làm vẫn hiện trên máy. Chỉ cách ly khi máy chủ có nhận sự kiện khác trong cùng lượt; nếu mọi thứ đều lỗi thì là máy chủ hỏng và ứng dụng chờ như bước 2.
   - Kết quả ứng dụng không biết thì sự kiện cũng bị cách ly; thiếu kết quả thì sự kiện vẫn chờ. Không sự kiện nào bị xoá khi chưa có kết quả cuối.
5. Sau khi gửi, ứng dụng kéo thay đổi bằng `GET /driver/trips?since=` và ghi đè bản sao trên máy bằng trạng thái từ máy chủ. Thay đổi từ điều phối (thêm điểm, đổi thứ tự, huỷ, gắn đơn trả hàng vào chuyến theo Đ-17) hiện thành thông báo và tài xế phải bấm "Đã xem".
6. Màn hình luôn hiện số thao tác chờ gửi. Còn việc chờ quá [sync.pending_warn_min = 30] phút thì nhắc tài xế mở ứng dụng ở nơi có sóng. Khi còn việc bị cách ly trên máy, thanh đồng bộ báo số mục và không hiện "Đã đồng bộ tất cả". Đăng xuất: xem bước 10.
7. Chuyến và người liên hệ trên máy bị xoá khi đăng xuất, khi hết hoặc bị thu hồi phiên (`401`), và khi người khác đăng nhập trên cùng máy; hàng chờ gửi giữ nguyên, xem bước 8. Mở lại ứng dụng lúc mất sóng thì dùng phiên lưu lần gần nhất để xem chuyến (Đ-37). Riêng khi tài khoản còn mật khẩu do quản trị đặt, ứng dụng bỏ phiên lưu này (chuyến và hàng chờ vẫn còn), nên mở lại lúc mất sóng không vào được chuyến.
8. Mỗi sự kiện mang mã người bấm (`ownerUserId`), lấy từ người đang có chuyến trên máy trong cùng giao dịch ghi; không biết là ai thì không ghi. Bộ đồng bộ chỉ gửi việc, SOS và ảnh của người đang đăng nhập. Người đăng nhập được kiểm lại trước mỗi yêu cầu; hết phiên hoặc đổi người giữa lượt thì lượt dừng. Từ lúc hết phiên tới lúc máy chủ cho biết ai vừa đăng nhập, không tab nào gửi gì. Việc của người khác nằm lại trên máy tới khi chính người đó đăng nhập lại, không tính vào số chờ gửi và không chặn đăng xuất; thanh đồng bộ chỉ báo số lượng, không nêu tên.
   - Máy nâng cấp từ bản cũ: sự kiện đang chờ được gán cho người đang có chuyến trên máy; không rõ là ai thì bị cách ly với lý do `OWNER_UNKNOWN`, không bao giờ đi theo `events:batch` mà được bàn giao cho văn phòng (bước 9).
   - Không mở hoặc không nâng cấp được dữ liệu trên máy (thường do hết bộ nhớ) thì ứng dụng báo rõ; dữ liệu cũ còn nguyên và lần mở sau thử lại.
9. **Bàn giao cho văn phòng (Đ-62).** Sau mỗi lượt gửi, việc `REJECTED` và `QUARANTINED` của người đang đăng nhập được gửi tới `POST /driver/events/undeliverable`, kèm lý do máy chủ đã trả. Ứng dụng chỉ xoá khỏi máy (cùng ảnh) những mã được xác nhận, rồi báo "Đã chuyển n mục cho văn phòng kiểm tra". Văn phòng chưa nhận được thì lượt tự động thử lại sau 5 phút.
   - Việc bị cách ly đã bàn giao để lại một dòng trong `handedOver`, để việc tài xế đã làm không hiện lại như chưa làm. Dòng này mất cùng chuyến, khi đăng xuất và khi người khác đăng nhập; hết phiên (`401`) thì còn.
   - Việc thiếu ảnh được báo một lần nhưng ở lại máy, vì tài xế còn chụp lại được. Chụp lại xong mà máy chủ vẫn không nhận thì báo lại với ảnh mới; máy chỉ xoá khi văn phòng đã giữ đúng nội dung mới.
   - Việc `OWNER_UNKNOWN` được báo ở lượt gửi của người đang đăng nhập, không kèm tên tài xế, rồi ảnh của nó được tải lên. Máy chỉ xoá khi văn phòng đã xác nhận và mọi ảnh đã lên kho hoặc không còn đọc được; chưa xong thì thử lại sau 5 phút. Lượt gửi lúc đăng xuất bỏ qua các việc này, nên chúng không chặn đăng xuất.
   - `LOCATION_SAMPLES` bị từ chối không bàn giao: ứng dụng xoá và chỉ gửi số lượng cùng lý do vào `client-logs`, không có toạ độ.
   - Máy chủ cũ trả `404` thì việc nằm lại trên máy và chặn đăng xuất như trước.
10. **Đăng xuất** chạy một lượt gửi không theo thời gian chờ, đợi lượt đang chạy nếu có, và tách sự kiện hỏng ngay ở lỗi `500` đầu tiên. Sau lượt đó, việc máy chủ đã trả lời mà không nhận, cùng phần còn lại của hàng chờ, được bàn giao với lý do `NOT_ACCEPTED`.
    - Lỗi tạm thời (mất mạng, `408`, `429`, `502`–`504`, kho ảnh lỗi): chưa đăng xuất được, màn hình nói đang chờ mạng.
    - Có ảnh không gửi được: ứng dụng hỏi trước khi bỏ ảnh.
    - Văn phòng trả lỗi khác hoặc xác nhận thiếu: vẫn đăng xuất được. Ứng dụng báo còn bao nhiêu mục nằm lại trên máy, có SOS thì hiện số trực. Các mục đó giữ nguyên tên tài xế và được bàn giao ở lần người đó đăng nhập sau.
11. **Phải cập nhật ứng dụng (`426`, Đ-03).** Yêu cầu nào trong lượt nhận `426` cũng tính là phải cập nhật: không hỏi bỏ ảnh, không bàn giao gì ngoài SOS. Ngoại lệ của Đ-03 là `events:batch` (vẫn xử lý) và `events/undeliverable` (luôn trả `200`, Đ-62).

Mọi yêu cầu gửi header `X-App-Version` (Đ-03). Yêu cầu bằng chứng của từng việc (số ảnh, chữ ký, ảnh biên bản, tên người nhận, thu chứng từ) đi kèm việc trong `/driver/trips`: đây là bản `dispatch` chép từ khách lúc gửi chuyến, nên ứng dụng và máy chủ luôn kiểm cùng một quy tắc (Đ-24).

## Loại sự kiện

Mọi sự kiện có các trường chung `eventId`, `type`, `tripId`, `stopId?`, `stopTaskId?`, `deviceTime`, `location? {lat, lon, accuracyM}`, `appVersion`, `payload`. Cột "Tiền điều kiện" được kiểm tra cả trên máy và ở máy chủ.

| `type` | `payload` | Tiền điều kiện | Kết quả ở máy chủ |
| --- | --- | --- | --- |
| `TRIP_SEEN` | – | Chuyến `DISPATCHED`; tới muộn khi chính tài xế đã nhận thì `APPLIED`, không đổi gì (Đ-37) | Ghi `first_seen_at` một lần |
| `TRIP_ACCEPTED` | – | `DISPATCHED` | Chuyến `ACCEPTED` |
| `TRIP_REJECTED` | `reasonCode`, `note` | `DISPATCHED` | Chuyến về `DRAFT` (BR-29) |
| `CHANGE_ACKNOWLEDGED` | `tripVersion` (bằng `waybillVersion`, Đ-37) | Có thay đổi chưa xem | Ghi đã xem |
| `TRIP_STARTED` | `odometerKm`, `odometerPhotoKey`, `captureFallbackKeys?` | `ACCEPTED` | Chuyến `IN_PROGRESS`; mở ca nếu chưa có (BR-14, BR-27) |
| `STOP_ARRIVED` | – | Chuyến `IN_PROGRESS` | Điểm `ARRIVED`, so vùng địa lý (BR-10) |
| `STOP_WORK_STARTED` | `handledBy` | Điểm `ARRIVED` | Điểm `IN_SERVICE` |
| `TASK_COMPLETED` | `recipientName`, `photoKeys[]`, `signatureKey?`, `documentPhotoKeys[]`, `paperworkCollected`, `palletsDelivered?`, `palletsReturned?` (số nguyên ≥ 0; bắt buộc khi việc giao của khách bật thu hồi vỏ, BR-33, Đ-50), `captureFallbackKeys?` (Đ-03, Đ-39) | Điểm `IN_SERVICE`; đủ bằng chứng theo yêu cầu đã chép vào việc (BR-12, Đ-24); đủ số pallet (BR-33) | Việc `DONE`; tạo Proof |
| `TASK_ISSUE_REPORTED` | `issueType`, `reasonCode`, `items[{orderItemId?, expectedQty, actualQty}]`, `photoKeys[]`, `note`, `recipientName?`, `signatureKey?`, `documentPhotoKeys[]?`, `paperworkCollected?`, `palletsDelivered?`, `palletsReturned?` (BR-33, chỉ khi việc còn chờ), `captureFallbackKeys?` | Điểm `IN_SERVICE`, hoặc việc đã `DONE_WITH_ISSUES` và xe chưa rời điểm (Đ-41); `issueType` hợp lệ với loại điểm (Đ-12); đủ bằng chứng như `TASK_COMPLETED` (BR-12); ảnh, ghi chú theo cờ của mã lý do | Việc `DONE_WITH_ISSUES`; StopIssue + việc cần xử lý. Riêng `NOT_READY`: chỉ cần ảnh, không cần chữ ký, chứng từ; việc `FAILED` do khách hàng. Đơn chưa lấy được hàng ở điểm nào và không còn điểm lấy chưa xong thì việc giao của đơn rời chuyến; app ẩn ngay khi chưa có mạng (Đ-63) |
| `TASK_FAILED` | `reasonCode`, `failureParty` (`COMPANY`, `CUSTOMER`, `OTHER`), `photoKeys[]`, `note?` | Điểm `ARRIVED` hoặc `IN_SERVICE` | Việc `FAILED`; việc cần xử lý về hàng còn trên xe (Đ-17) |
| `STOP_SKIPPED` | `reasonCode`, `note?` | Điểm chưa xong | Điểm `SKIPPED` |
| `STOPS_REORDERED` | `stopIds[]`, `reasonCode`, `note?` (Đ-39) | Chuyến `IN_PROGRESS` | Ghi thứ tự thực tế `actual_seq` (thứ tự kế hoạch `seq` giữ nguyên) |
| `STOP_DEPARTED` | – | Điểm đã kết thúc | Ghi `departed_at` |
| `TRIP_COMPLETED` | `odometerKm`, `odometerPhotoKey`, `odometerBroken` | Chuyến `IN_PROGRESS` hoặc `TRANSFERRED`; mọi điểm đã kết thúc (điểm `TRANSFERRED` tính là đã kết thúc, Đ-04) | Chuyến `COMPLETED`; phát `TripCompleted`. Việc của điểm `SKIPPED` về chờ điều phối (tab 2, Đ-60); ứng dụng liệt kê các điểm này và hỏi lại trước khi cho kết thúc |
| `INCIDENT_REPORTED` | `incidentType`, `note`, `photoKeys[]` | Đang trong ca | Incident + việc cần xử lý |
| `SOS_RAISED` | `note?` | Luôn nhận, kể cả ngoài ca (Đ-60, DEC-03) | Việc cần xử lý mức `CRITICAL`, đẩy ngay tới mọi người có quyền `workitem.handle` và danh sách trực; leo thang nếu chưa ai nhận (Đ-19). Ngoài ca thì gắn cờ `outside_shift`, không lưu vị trí (BR-28), tiêu đề việc nói hệ thống không có ca đang mở. `INCIDENT_REPORTED` vẫn cần đang trong ca |
| `SHIFT_ENDED` | – | Không còn chuyến `IN_PROGRESS` | Đóng ca, ngừng nhận vị trí điện thoại |
| `LOCATION_SAMPLES` | `points[{t, lat, lon, accuracyM}]` | Đang trong ca, có đồng ý (BR-28) | `execution` chuyển tiếp qua sự kiện `PhoneLocationsRecorded`; `tracking` ghi vào `location_points` nguồn `PHONE` nếu còn đồng ý (Đ-24); không lưu trong `driver_events` |

## Gói gửi và kết quả

```json
POST /api/v1/driver/events:batch
{
  "deviceId": "0193a6d1-7c2e-7b10-9f3e-2b8c1d4e5f60",
  "events": [
    {
      "eventId": "0193a6d2-1a00-7c41-8a55-3e9d2f0b7a11",
      "type": "TASK_COMPLETED",
      "tripId": "…", "stopId": "…", "stopTaskId": "…",
      "deviceTime": "2026-12-03T02:41:17.230Z",
      "location": {"lat": 10.7769, "lon": 106.7009, "accuracyM": 12},
      "appVersion": "1.4.0",
      "payload": {
        "recipientName": "Nguyễn Văn B",
        "photoKeys": ["proofs/…/0193a6d2-19f0.jpg"],
        "signatureKey": "proofs/…/0193a6d2-19f5.png",
        "documentPhotoKeys": [],
        "paperworkCollected": true
      }
    }
  ]
}

200 OK
{
  "results": [
    {"eventId": "0193a6d2-1a00-7c41-8a55-3e9d2f0b7a11", "result": "APPLIED", "flags": []}
  ],
  "serverTime": "2026-12-03T02:44:02.118Z"
}
```

| `result` | Ý nghĩa | Ứng dụng làm gì |
| --- | --- | --- |
| `APPLIED` | Đã ghi và áp dụng | Xoá khỏi hàng chờ |
| `APPLIED_WITH_FLAGS` | Đã ghi, kèm cờ (`geofence_mismatch`, `clock_skew`, `out_of_order`, `outside_shift`) | Xoá khỏi hàng chờ |
| `DUPLICATE` | `eventId` đã nhận trước đó | Xoá khỏi hàng chờ |
| `CONFLICT` | Đã ghi nhưng xung đột với thay đổi của điều phối; việc cần xử lý đã được tạo (BR-16) | Xoá khỏi hàng chờ, hiện thông báo "Điều phối sẽ kiểm tra" |
| `REJECTED` | Không hợp lệ vì lỗi của ứng dụng (thiếu trường, ảnh chưa có trên S3), hoặc máy chủ gặp lỗi không lường trước với riêng sự kiện này (`reasonCode` là `INTERNAL_ERROR`, Đ-61). **Không lưu** vào `driver_events`, nên gửi lại cùng `eventId` sau khi sửa vẫn được xử lý (Đ-02) | Giữ lại, đánh dấu lỗi, gửi log qua `POST /driver/client-logs` (Đ-10); không tự xoá để không mất dữ liệu |

Sự kiện tới muộn của người đang hoặc từng được giao chuyến mà tiền điều kiện không còn đúng (thu hồi, đổi tài xế, huỷ) là `CONFLICT`, không phải `REJECTED`; `REJECTED` chỉ khi chuyến không tồn tại, người gửi chưa từng được giao, hoặc thiếu trường (Đ-37).

Lỗi của một sự kiện không làm hỏng cả lô: các sự kiện khác vẫn được xử lý. Chỉ lỗi tạm thời (cơ sở dữ liệu, khoá, kho ảnh) mới dừng lô với `503 SERVICE_UNAVAILABLE`; ứng dụng gửi lại nguyên lô sau, sự kiện đã lưu trả `DUPLICATE` (Đ-61).

Chỉ `APPLIED`, `APPLIED_WITH_FLAGS`, `CONFLICT` được lưu trong `driver_events`; `DUPLICATE` và `REJECTED` chỉ có trong phản hồi (Đ-02).

Máy chủ không bao giờ từ chối một sự kiện hợp lệ chỉ vì trạng thái đã thay đổi trong lúc tài xế mất sóng; việc tài xế đã làm ngoài thực tế luôn được ghi lại (BR-16).

## Ảnh và chữ ký

1. Mở camera sau bằng `getUserMedia({video: {facingMode: 'environment'}})`, hiện khung xem trước ngay trong ứng dụng. Không có nút chọn ảnh từ thư viện.
2. Chụp vào canvas, thu cạnh dài nhất về 1.600 px, nén JPEG chất lượng 0,75 (khoảng 200–350 KB). In vào góc dưới ảnh: giờ chụp, toạ độ, mã chuyến. Khung hình và giờ lấy ngay lúc bấm; toạ độ đợi tối đa 3 giây, quá hạn thì ảnh không có toạ độ (Đ-77).
3. Tính SHA-256, lưu Blob vào bảng `blobs` kèm khoá S3 đã định sẵn. Khoá gồm UUIDv7 nên ảnh chưa tải vẫn được sự kiện tham chiếu.
4. URL ký sẵn chỉ cho phép `PUT` đúng khoá đó, đúng `Content-Type`, kích thước ≤ 2 MB, hết hạn sau 15 phút. Khi nhận sự kiện, máy chủ kiểm tra ảnh đã có trên S3 và đúng checksum rồi mới tạo Proof.
5. Nếu trình duyệt không cho dùng camera, dùng dự phòng `<input type="file" accept="image/*" capture="environment">` và gắn cờ `capture_fallback` trên Proof (cột đã có trong DDL, Đ-03).

Chữ ký vẽ trên canvas bằng `signature_pad`, lưu PNG nền trong suốt, cùng luồng tải như ảnh.

Ảnh bị máy chủ hoặc S3 từ chối mà dữ liệu còn nguyên thì được gửi lại chính ảnh cũ: ngay khi tài xế bấm "Đồng bộ ngay", tự động tối đa mỗi giờ một lần, vì có thể lỗi nằm ở máy chủ. Lần gửi lại gặp bất kỳ lỗi nào cũng tính là một lần thử và không bắt các sự kiện khác phải chờ. Gửi được thì sự kiện trở lại hàng chờ. Chỉ ảnh hỏng dữ liệu là bắt buộc chụp lại.

Ảnh `FAILED` được nêu tên điểm hoặc chuyến ở trang chủ và trong chuyến, kèm nút chụp lại (chữ ký thì ký lại). Ảnh bắt đầu chuyến hiện ở mọi chuyến, vì thiếu `TRIP_STARTED` thì máy chủ chưa mở ca và không nhận vị trí, kể cả vị trí của SOS. Ảnh mới thay ảnh cũ trong đúng sự kiện đó, sự kiện chờ gửi lại khi không còn ảnh nào hỏng. `deviceTime` của sự kiện giữ nguyên, nên Proof ghi giờ của thao tác gốc; giờ in trên ảnh là giờ chụp lại thật. Văn phòng được báo việc đang thiếu ảnh ngay (Đ-62).

## Vị trí điện thoại

- **Tại mỗi thao tác:** `getCurrentPosition({enableHighAccuracy: true, timeout: 10000, maximumAge: 30000})`. Quá 10 giây không có vị trí thì vẫn ghi sự kiện, không có toạ độ; không bao giờ chặn tài xế vì thiếu GPS. Thao tác được lưu vào hàng chờ ngay lúc bấm, toạ độ gắn vào sau; sự kiện đang chờ toạ độ tạm chưa gửi (tối đa 12 giây) và các sự kiện sau nó chờ theo để giữ thứ tự. Đóng ứng dụng giữa chừng thì sự kiện vẫn còn và được gửi không có toạ độ (Đ-76). SOS không dùng cách này: nó chỉ chờ vị trí 500 mili giây.
- **Khi ứng dụng đang mở trong ca:** `watchPosition`, lấy mẫu tối đa 1 điểm mỗi 60 giây, gửi gộp bằng sự kiện `LOCATION_SAMPLES`. Tắt màn hình hoặc chuyển ứng dụng thì trình duyệt ngừng; đây là giới hạn đã biết, vị trí liên tục lấy từ thiết bị giám sát hành trình.
- Ngoài ca hoặc chưa đồng ý thì không gọi API vị trí (BR-28). Quyền vị trí của trình duyệt chỉ được xin sau khi tài xế đã đọc và đồng ý chính sách trong ứng dụng. Máy chủ cũng tự bỏ toạ độ khi không có đồng ý: `execution` và `tracking` giữ bảng tra cứu đồng ý từ sự kiện `ConsentGranted`/`ConsentWithdrawn` (Đ-24).

## Thông báo đẩy

- Web Push với khoá VAPID (khoá riêng trong SSM Parameter Store; ứng dụng tài xế lấy khoá công khai từ `/driver/bootstrap`, không nhúng lúc build, Đ-52). Mỗi thiết bị một đăng ký, lưu ở `identity.push_subscriptions`; đăng ký trả về `404/410` thì xoá.
- Vỏ iOS (P23, Đ-55) đăng ký bằng mã APNs: `POST /driver/push-subscriptions` với `channel: APNS` và `apnsToken`; máy chủ gửi qua APNs (JWT ES256, HTTP/2). `410` hoặc `400 BadDeviceToken` thì xoá đăng ký. Android (TWA) dùng Web Push như Chrome.
- Nội dung thông báo không chứa dữ liệu cá nhân hay địa chỉ: `{type, tripId, title}` ("Bạn có chuyến mới CX-2612-00045"). Bấm vào thì mở đúng chuyến; ứng dụng tự đồng bộ để lấy chi tiết.
- Trên iPhone, đăng ký thông báo chỉ được khi ứng dụng đã thêm vào màn hình chính (iOS 16.4+) và phải xin quyền từ một lần bấm nút của tài xế.
- Thông báo đẩy không đảm bảo tới nơi. Nếu tài xế chưa mở chuyến sau 15 phút, điều phối được báo để gọi điện (BR-29).

## Giấy vận tải (Đ-18)

- Màn hình "Giấy vận tải" chỉ đọc cho mỗi chuyến xe công ty, mở từ chi tiết chuyến kể từ trạng thái `ACCEPTED`. Thuộc DRV-02.
- Dựng từ dữ liệu chuyến đã lưu trên máy, nên **xem được khi mất sóng**. Hiện số phiên bản giấy vận tải; số này tăng mỗi khi xe, tài xế hoặc điểm của chuyến đổi.
- Danh sách trường lấy từ `packages/domain`, không viết cứng; danh sách cuối cùng chờ đối chiếu Nghị định 158/2024 (đã sửa bởi Nghị định 218/2026) trước M1.

## SOS (Đ-19)

- Nút SOS cố định ở thanh dưới (cạnh mục `Chuyến` và `Ca của tôi`), giữ 2 giây để gửi; chạm ngắn chỉ hiện nhắc "Giữ 2 giây". SOS không mở trang riêng. Nút có ở trang chủ và màn hình chuyến của mọi tài xế đã đăng nhập, kể cả ngoài ca (Đ-60, DEC-03); biểu mẫu báo sự cố vẫn chỉ có trong ca. Khi máy chủ báo không có ca đang mở và không còn `TRIP_STARTED` trên máy, ứng dụng bỏ dấu "trong ca" lưu trên máy và chưa tính chuyến đang chạy trên máy là "trong ca" cho tới khi tải lại chuyến hoặc tài xế bắt đầu chuyến mới. `TRIP_STARTED` đã bàn giao cho văn phòng (Đ-62) không còn trên máy: từ lần tải phiên sau, máy theo ca và trạng thái chuyến của máy chủ. Nhờ vậy SOS ngoài ca không đọc vị trí (BR-28).
- Số `sos.hotline` tải về qua `/driver/bootstrap` và lưu trong `meta`. Gửi SOS xong, ứng dụng luôn hiện nút lớn "Gọi trực ngay" (`tel:`) cho tới khi tài xế bấm "Đã hiểu"; số trực vẫn gọi được ở mục `Ca của tôi` (Đ-57).
- Lời báo sau khi bấm theo kết quả thật, kể cả sau khi mở lại ứng dụng (Đ-66), luôn kèm nút gọi:
  - "đang gửi": chưa ai trả lời và chưa quá 30 giây từ lúc bấm; lúc này chưa có nút "Đã hiểu";
  - "đã tới văn phòng": máy chủ đã nhận SOS, hoặc văn phòng đã xác nhận qua `events/undeliverable`;
  - "chưa gửi được, hãy gọi": máy biết mình mất mạng, một lần gửi đã không thành, hoặc quá 30 giây.
  - Chưa khai `sos.hotline` thì lời báo nhắc gọi văn phòng và không có nút gọi.
- Nếu mất sóng lúc bấm SOS: sự kiện vẫn vào hàng chờ, màn hình báo "Chưa gửi được – hãy gọi số trực" và hiện nút gọi ngay, không chờ đồng bộ.
- SOS được gửi đầu tiên và một mình, trước ảnh và các sự kiện khác. Lỗi mạng, lỗi máy chủ hay `INTERNAL_ERROR` không đưa SOS ra khỏi hàng chờ; ứng dụng thử lại sau mỗi 20 giây và không bao giờ cách ly SOS. SOS gửi khi `TRIP_STARTED` còn trên máy được nhận ngay với cờ `outside_shift` và không có vị trí. Nếu máy chủ vẫn từ chối theo quy tắc (máy chủ bản cũ), SOS được gửi lại một mình ở đúng chỗ của nó trong hàng chờ; chỉ lời từ chối ở đó, khi không còn `TRIP_STARTED` trên máy, mới là kết quả cuối (`REJECTED`).
- Mỗi khi máy chủ trả lời mà không nhận SOS, vì bất kỳ lý do gì, ứng dụng báo văn phòng ngay qua `events/undeliverable`, trước ảnh và mọi sự kiện khác. SOS được đánh dấu đã báo, ở lại máy và vẫn được gửi tiếp. Văn phòng có thể nhận hai báo động cho một SOS; điều đó chấp nhận được, thiếu báo động thì không (Đ-62).
- Màn hình "Cần cập nhật ứng dụng" và màn hình buộc đổi mật khẩu không dừng SOS: ứng dụng vẫn gửi SOS của người đang đăng nhập mỗi 20 giây tới khi máy chủ nhận hoặc văn phòng xác nhận, và hiện số trực khi còn SOS trên máy hoặc tài xế chưa bấm "Đã hiểu". Việc chưa bấm "Đã hiểu" và số trực nằm riêng trong `meta`, không mất khi hết phiên.

## Cài đặt, lưu trữ và cập nhật

Bản phát hành đầu cài từ trình duyệt như dưới đây; đóng gói lên Google Play và App Store làm ở đợt sau với cùng mã nguồn (ADR-27, P23): Android là Trusted Web Activity (`mobile/android/`, Caddy phục vụ `/.well-known/assetlinks.json`, thông báo vẫn Web Push), iOS là vỏ Capacitor (camera native chỉ chụp trực tiếp như DRV-05, thông báo APNs, Đ-55). Mã ứng dụng nhận biết môi trường qua `platform/detectPlatform` (`web`, `android-twa`, `ios-native`); cách phát hành ở `docs/runbooks/phat-hanh-app-tai-xe.md`. Ở điểm giao của khách bật thu hồi vỏ pallet, ứng dụng bắt buộc nhập số pallet giao và số vỏ thu về (BR-33); `TASK_COMPLETED` và `TASK_ISSUE_REPORTED` mang thêm `palletsDelivered`, `palletsReturned`.

- `manifest.webmanifest`: tên "An Logistics – Tài xế", `display: standalone`, `orientation: portrait`, `start_url: /driver/`, biểu tượng 192/512 px và maskable.
- Lần đầu mở: màn hình hướng dẫn thêm vào màn hình chính, có hình minh hoạ cho Android và iPhone. Trên iPhone bắt buộc cài vào màn hình chính mới cho đăng nhập, vì ứng dụng cài vào màn hình chính không bị Safari xoá dữ liệu sau 7 ngày không dùng và mới nhận được thông báo đẩy.
- **Đổi mật khẩu (PLT-01).** Tài khoản còn mật khẩu do quản trị đặt (`mustChangePassword` ở `GET /me`) phải đổi mật khẩu ngay sau khi đăng nhập, trước màn hình đồng ý vị trí và chuyến. Đổi xong thì đi tiếp, không đăng nhập lại. Ở màn hình này SOS đang chờ vẫn được gửi, việc khác nằm trong hàng chờ tới khi đổi xong, và vẫn đăng xuất được theo bước 10. Ứng dụng đang mở mà nhận `403 PASSWORD_CHANGE_REQUIRED` thì cũng chuyển sang màn hình này (Đ-67). Tài xế cũng tự đổi được ở mục `Ca của tôi`. Đổi mật khẩu cần có mạng; ứng dụng không lưu và không ghi log mật khẩu.
- Gọi `navigator.storage.persist()` sau khi đăng nhập; nếu bị từ chối thì ghi log về máy chủ qua `POST /driver/client-logs` (Đ-10).
- Cập nhật: Workbox `registerType: 'prompt'`. Có bản mới thì hiện "Có bản cập nhật" và chỉ áp dụng khi hàng chờ trống và không đứng giữa một điểm. Cấu trúc IndexedDB có số phiên bản Dexie; mỗi lần đổi phải viết hàm nâng cấp giữ nguyên `outbox` và `blobs`.
- Máy chủ nhận sự kiện từ ít nhất hai phiên bản ứng dụng gần nhất (tham số `driver.min_app_version`). Phiên bản quá cũ nhận mã `426 APP_VERSION_UNSUPPORTED`. Riêng với `events:batch`, máy chủ vẫn xử lý cả lô và phản hồi 426 kèm `results[]`, `serverTime`; ứng dụng xoá hàng chờ theo `results` như thường rồi chặn màn hình bằng thông báo cập nhật (Đ-03).

## Nguyên tắc giao diện cho tài xế

- Chữ thân tối thiểu 17 px, chế độ chữ to 20 px; vùng bấm tối thiểu 48 × 48 px; tương phản đạt WCAG AA ngoài nắng.
- Mỗi màn hình một việc chính và một nút chính lớn ở cuối màn hình, bấm được bằng ngón cái.
- Thanh trạng thái luôn hiện: có mạng / mất mạng, số thao tác chờ gửi.
- Nút SOS cố định, cần giữ 2 giây để tránh bấm nhầm.
- Thanh dưới có hai mục: `Chuyến` (chuyến hiện tại, điểm tiếp theo, dẫn đường, gọi) và `Ca của tôi` (kết ca, chia sẻ vị trí, chữ to, số trực, đăng xuất). Điểm đã xong thu một dòng (Đ-57).
- Lý do (từ chối, ngoại lệ, sự cố) chọn từ danh sách, ghi chú là tuỳ chọn.
- Toàn bộ tiếng Việt, không dùng thuật ngữ kỹ thuật.

## Thử trên thiết bị (tuần 2–4, kết luận ở M2)

| Kịch bản | Đạt khi |
| --- | --- |
| Cài vào màn hình chính, đăng nhập, đồng ý chính sách | Tài xế tự làm được theo hướng dẫn trong dưới 5 phút |
| Chụp 20 ảnh liên tiếp, ký nhận | Mỗi ảnh xử lý xong dưới 2 giây, không tràn bộ nhớ |
| Bật chế độ máy bay 30 phút, làm hết 3 điểm, bật mạng lại | Mọi thao tác lên máy chủ trong 2 phút, không mất, không trùng |
| Tắt hẳn ứng dụng khi còn việc chờ, mở lại sau 1 giờ | Việc chờ vẫn còn và được gửi |
| Nhận thông báo chuyến mới khi màn hình khoá | Thông báo hiện trên màn hình khoá cả Android và iPhone đã cài |
| Dùng 8 giờ liên tục | Hao pin do ứng dụng dưới 15% |

Thử trên ít nhất: 2 máy Android tầm thấp (Android 10–12), 1 máy Android mới, 1 iPhone iOS 16.4–17, 1 iPhone iOS mới nhất; ưu tiên đúng mẫu máy tài xế đang dùng (bảng câu hỏi khảo sát, câu 48). Kết quả thành danh sách máy hỗ trợ chính thức.
