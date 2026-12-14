# P18 · Kế hoạch chi tiết: chốt yêu cầu từ khảo sát

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Các bước dùng checkbox (`- [ ]`).

**Goal:** Biến câu trả lời khảo sát thành quyết định có ghi chép và đặc tả đủ để viết mã P19…P26.

**Architecture:** Chỉ sửa tài liệu trong `docs/`, không viết mã ứng dụng. T01 là cổng: soạn câu hỏi, gặp khách, lập biên bản; T02…T06 ghi đúng những gì file quyết định tạm (hoặc biên bản, khi có) đã chốt. Không có TDD; mỗi task kết thúc bằng lệnh kiểm chéo (grep) và đọc lại diff.

**Tech Stack:** Markdown.

## Global Constraints

- Tài liệu tiếng Việt; tên thực thể, bảng, API tiếng Anh theo bảng thuật ngữ tab 2; thuật ngữ mới phải thêm vào bảng đó.
- Không tính cước, phụ phí (chủ dự án gác ngày 2026-12-14).
- Không ghi đáp án khách chưa trả lời; chỗ chưa chốt ghi "khách chưa quyết" và phase bị chặn.
- Không sửa nội dung ADR đã chốt; không sửa migration.
- Số mới tiếp theo: **Đ-46**, **ADR-27/28**, **BR-31**.
- Mỗi task một nhánh `docs/P18-*`, một PR; hỏi trước khi push.

## Căn cứ

| Nội dung | Ở đâu |
| --- | --- |
| Phạm vi và bảng giả định | `docs/00-tong-quan.md:35-54` |
| Thuật ngữ, quan hệ ca – chuyến | `docs/02-nghiep-vu.md:5-59` |
| BR-01…BR-30, BR-23 | `docs/02-nghiep-vu.md:139-176` |
| Dữ kiện "Qua đêm" | `docs/02-nghiep-vu.md:190` |
| `source_channel` | `docs/03-co-so-du-lieu.md:67` |
| Đường dẫn ngoài `/api`, `/p/{code}` | `docs/04-api-su-kien.md:16`, `:142` |
| Ma trận quyền 5 vai trò | `docs/07-bao-mat.md:17-133` |
| Thông báo đẩy, xuất file | `docs/06-tich-hop-ben-ngoai.md:64-76` |
| Quy trình, mẫu, trạng thái ADR | `docs/adr/README.md` |
| Đ-45 còn mở | `docs/dinh-chinh-dac-ta.md:1885` |
| Mã chức năng giai đoạn 2/3 | `docs/ke-hoach-phat-trien-du-an.pdf` mục 6.2, 6.3 |
| Câu trả lời khảo sát | `docs/danh-gia/2026-12-14-doi-chieu-khao-sat-khach-hang.md` |

## Lệch so với đặc tả (phát hiện khi chuẩn bị, chưa sửa)

1. **Mã chức năng:** theo PDF 6.2, đường dẫn theo dõi là **TRK-04**, thông báo cho khách là **PLT-07**. `P22` đặt nhánh `feat/PLT-07-tracking-link` là sai → sửa thành `feat/TRK-04-tracking-link` trong T06.
2. **Báo cáo khảo sát câu 28 và mục 3 (mức thấp)** ghi biên bản bàn giao hai xe là ORD-07; theo PDF là **DSP-10** (ORD-07 là tạo đơn hàng loạt từ Excel) → sửa trong T02.
3. **Trạng thái ADR "Không làm"** (tiêu chí ra phase) không có trong `docs/adr/README.md`. Cách làm: nếu khách chấp nhận PWA thì vẫn viết ADR-27 "Giữ PWA", trạng thái `Đã chốt`; ADR-28 tương tự → sửa tiêu chí trong `P18` ở T06.
4. **Ma trận quyền:** `backend/src/test/resources/authz/permission-matrix.yaml` chép tay từ tab 7. P18 không thêm dòng vào bảng 5 × 32; quyền mới ghi ở bảng riêng "thêm khi làm phase Pxx" dưới ma trận, phase đó mới gộp vào cùng mã.

---

## P18-T01a · Bộ câu hỏi lần 2 (làm được ngay)

**Files:** Create `docs/khao-sat/2026-12-cau-hoi-lan-2.md`

Cấu trúc file: phần mở đầu (cách trả lời: khoanh một phương án), rồi mỗi câu một mục theo mẫu:

```markdown
### 2. Ứng dụng tài xế (câu khảo sát 56)
Hỏi: …? (ngôn ngữ của khách, không có mã BR/ADR/phase)

| Phương án | Anh/chị được gì | Thời gian thêm | Chi phí thêm |
| --- | --- | --- | --- |
| A … | … | … | … |

Trả lời: ☐ A ☐ B ☐ Khác: ……
```

- [ ] **Bước 1:** Viết 10 câu của bảng T01 trong `P18-chot-yeu-cau-khao-sat.md` (ứng dụng trên kho; thông báo; người → vai trò; phân quyền theo khách; ca đêm và SOS; Gaoqi; ngày tính kỳ; nơi và hạn lưu dữ liệu; tuyến cố định; giờ ca), mỗi câu 2–3 phương án. Câu người → vai trò là bảng điền tên.
- [ ] **Bước 2:** Thêm câu 58 (giải thích danh sách giai đoạn 2 bằng tình huống cụ thể, không dùng mã), 59, 64, 68.
- [ ] **Bước 3:** Phụ lục xác nhận các câu viết tay đọc từ bản scan (6, 7, 9, 25, 28, 45, 46, 52, 56, 57, 60, 62, 63, 65, 66, 67) và số liệu quy mô (7 xe, 7 tài xế, 1 bãi, giờ ca).
- [ ] **Bước 4:** Thời gian và chi phí chỉ ghi khi có nguồn (giá công bố tra lại lúc viết, kèm ngày tra); không có thì ghi "báo sau". Không ước lượng ngày công khi chủ dự án chưa duyệt.
- [ ] **Bước 5:** Kiểm: `grep -nE "BR-[0-9]|ADR-|P[0-9]{2}|cước" docs/khao-sat/2026-12-cau-hoi-lan-2.md` → không có kết quả.

## P18-T01b · Quyết định tạm thay biên bản

Ngày 2026-12-14 chủ dự án giao agent tự quyết. Kết quả ở `docs/khao-sat/2026-12-quyet-dinh.md` (khách **chưa** xác nhận). T02…T06 dựa vào file này thay cho biên bản; Đ-xx và ADR ghi rõ "quyết tạm, khách chưa xác nhận". Có biên bản sau thì đối chiếu và sửa bằng Đ-xx mới.

- [x] Ghi quyết định, lý do, việc vẫn phải lấy từ khách.
- [x] Chủ dự án duyệt ngày 2026-12-14. T02…T06 làm chung một PR theo yêu cầu chủ dự án.

## P18-T02 · Giả định và phạm vi (Đ-46) — theo file quyết định

**Files:** Modify `docs/00-tong-quan.md:35-54`, `docs/dinh-chinh-dac-ta.md` (cuối file), `docs/plan/README.md` § Điểm cần chủ dự án quyết, `docs/danh-gia/2026-12-14-…md` (ORD-07 → DSP-10)

- [ ] Viết Đ-46: quy mô 7 xe/7 tài xế/1 điều phối/12–20 chuyến một ngày, một bãi, ca 8h–20h và 17h–2h, Vietmap, Misa AMIS, danh sách chức năng kéo lên theo file quyết định.
- [ ] Sửa bảng giả định và đoạn "Không làm ở giai đoạn 1"; sửa con số "40 chức năng" nếu có chức năng được kéo lên; giữ "tính cước" trong danh sách không làm.
- [ ] Gạch điểm đã chốt trong README kế hoạch.
- [ ] Kiểm: `grep -rn "20–30 xe\|40 chức năng" docs/0*.md CLAUDE.md AGENTS.md` → mọi chỗ còn lại đều đúng chủ ý.

## P18-T03 · ADR-27 ứng dụng tài xế — theo file quyết định

**Files:** Create `docs/adr/ADR-27-<ten>.md`; Modify `docs/11-adr.md`, `docs/05-ung-dung-tai-xe.md` § Cài đặt, § Thông báo đẩy, § Thử trên thiết bị

- [ ] Viết theo mẫu `docs/adr/README.md`. Nếu "bắt buộc": TWA cho Android, vỏ Capacitor cho iOS, loại React Native/Flutter và TWA cả hai; tra lại phí và điều kiện của hai kho tại ngày viết. Nếu "không": "Giữ PWA", ghi dấu hiệu xem lại.
- [ ] Thêm dòng vào bảng tab 11; kiểm: `grep -n "ADR-27" docs/11-adr.md docs/05-ung-dung-tai-xe.md`.

## P18-T04 · ADR-28 thông báo ra ngoài (Đ-47) — theo file quyết định

**Files:** Create `docs/adr/ADR-28-<ten>.md`; Modify `docs/11-adr.md`, `docs/06-tich-hop-ben-ngoai.md` (mục mới "Thông báo ra ngoài"), `docs/01-kien-truc.md` (phân hệ `notification`), `docs/07-bao-mat.md` § Dữ liệu cá nhân

- [ ] Phạm vi kênh theo file quyết định: email (SES), Zalo ZNS sau `OutboundMessageSender`, WeChat chỉ nút sao chép đường dẫn; tra lại điều kiện SES/ZNS tại ngày viết.
- [ ] Ghi người nhận lấy từ đâu và dữ liệu cá nhân nào gửi cho bên thứ ba.
- [ ] `notification` không được gọi `order`/`masterdata` ngoài bảng phụ thuộc: liên hệ người nhận đi theo sự kiện (ADR-22).

## P18-T05 · Đặc tả chức năng kéo lên — theo file quyết định

Một PR mỗi chức năng, mỗi chức năng một Đ-xx; chỉ làm chức năng file quyết định đã chốt. Mỗi mục phải đủ: thuật ngữ (tab 2), BR từ BR-31, bảng và chỉ mục (tab 3), endpoint, quyền, sự kiện và ai nhận (tab 4), quyền (tab 7, bảng "thêm sau"), tham số cài đặt.

| Thứ tự | Phần | Phase chờ | Điểm phải chốt trong đặc tả |
| --- | --- | --- | --- |
| a | Ngày nghiệp vụ ca đêm | P19-T05 | Giờ cắt ngày; ảnh hưởng BR-23, `OVERNIGHT_COUNT`, báo cáo theo ngày |
| b | Đơn định kỳ ORD-06 | P21 | `RecurringOrder`, `ordering.recurring_orders`, việc nền, quyền `order.write` (Đ-49); một mẫu một ngày sinh đúng một đơn |
| c | Theo dõi TRK-04 và thông báo PLT-07 | P22 | Đường dẫn công khai ngoài `/api` (sửa `docs/04-api-su-kien.md:16`), hạn dùng, giới hạn tần suất, không lộ điểm khách khác |
| d | Thu hồi vỏ pallet (một phần MDM-09) | P25 | Cờ trên khách, chép vào việc tại điểm lúc gửi chuyến (Đ-24), số vỏ thu về, cột bảng kê |
| e | Hạn lưu ảnh riêng theo khách (quyết định 8b) | P26-T04 | Chép hạn vào `StopTask` lúc gửi chuyến (Đ-22); gỡ điểm còn mở của Đ-45 |

- [ ] Sau mỗi phần: chạy subagent `spec-reviewer` trên diff, sửa mâu thuẫn giữa tab 2/3/4/7.

## P18-T06 · Kế hoạch lại

**Files:** Modify `docs/plan/README.md`, `docs/plan/P18-…md` (tiêu chí ADR), `docs/plan/P19…P26` (mã BR, Đ, ADR, nhánh `feat/TRK-04-tracking-link`)

- [ ] Gắn ước lượng ngày công cho P19…P26, chủ dự án duyệt.
- [ ] Cập nhật bảng phase, đồ thị phụ thuộc, trạng thái P18.
- [ ] Kiểm: `grep -rn "PLT-07-tracking-link" docs/plan` → không còn.
