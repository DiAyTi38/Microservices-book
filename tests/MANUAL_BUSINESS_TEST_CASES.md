# Bộ Test Tay Nghiệp Vụ Chức Năng (Manual UAT) — Pandora Library

Tài liệu kiểm thử thủ công toàn bộ luồng nghiệp vụ theo **Spec v1.1** trên giao diện web ReactJS (`http://localhost:5173`) và hộp thư kiểm thử Mailpit (`http://localhost:8025`).

---

## 0. Điều kiện chuẩn bị trước khi test

1. Đảm bảo toàn bộ hạ tầng và 5 microservices đang `[UP]` bằng lệnh:
   ```bash
   cd /Users/trandat/dev/workspace/java/Quanlythuvien/PandoraLibrary
   ./start-backend.sh status
   ```
   *(Phải có: PostgreSQL `:5432`, Mailpit `:8025`, Frontend `:5173`, và 5 services `:8081`–`:8085`.)*
2. **Thứ tự test quan trọng:** Thực hiện theo đúng thứ tự từ **Nhóm 1 → Nhóm 7**. Riêng **Nhóm 6 (Test `reader4` trả sách quá hạn & mở khóa thẻ)** sẽ làm thay đổi dữ liệu mẫu `reader4` — nên chạy cuối cùng; nếu cần test lại từ đầu, reset DB bằng:
   ```bash
   docker compose down -v && docker compose up -d
   ```
3. **Danh sách tài khoản mẫu (Seed Data):**
   - Thủ thư: `librarian` / `Librarian@2026`
   - Bạn đọc 1 (Bình thường): `reader1` / `Reader@2026` — Thẻ `PDR-2026-0001` (đang mượn `BC-0001`, còn 9 ngày)
   - Bạn đọc 2 (Sắp đến hạn): `reader2` / `Reader@2026` — Thẻ `PDR-2026-0002` (đang mượn `BC-0003`, còn 2 ngày)
   - Bạn đọc 3 (Ân hạn 3 ngày): `reader3` / `Reader@2026` — Thẻ `PDR-2026-0003` (đang mượn `BC-0007`, trễ 2 ngày)
   - Bạn đọc 4 (Bị khóa thẻ): `reader4` / `Reader@2026` — Thẻ `PDR-2026-0004` (đang mượn `BC-0005`, trễ 9 ngày, phạt `45.000 đ`)

---

## Nhóm 1: Tra cứu OPAC công khai & Phân quyền (Ảnh 1 + Auth)

| Mã TC | Tên kịch bản | Bước thực hiện trên giao diện | Kết quả mong đợi | Đạt? |
| :--- | :--- | :--- | :--- | :-: |
| **M-01** | Xem Kho Sách khi chưa đăng nhập | Mở ẩn danh `http://localhost:5173/` | Hiển thị **Sách nổi bật trong tuần** (Hero Card xanh), dải lọc danh mục, danh sách đầu sách thật từ S2. **Không có** nút đặt giữ sách giả (Spec v1.1). | [ ] |
| **M-02** | Tìm kiếm & Lọc sách | Nhập `Clean` vào ô tìm kiếm → bấm nút **Chỉ hiện còn sách** → chọn 1 danh mục bất kỳ | Danh sách lọc khớp từ khóa/danh mục; bấm vào 1 đầu sách mở **Drawer Chi tiết** thấy đủ ISBN, DDC, vị trí kệ và danh sách từng mã bản sao `BC-xxxx`. | [ ] |
| **M-03** | Chặn truy cập trái phép trang Thủ thư | Khi chưa đăng nhập, gõ thẳng URL `/admin/circulation` | Tự động chuyển hướng về `/login`. | [ ] |
| **M-04** | Phân quyền `READER` không vào được POS | Đăng nhập `reader1` → gõ thẳng URL `/admin/patrons` hoặc `/admin/jobs` | Hệ thống chặn và đẩy về `/reader/account`. | [ ] |
| **M-05** | Đăng nhập sai mật khẩu | Vào `/login`, nhập `reader1` / `SaiMatKhau` → bấm **Đăng nhập** | Hiện thông báo lỗi màu đỏ tiếng Việt *"Tên đăng nhập hoặc mật khẩu không chính xác"*, không bị văng lỗi trắng trang. | [ ] |

---

## Nhóm 2: Cổng Bạn Đọc — Thẻ Điện Tử, Gia Hạn & Hộp Thư (Ảnh 2)

| Mã TC | Tên kịch bản | Bước thực hiện trên giao diện | Kết quả mong đợi | Đạt? |
| :--- | :--- | :--- | :--- | :-: |
| **M-06** | Hiển thị Thẻ điện tử & 3 KPI | Đăng nhập `reader1` → vào `/reader/account` | Hiện thẻ navy `PDR-2026-0001` trạng thái **Thẻ đang hoạt động**; KPI Đang mượn `1 cuốn` (Hạn ngạch `5`), Hạn trả gần nhất `9 ngày`, Phạt tồn đọng `0 đ`. | [ ] |
| **M-07** | Mở mã vạch / QR quét mượn trả | Bấm **Mở mã quét mượn trả >** trên thẻ điện tử | Mở Modal hiển thị đồng thời **mã QR** và **mã vạch Code128** của `PDR-2026-0001`. | [ ] |
| **M-08** | Gia hạn online +14 ngày & Giới hạn tối đa 2 lần | Tại phiếu mượn `BC-0001` của `reader1`, bấm **Gia hạn online (+14 ngày)** lần 1 → lần 2 → quan sát lần 3 | Lần 1: hạn trả tăng +14 ngày, hiển thị `Đã gia hạn: 1/2 lần`. Lần 2: tăng tiếp +14 ngày, hiển thị `2/2 lần`. Sau lần 2: nút gia hạn tự động bị vô hiệu hóa kèm lý do *"Đã đạt tối đa 2 lần gia hạn"*. | [ ] |
| **M-09** | Kiểm tra hộp thư thông báo & Mailpit | Bấm icon **Chuông** góc phải trên cùng của `reader1`; đồng thời mở `http://localhost:8025` | Hộp thư hiện thông báo **Gia hạn** mới nhất, bấm **Đánh dấu đọc tất cả** chấm đỏ biến mất; trên Mailpit thấy email HTML thông báo gia hạn gửi tới `reader1@pandora.local`. | [ ] |
| **M-10** | Trạng thái ân hạn (Grace Period 1–3 ngày) | Đăng xuất → đăng nhập `reader3` (`PDR-2026-0003`) | Thẻ vẫn **Đang hoạt động**, Phạt tồn đọng **`0 đ`** (vì trễ 2 ngày <= 3 ngày ân hạn), phiếu `BC-0007` hiện badge vàng **Ân hạn (trễ 2 ngày)** và **không cho gia hạn online**. | [ ] |
| **M-11** | Trạng thái bị khóa thẻ ở góc nhìn Bạn đọc | Đăng xuất → đăng nhập `reader4` (`PDR-2026-0004`) | Thẻ hiện badge đỏ **Thẻ đang bị khóa**, banner đỏ cảnh báo lý do `OVERDUE_FINE`, KPI Phạt tồn đọng **`45.000 đ`**, vào tab **Lịch sử trả & Phạt → Sổ tiền phạt** thấy chi tiết khoản phạt `BC-0005`. | [ ] |

---

## Nhóm 3: Quản lý Danh Mục, Tác Giả & Bản Sao Vật Lý (Ảnh 5)

*(Đăng nhập tài khoản Thủ thư `librarian` / `Librarian@2026`)*

| Mã TC | Tên kịch bản | Bước thực hiện trên giao diện | Kết quả mong đợi | Đạt? |
| :--- | :--- | :--- | :--- | :-: |
| **M-12** | Xem thống kê kho & lọc đầu sách | Vào **Kho Sách** (`/admin/catalog`) | 6 thẻ KPI thật từ S2 hiển thị khớp tổng đầu sách, bản sao, sẵn có, đang mượn; lọc theo danh mục và tìm theo ISBN hoạt động đúng. | [ ] |
| **M-13** | Thêm đầu sách mới + Tạo nhanh Tác giả/Danh mục | Bấm **+ Thêm đầu sách mới** → điền ISBN duy nhất (VD `978-604-999001`), Tên sách `Test Clean Code`, chọn Tác giả & Danh mục, DDC `005.1`, Kệ `Tầng 2 / Kệ Test`, Số bản sao ban đầu `2` → **Tạo đầu sách** | Tạo thành công, sách mới xuất hiện trong bảng với `Tổng bản = 2`, `Sẵn có = 2`. | [ ] |
| **M-14** | Nhập thêm bản sao & Đổi trạng thái Bảo trì | Trên sách vừa tạo bấm **Bản sao (2)** → nhập mã mới `BC-TEST-01` → **Thêm bản sao** → đổi trạng thái `BC-TEST-01` sang **Bảo trì** rồi về **Sẵn sàng** | Bản sao mới hiển thị ngay; khi ở **Bảo trì**, số `Sẵn có` ngoài bảng giảm 1; đổi lại **Sẵn sàng** thì tăng lại. | [ ] |
| **M-15** | Xuất CSV & In tem mã vạch | Tick chọn 2 đầu sách → bấm **Xuất CSV** và bấm **In tem mã vạch** | Tải về file `pandora-catalog-holdings.csv` mở tiếng Việt không lỗi font; Modal in tem hiện mã vạch Code128 cho từng bản sao. | [ ] |

---

## Nhóm 4: Đăng Ký Bạn Đọc Mới & Cấp Thẻ (Ảnh 4)

| Mã TC | Tên kịch bản | Bước thực hiện trên giao diện | Kết quả mong đợi | Đạt? |
| :--- | :--- | :--- | :--- | :-: |
| **M-16** | Tạo bạn đọc mới & Cấp thẻ ngay | Vào **Bạn Đọc & Thu Phạt** (`/admin/patrons`) → bấm **Đăng ký bạn đọc mới** → nhập `testuser01` / `Reader@2026` / `Nguyễn Test` / `test01@pandora.local`, giữ tick **Cấp thẻ ngay (12 tháng)** → **Tạo bạn đọc** | Toast báo thành công kèm mã thẻ mới `PDR-2026-xxxx`; bạn đọc xuất hiện trong bảng ở trạng thái **Hoạt động**, nợ phạt `0 đ`. | [ ] |
| **M-17** | Tạo bạn đọc chưa cấp thẻ → Cấp thẻ sau | Tạo thêm `testuser02` nhưng **bỏ tick** Cấp thẻ ngay → tìm `testuser02` trong bảng → bấm nút **Cấp thẻ** | Ban đầu hiện **Chưa có thẻ**; sau khi bấm **Cấp thẻ**, sinh mã thẻ mới và chuyển sang **Hoạt động**. | [ ] |
| **M-18** | Khóa / Mở thẻ thủ công | Chọn `testuser01` → ở panel bên phải bấm biểu tượng **Ổ khóa** để khóa, sau đó bấm mở lại | Trạng thái thẻ đổi tức thì `Hoạt động ↔ Bị khóa`, bộ đếm tab phía trên cập nhật theo. | [ ] |

---

## Nhóm 5: Quầy Lưu Hành POS — Mượn / Trả & Các Ràng Buộc Nghiệp Vụ (Ảnh 3)

| Mã TC | Tên kịch bản | Bước thực hiện trên giao diện | Kết quả mong đợi | Đạt? |
| :--- | :--- | :--- | :--- | :-: |
| **M-19** | Quét thẻ & Cho mượn (Check-out) | Vào **Quầy Lưu Hành** (`/admin/circulation`) → nhập mã thẻ của `testuser01` → **Kiểm tra** → ở khung phải quét mã `BC-TEST-01` → bấm **Cho mượn (Check-out)** | Hiện toast thành công kèm hạn trả (+14 ngày); `BC-TEST-01` xuất hiện trong bảng *Sách đang mượn*; số sách đang mượn của `testuser01` tăng lên `1 / 5 cuốn`; Mailpit nhận email `LOAN_CHECKOUT`. | [ ] |
| **M-20** | Chặn xóa đầu sách khi còn bản đang mượn | Quay lại **Kho Sách** (`/admin/catalog`) → bấm icon **Thùng rác** xóa cuốn `Test Clean Code` (đang có `BC-TEST-01` được mượn) | Hệ thống **chặn xóa** và hiện lỗi tiếng Việt: *"Không thể xóa đầu sách khi vẫn còn bản sao đang mượn hoặc đang giữ"*. | [ ] |
| **M-21** | Chặn mượn trùng bản sao đang được mượn | Tại **Quầy Lưu Hành**, quét lại `BC-TEST-01` | Hệ thống nhận diện trạng thái **Đang được mượn** (hiện tên người đang mượn `Nguyễn Test`), chỉ hiện nút **Nhận trả sách (Check-in)**, không cho Check-out trùng. | [ ] |
| **M-22** | Nhận trả sách đúng hạn (Check-in) | Bấm **Check-in** cho `BC-TEST-01` (không cần nhập thẻ bạn đọc trước vẫn phải trả được) | Banner xanh xác nhận trả đúng hạn, `0 đ` phạt; bản sao trở về **Sẵn sàng**; quay lại **Kho Sách** lúc này xóa được `Test Clean Code` bình thường. | [ ] |
| **M-23** | Chặn Check-out với thẻ bị khóa | Tại **Quầy Lưu Hành**, bấm thẻ mẫu `0004` (`PDR-2026-0004`) → chuyển tab *Bản sao sẵn trên kệ* | Cột trái báo đỏ **Đã khóa — OVERDUE_FINE: 45.000 đ**, hiện cảnh báo Spec v1.1 còn 1 sách quá hạn chưa trả; toàn bộ nút **Check-out** bị vô hiệu hóa. | [ ] |

---

## Nhóm 6: Giám Sát Tác Vụ Ngầm & Nhắc Hạn 2 Ngày (Ảnh 6)

| Mã TC | Tên kịch bản | Bước thực hiện trên giao diện | Kết quả mong đợi | Đạt? |
| :--- | :--- | :--- | :--- | :-: |
| **M-24** | Chạy tay Overdue & Fine Scanner (S4) | Vào **Tác Vụ Ngầm** (`/admin/jobs`) → bấm **Kích hoạt chạy quét thủ công (Trigger Run Now)** | Toast báo hoàn tất kèm số phiếu quét & thời gian chạy (ms); mở tab **Lịch sử chạy Job S4** thấy dòng mới nhất loại **Thủ công** trạng thái `SUCCESS`. | [ ] |
| **M-25** | Chạy tay Job nhắc hạn 2 ngày & Chống spam trùng (S5) | Bấm **Chạy job nhắc hạn (còn 2 ngày)** lần 1 → kiểm tra Mailpit (`reader2@pandora.local`, cuốn `BC-0003`) → bấm chạy lần 2 | Lần 1 gửi thông báo nhắc hạn cho `reader2` (thấy cả trong tab *Nhật ký Email / In-App S5* và Mailpit); lần 2 hiện **`gửi 0 thông báo (bỏ qua >= 1)`** do cơ chế `dedupKey` chống gửi trùng trong cùng ngày. | [ ] |

---

## Nhóm 7: Kịch Bản Đinh (Spec v1.1) — Trả Sách Quá Hạn → Thu Phạt → Tự Động Mở Khóa Thẻ (Ảnh 3 → Ảnh 4)

> **Lưu ý:** Thực hiện cuối cùng vì sẽ giải phóng trạng thái quá hạn của tài khoản mẫu `reader4` (`PDR-2026-0004`, cuốn `BC-0005`, phạt `45.000 đ`).

| Mã TC | Tên kịch bản | Bước thực hiện trên giao diện | Kết quả mong đợi | Đạt? |
| :--- | :--- | :--- | :--- | :-: |
| **M-26** | Chặn thu phạt trước khi trả sách (`LOAN_NOT_RETURNED`) | Vào **Bạn Đọc & Thu Phạt** (`/admin/patrons`) → chọn `reader4` (`PDR-2026-0004`) | Panel **Quầy Thu Ngân** bên phải hiển thị khoản phạt `45.000 đ` kèm khung cảnh báo vàng **"Chưa trả sách (bắt buộc Check-in trước)"**, nút **Xác nhận thu tiền** bị khóa và hiện nút **Check-in ngay →**. | [ ] |
| **M-27** | Check-in chốt phạt sách quá hạn `BC-0005` | Bấm **Check-in ngay →** (tự điền `BC-0005` tại `/admin/circulation`) → bấm **Nhận trả sách (Check-in)** | Hiện banner cam xác nhận đã trả `BC-0005` (trễ 9 ngày), **chốt cố định phạt `45.000 đ`** và hiện nút **Thu phạt & Mở khóa thẻ →**. | [ ] |
| **M-28** | Thu phạt Tiền mặt (hoặc VietQR) & Tự động mở khóa thẻ | Bấm **Thu phạt & Mở khóa thẻ →** → tại Quầy Thu Ngân chọn **Tiền mặt tại quầy**, nhập *Tiền khách đưa* `50000` (xác nhận *Tiền thối lại* hiện `5.000 đ`) → bấm **Xác nhận thu tiền mặt & Mở khóa thẻ** | Toast thông báo thu phạt thành công và **TỰ ĐỘNG MỞ KHÓA THẺ**; trạng thái `PDR-2026-0004` chuyển ngay sang **Hoạt động** (`ACTIVE`), nợ phạt về **`0 đ`**, KPI *Thu hôm nay* tăng thêm `45.000 đ`. | [ ] |
| **M-29** | Kiểm tra biên lai Email & Khả năng mượn lại | Mở Mailpit (`http://localhost:8025`); sau đó quay lại **Quầy Lưu Hành** quét lại `PDR-2026-0004` | Mailpit có email **Biên lai thanh toán tiền phạt** gửi `reader4@pandora.local`; tại Quầy Lưu Hành thẻ `PDR-2026-0004` hiện xanh **Thẻ hợp lệ — Sẵn sàng cho mượn**. | [ ] |
