# Thiết kế nâng cấp UI/UX cho web điều phối và app tài xế

Ngày 2026-12-16. Chủ dự án đã chọn cách B: bộ giao diện chung và bố cục lại các màn dùng hằng ngày, giữ Ant Design cho admin.

## Mục tiêu và phạm vi

- Giao diện chuyên nghiệp, có nhận diện riêng của một công ty vận tải.
- Tài xế mở app là thấy việc cần làm tiếp theo. Điều phối viên mở web là thấy việc cần xử lý.
- **Không đổi:** API, `openapi.yaml`, CSDL, quyền, luật nghiệp vụ, hàng chờ đồng bộ, đường dẫn trang.
- **Ngoài phạm vi:** chế độ tối, đa ngôn ngữ, trang công khai `/p/{code}` và `/t/{code}`, tính năng chưa có trong đặc tả.

## Vấn đề đã thấy khi chạy thật (2026-12-16)

1. App tài xế: màn đầu toàn SOS, báo sự cố, chia sẻ vị trí, kết ca; chuyến đang chạy nằm dưới. Nút chính lớn nhất là "Đồng bộ ngay" kể cả khi đã đồng bộ hết. Trái nguyên tắc "một màn một việc chính" (tab 5).
2. Chi tiết chuyến: điểm đã xong chiếm chỗ như điểm đang làm.
3. Bảng điều phối ở 1440 px: hai bảng cạnh nhau bị cắt cột, cuộn ngang.
4. Trang chủ admin gần như trống; giao diện Ant Design mặc định; cột thao tác lặp nhiều nút.
5. "Chế độ chữ to 20 px" (tab 5) chưa làm.

## Hệ thiết kế

| Token | Giá trị | Dùng cho |
| --- | --- | --- |
| `brand` | `#0B3A6E` | Đầu trang, thanh bên, trục điểm dừng |
| `action` | `#1557B0` | Nút chính, liên kết, vòng focus |
| `plate` | `#F7C600` | Chỉ biển số và dấu "đang ở đây" |
| `ink` | `#17212B` | Chữ chính |
| `muted` | `#5A6773` | Chữ phụ |
| `ground` | `#EEF1F4` | Nền trang |
| `success` / `danger` / `warning` | `#157347` / `#B3261E` / `#8A5A00` | Trạng thái |

- **Chữ:** Be Vietnam Pro (400, 500, 700) cho toàn bộ; Barlow Condensed 600 chỉ cho biển số. Cài qua `@fontsource` (chỉ tập `vietnamese` và `latin`), không dùng CDN, để service worker lưu sẵn khi mất mạng. Số trong bảng dùng `tabular-nums`.
- **Nhận diện:** biển số vàng của xe kinh doanh vận tải, và trục điểm dừng (dọc ở app tài xế, ngang ở bảng điều phối). Chỉ hai thứ này được nổi bật; phần còn lại giữ yên tĩnh.
- **Chuyển động:** chỉ vòng tiến độ khi giữ SOS và chuyển trạng thái ngắn; tôn trọng `prefers-reduced-motion`.
- **Nơi đặt mã:** token CSS và thành phần `PlateBadge`, `RouteProgress` trong `packages/ui`, xuất theo đường dẫn con không kéo Ant Design vào app tài xế. `TMS_THEME` đọc cùng bộ giá trị.

## App tài xế

Khung mọi màn: đầu trang (mã chuyến hoặc tên tài xế, biển số), dải đồng bộ một dòng, nội dung, nút chính, thanh dưới.

- **Thanh dưới:** `Chuyến`, `Ca của tôi`, `SOS`. Mục SOS không chuyển trang: giữ 2 giây là gửi, chạm ngắn chỉ hiện nhắc "Giữ 2 giây". Chỉ hiện khi đang trong ca, như hiện nay. Gửi xong hiện nút "Gọi trực ngay" phía trên thanh (Đ-19).
- **Dải đồng bộ:** luôn hiện có mạng hay mất mạng và số thao tác chờ gửi. Nút "Đồng bộ ngay" nằm ở đây (nhỏ, không phải nút chính) và luôn hiện ở màn chính, vì tài xế còn dùng nó để tải chuyến mới.
- **Chuyến:** chuyến hiện tại ở trên cùng với điểm tiếp theo (địa chỉ, việc cần làm, hàng), nút `Dẫn đường`, `Gọi`; sau đó là chuyến sắp tới. `Báo sự cố` là nút phụ. Lời mời bật thông báo đẩy ở đầu mục này để thấy ngay khi mở app.
- **Chi tiết chuyến:** thẻ điểm tiếp theo mở rộng, một nút chính theo trạng thái (như `StopExecution` đang quyết định); điểm đã xong thu gọn một dòng trên trục, chạm để mở. `Giấy vận tải` là nút phụ.
- **Ca của tôi:** trạng thái ca, `Kết thúc ca`, chia sẻ vị trí, công tắc chữ to (20 px, lưu trên máy), số trực, `Đăng xuất`.
- Chữ thân tối thiểu 17 px, vùng bấm tối thiểu 48 px, tương phản AA (tab 5).
- Đăng nhập, đồng ý chính sách, hướng dẫn cài: chỉ đổi kiểu dáng.

## Web điều phối

- **Khung:** thanh bên nền `brand`, giữ `Menu` của antd và nguyên tên mục; thu được về dạng chỉ biểu tượng; đầu trang gom đổi mật khẩu và đăng xuất vào menu người dùng.
- **Trang chủ:** giữ tiêu đề "Tổng quan quản trị". Các khối hiện theo quyền, dùng API có sẵn: việc cần xử lý (`work-items`), đơn chờ và chuyến trong ngày (`dispatch-board`), giấy tờ sắp hết hạn (`fleet/expiring-documents`), chỉ số (`reports/kpis`). Không có quyền nào thì hiện lời chào như hiện nay.
- **Điều phối:** hàng số đếm trên cùng; chuyến trong ngày dạng thẻ (biển số, tài xế, trạng thái, trục điểm, điểm tiếp theo); đơn chờ xếp chiếm cả hàng phía trên (chia hai cột thì bảng vẫn bị cắt ở 1440 px), biểu mẫu tạo chuyến luôn hiện; lịch xe và việc cần xử lý ở dưới.
- **Trang danh sách:** giữ thẻ, bộ lọc và bảng hiện có với theme mới; dòng có từ ba thao tác thì một thao tác hiện ở dòng, còn lại vào menu "Thêm".
- **Biểu mẫu dài** (đơn, đơn định kỳ, xe, tài xế): biểu mẫu đơn và đơn định kỳ đã chia thẻ, thêm thanh lưu dính đáy.

## Lỗi, đang tải, trống

Giữ cách xử lý lỗi hiện có (`FieldErrorsAlert`, `VersionConflictModal`, hộp báo của app tài xế). Mỗi khối trên trang chủ và bảng điều phối tự báo tải và lỗi, một khối lỗi không làm trắng cả trang.

## Kiểm thử

- Giữ nhãn nút, `placeholder`, tên mục menu và tiêu đề mà Playwright đang dùng. Chỗ nào buộc đổi (thao tác vào menu "Thêm", SOS và đăng xuất chuyển chỗ) thì sửa kiểm thử trong cùng PR.
- Thành phần mới có kiểm thử Vitest: `PlateBadge`, `RouteProgress`, thanh dưới (SOS giữ 2 giây), trang chủ theo quyền.
- Mỗi PR: `pnpm verify`, Playwright trên CI, ảnh chụp màn hình trước và sau (375 px và 1440 px).

## Thứ tự làm

Chủ dự án yêu cầu gộp tất cả vào một PR.

1. Nền chung: token, font, theme, `PlateBadge`, `RouteProgress`.
2. App tài xế: khung và thanh dưới; màn Chuyến và Ca của tôi; chi tiết chuyến.
3. Khung admin, trang chủ, bảng điều phối.
4. Trang danh sách và biểu mẫu.

Tài liệu cập nhật cùng PR: `docs/05-ung-dung-tai-xe.md` (thanh dưới và vị trí nút SOS), thêm mục `Đ-xx` trong `docs/dinh-chinh-dac-ta.md`.
