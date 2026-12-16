# Báo cáo kiểm thử giao diện — 16/12/2026

Nhánh `feat/P24-P26-batch` (commit `8749c14`, kèm thay đổi cấu hình local chưa commit). Chạy trên máy: Docker trong WSL, backend profile `local`, hai SPA là **bản build** (`vite preview`, cổng 5173 và 5174), trình duyệt Edge, dữ liệu `ops/seed`. Không có header CSP của Caddy.

## Tóm tắt

| Mã | Mức | Phần | Lỗi |
| --- | --- | --- | --- |
| L-01 | Cao | Tài xế | Service worker lỗi ngay khi chạy: mất offline và push |
| L-02 | Cao | Backend | Hai job định kỳ lỗi (một thấy trong log, một suy từ mã) |
| L-03 | Cao | Quản trị | Sửa xe, sửa loại xe: bấm lưu không có gì xảy ra |
| L-04 | Cao | Tài xế | Kết ca khi đang có chuyến: app báo đã ghi nhận, máy chủ từ chối |
| L-05 | Cao | Quản trị | Bản đồ không chạy (MapLibre worker) |
| L-06 | Trung bình | Quản trị | Thêm tài xế phải gõ tay UUID tài khoản |
| L-07 | Trung bình | Quản trị | Ngày ở hợp đồng, giấy tờ là ô chữ tự do; sai thì báo lỗi chung chung |
| L-08 | Trung bình | Quản trị | Báo cáo hiện "Mục tiêu null%" |
| L-09 | Trung bình | Quản trị, Backend | Hiện mã tiếng Anh thô cho người dùng |
| L-10 | Thấp | Quản trị | Bảng "Đơn chờ xếp chuyến" tràn khỏi khung ở màn 1366 px |
| L-11 | Thấp | Quản trị | Mở thẳng URL không có quyền: trang trống, không báo gì |
| L-12 | Thấp | Hạ tầng local | `compose.local.yaml` không cấu hình CORS cho bucket |

## Chi tiết

### L-01 — Service worker của app tài xế không đăng ký được (DRV-01, offline-first)

- **Tái hiện:** mở `http://localhost:5174/driver/`, đăng nhập, tắt mạng, tải lại trang → trang lỗi `ERR_INTERNET_DISCONNECTED` của trình duyệt. `navigator.serviceWorker.getRegistrations()` trả rỗng.
- **Bằng chứng:** đăng ký tay báo `ServiceWorker script evaluation failed`; chạy `dist/sw.js` trong sandbox báo `ReferenceError: process is not defined`.
- **Nguyên nhân:** `frontend/apps/driver/vite.config.ts:77-82` build `sw.ts` bằng `configFile: false` ở chế độ `lib`; `define` chỉ có `self.__WB_MANIFEST`, nên `process.env.NODE_ENV` của Workbox còn nguyên trong file. Lỗi đăng ký bị `catch` im lặng trong `pwa/registerSw.ts`.
- **Gợi ý sửa:** thêm `'process.env.NODE_ENV': JSON.stringify('production')` vào `define`. Thêm test e2e tải lại trang khi offline (luồng hiện có không tải lại nên vẫn xanh).
- **Cần kiểm thêm sau khi sửa:** `registerSw.ts` đăng ký trong sự kiện `load` nhưng được gọi từ `useEffect` (`App.tsx:114`); nếu `load` đã bắn thì không bao giờ đăng ký. Chưa kiểm được vì script đang lỗi trước đó.

### L-02 — Hai job định kỳ lỗi mỗi lần chạy

- **Log:** `LockingNotSupportedException: Can not lock method returning primitive value`.
- **Chỗ lỗi:** `AutoCloseIdleShiftsJob.java:42-43` (`int closeIdleShifts()`, mỗi 15 phút) và `PhotoLinkCleanupJob.java:31-32` (`int deleteExpired()`).
- **Hậu quả:** ca treo không bao giờ tự đóng; link ảnh bảng kê hết hạn không được dọn.
- **Vì sao test không bắt:** test đơn vị gọi thẳng method, không qua proxy ShedLock.
- **Gợi ý sửa:** đổi kiểu trả về sang `void` (ghi số dòng ra log). Thêm luật ArchUnit: method có `@SchedulerLock` không trả kiểu nguyên thuỷ.
- **Đã thấy / suy ra:** log có lỗi 2 lần, ở các mốc 15 phút của `AutoCloseIdleShiftsJob`. `PhotoLinkCleanupJob` chưa chạy trong đợt này; kết luận cho job này là từ mã (cùng kiểu khai báo).

### L-03 — Sửa xe và loại xe không lưu được

- **Tái hiện:** Danh mục → Loại xe → "Chỉnh sửa" dòng `DAU-KEO` → "Lưu thay đổi". Không có request, không có thông báo, hộp thoại đứng yên. Đội xe → "Chỉnh sửa" xe đầu tiên cũng vậy.
- **Nguyên nhân (đọc mã, khớp hành vi):** API trả `null` cho số bỏ trống; form chỉ lọc `!== undefined` (`VehicleTypesPage.tsx:124`, `VehiclesPage.tsx:57`), nên `null` lọt vào và zod `number().optional()` từ chối. Ô lỗi không hiển thị thông báo.
- **Gợi ý sửa:** dùng `!= null`; hiển thị lỗi của mọi ô số.

### L-04 — Kết ca khi đang có chuyến

- **Tái hiện:** tài xế đang có chuyến "Đang chạy" bấm "Kết thúc ca".
- **Thực tế:** app hiện "Đã ghi nhận yêu cầu kết thúc ca." và "Chưa mở ca làm việc". Backend ghi `driver_event_rejected type=SHIFT_ENDED reason=SHIFT_HAS_TRIP_IN_PROGRESS`.
- **Chỗ liên quan:** `App.tsx:169-182`, `DriverHomeScreen.tsx:72-81`: cập nhật lạc quan và báo thành công mà không xem kết quả đồng bộ.
- **Gợi ý sửa:** chặn nút (hoặc giải thích) khi còn chuyến đang chạy; không báo thành công khi sự kiện bị từ chối.

### L-05 — Bản đồ đội xe và bản đồ địa điểm

- **Tái hiện:** mở "Bản đồ đội xe" (mọi vai trò) hoặc hộp thoại địa điểm. Console: `Worker failed to load. Check that the worker URL is correct.` Khung bản đồ trống.
- **Nguyên nhân:** `maplibre-gl` 6 khi dùng bundler bắt buộc gọi `setWorkerUrl()`; mã không gọi, `dist/assets` không có file worker.
- **Gợi ý sửa:** `import workerUrl from 'maplibre-gl/dist/maplibre-gl-worker.mjs?worker&url'` rồi `setWorkerUrl(workerUrl)`, xem tài liệu MapLibre cho Vite.
- Máy local không có file PMTiles nên nền bản đồ trống là bình thường; lỗi ở đây là worker.

### L-06 — Thêm tài xế bằng UUID

"Tài xế & GPLX" → "Thêm mới" yêu cầu "Mã tài khoản (UUID)" (`DriversPage.tsx:346`, `fleet/vi.ts:65`). Giao diện không cho biết UUID lấy ở đâu; gõ chữ khác thì nhận "Dữ liệu gửi lên không đúng định dạng". **Gợi ý:** ô chọn tài khoản vai trò Tài xế chưa có hồ sơ.

### L-07 — Ô ngày dạng chữ tự do

- `ContractsPage.tsx:326-336`, `DriversPage.tsx:485,557`, `VehiclesPage.tsx:666`: `Input` với gợi ý `YYYY-MM-DD`, trái quy ước hiển thị `dd/MM/yyyy`.
- Gõ chữ vào "Hiệu lực đến" của hợp đồng: `400 MALFORMED_REQUEST`, không chỉ ra ô nào sai.
- **Gợi ý:** dùng `DatePicker` hoặc kiểm định dạng trong zod.

### L-08 — "Mục tiêu null%"

Trang Báo cáo, 6 thẻ chỉ số không có mục tiêu hiện `Mục tiêu null%` (`KpiCards.tsx:42`). Các thẻ không có số liệu hiện `—%`. **Gợi ý:** `target != null`, và không nối `%` sau dấu `—`.

### L-09 — Mã thô trên giao diện

| Nơi | Hiện | Chỗ sửa |
| --- | --- | --- |
| Hợp đồng, cột "Chu kỳ bảng kê" | `SEMI_MONTH`, `MONTH`, `WEEK` | `ContractsPage.tsx:222` |
| Điều phối, việc cần xử lý | "Tài xế gửi thao tác STOP_ARRIVED cho chuyến đã đổi" | `SyncConflictListener.java:52` |
| Tham số vận hành | giá trị mặc định `"MONTH"`, `"LAST_DELIVERY_DONE"` | trang Tham số |
| Nhật ký thao tác | `STATEMENT_LINE_CREATED`, `StatementLine`… | có thể chấp nhận được, cần chủ dự án quyết |

### L-10 — Bảng tràn khung

"Điều phối", cột "Đường dẫn theo dõi" của bảng đơn chờ vượt ra ngoài thẻ bên trái ở cửa sổ 1366×800.

### L-11 — Trang trống khi thiếu quyền

Mở thẳng `/users`, `/roles`, `/audit-log` bằng Điều phối/Kế toán/Giám đốc: API trả 403 đúng, nhưng trang chỉ hiện bảng rỗng "Trống". `/corrections` bằng Quản trị hiện thẻ rỗng. `/device-mappings` thì có báo "Bạn không có quyền" (làm đúng).

### L-12 — CORS của S3 giả

`infra/ci/e2e-stack.sh` cấu hình CORS cho bucket, `compose.local.yaml` thì không, nên khả năng cao tải ảnh từ trình duyệt bị chặn trên máy local. Đợt này tôi đã cấu hình tay trước khi test, chưa thử trường hợp không cấu hình.

## Quan sát chưa xác nhận là lỗi

- App tài xế khi mất mạng, ngay sau khi bắt đầu chuyến, trang chủ ghi "Chưa mở ca làm việc"; có mạng lại thì đúng.
- Một lần bấm "Kết thúc ca" không đổi gì và sau đó "Đăng xuất" không bấm được. Chưa tái hiện; có thể liên quan L-04.
- Khung camera đôi khi trống: đã ghi trong `docs/plan/README.md`, đợt này không gặp.
- Log có 1 cảnh báo `Response already committed … AsyncRequestTimeoutException` (nghi do SSE hết hạn).

## Đã chạy và đạt

- 16/16 test Playwright có sẵn (11 qua Edge, 5 qua REST).
- Đăng nhập và mở mọi route quản trị với 4 vai trò văn phòng.
- Tạo và sửa: khách hàng, địa điểm, nhà xe thuê ngoài, tài khoản, lý do; tạo loại xe, xe; sửa hợp đồng, hồ sơ tài xế; thêm giấy tờ và ngày nghỉ tài xế; lưu tham số và bảng quyền.
- Chi tiết đơn ở 5 trạng thái, tạo chuyến nháp, in giấy vận tải (PDF tải về).
- Tài xế (390×844): đăng nhập sai/đúng, đồng ý vị trí, nhận chuyến, bắt đầu với ảnh đồng hồ, làm hết điểm với đủ bằng chứng, SOS, chặn km cuối nhỏ hơn km đầu, kết thúc chuyến, đăng xuất.

## Chưa kiểm thử

- Tài xế: gửi thật ngoại lệ, giao không thành công, bỏ qua điểm, đổi thứ tự điểm, gửi sự cố, gửi từ chối chuyến (chỉ mở form), push, cài PWA, màn yêu cầu cập nhật.
- Quản trị: các hộp thoại tách đơn, hẹn giao lại, huỷ đơn (chỉ mở); sửa số liệu (chỉ mở danh sách); thao tác trên chứng từ gốc (không có dữ liệu); gắn thiết bị hành trình; xuất Excel không kiểm nội dung file.
- Đối soát chốt/mở lại kỳ chỉ kiểm qua test có sẵn.
- Máy thật, iOS/Android, TWA, mạng yếu, CSP của Caddy, tải.

## Thứ tự nên sửa

L-01, L-02 (nhỏ, ảnh hưởng lớn) → L-03, L-04, L-05 → L-06 đến L-09 → phần còn lại.

Dữ liệu trong database local đã có nhiều bản ghi thử (`TST-*`, `Kiểm thử …`, `E2E-*`).

## Kết quả sửa (16/12/2026, nhánh `fix/kiem-thu-giao-dien`)

| Mã | Đã sửa | Kiểm bằng |
| --- | --- | --- |
| L-01 | Thêm `process.env.NODE_ENV` khi build `sw.js`; đăng ký ngay nếu trang đã tải xong | test build + đăng ký, e2e mới `driver-offline-shell`, trình duyệt |
| L-02 | Hai job trả `void`; thêm luật ArchUnit cho `@SchedulerLock` | ArchUnit; job đóng ca chạy lúc 13:45 UTC không lỗi (job dọn link chưa tới giờ chạy) |
| L-03 | Bỏ qua `null` khi nạp form; hiện lỗi ở ô số | test, trình duyệt |
| L-04 | Khoá nút "Kết thúc ca" khi còn chuyến chạy, nói lý do; không báo thành công khi máy chủ từ chối | test, trình duyệt |
| L-05 | `setWorkerUrl` cho MapLibre | trình duyệt |
| L-06 | Chọn tài khoản Tài xế chưa có hồ sơ | test, trình duyệt |
| L-07 | Ô ngày `type="date"` (hiển thị theo ngôn ngữ trình duyệt) | trình duyệt |
| L-08 | Không hiện mục tiêu hay dấu `%` khi giá trị `null` | test, trình duyệt |
| L-09 | Nhãn tiếng Việt cho chu kỳ bảng kê, tham số, nhóm lý do, tiêu đề việc cần xử lý (việc tạo trước đó giữ nguyên tiêu đề cũ). Mã ở Nhật ký thao tác **chưa đổi**, chờ quyết định | test, trình duyệt |
| L-10 | Bảng cuộn ngang trong khung | quét 4 cỡ màn hình |
| L-11 | Trang báo "Bạn không có quyền xem trang này" | test, trình duyệt |
| L-12 | `s3-init` trong `compose.local.yaml` đặt CORS | đọc lại CORS của bucket |

**Responsive (ngoài 12 lỗi trên):** menu trái không thu gọn (nội dung còn 134 px ở màn 390 px) và bảng làm tràn trang ở 390–1024 px. Đã sửa; quét lại 25 trang ở 390, 768, 1024, 1366 px không còn tràn. App tài xế ở 320, 390, 768 px không tràn.

**Chạy lại:** `pnpm verify` và `./mvnw verify -DskipITs` đạt. Playwright: 16/17 trên database đã dùng; `driver-trip-execution` không chạy được vì chuyến `CX-DEMO-0001` đã ở `IN_PROGRESS` từ lượt trước. `*IT` và luồng đó cần CI kiểm.
