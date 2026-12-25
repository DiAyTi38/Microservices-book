# `identity-service` API Contract (Port `8081`)

> Tài liệu chuẩn cho **Dev 3 (`borrowing-reservation-service`)**, **Dev 4 (`fine-penalty-service`)** và **Frontend**.

## 1. Cơ chế xác thực
- **Frontend / Người dùng:** Gửi header `Authorization: Bearer <jwt_token>`
- **Service-to-Service (Feign / Cron Job 00:00):** Gửi header `X-Internal-Secret: <INTERNAL_API_SECRET>`

---

## 2. Endpoints cho Service khác (Feign Client)

### 2.1. Kiểm tra thẻ mượn — Dùng cho **Dev 3** (`Checkout`)
- **Method & Path:** `GET /api/cards/{cardNo}/validate`
- **Headers:** `X-Internal-Secret: <secret>` (hoặc Bearer JWT của `LIBRARIAN`)
- **Response `200 OK`:**
```json
{
  "valid": true,
  "cardNumber": "PDR-2026-1024",
  "patronId": 2,
  "fullName": "Nguyen Van A",
  "username": "reader1",
  "email": "reader1@pandora.local",
  "status": "ACTIVE",
  "issuedDate": "2026-12-09",
  "expiryDate": "2027-12-09",
  "lockReason": null
}
```
- **Lưu ý tích hợp:** Khi thẻ bị khóa (`LOCKED`) hoặc hết hạn (`EXPIRED`), API vẫn trả `200 OK` với `"valid": false` để Dev 3 đọc `status` & `lockReason` hiển thị cảnh báo đỏ trên quầy POS (Ảnh 3). Chỉ khi `cardNo` không tồn tại mới trả `404 Not Found`.

### 2.2. Khóa / Mở khóa thẻ — Dùng cho **Dev 4** (`Cron 00:00` & `Thu phạt`)
- **Method & Path:** `PATCH /api/cards/{cardNo}/status`
- **Headers:** `X-Internal-Secret: <secret>` (hoặc Bearer JWT của `LIBRARIAN`)
- **Request Body (Khóa thẻ):**
```json
{
  "status": "LOCKED",
  "lockReason": "OVERDUE_FINE"
}
```
- **Request Body (Mở thẻ sau thu phạt):**
```json
{
  "status": "ACTIVE",
  "lockReason": null
}
```
- **Response `200 OK`:**
```json
{
  "id": 1,
  "cardNumber": "PDR-2026-1024",
  "patronId": 2,
  "fullName": "Nguyen Van A",
  "email": "reader1@pandora.local",
  "status": "LOCKED",
  "issuedDate": "2026-12-09",
  "expiryDate": "2027-12-09",
  "lockReason": "OVERDUE_FINE",
  "updatedAt": "2026-12-09T14:00:00+07:00"
}
```

---

## 3. Endpoints cho Auth & Quản lý Bạn đọc (Frontend / Mobile)
- `POST /api/auth/login` — Đăng nhập (trả JWT + `role` + `cardNumber`).
  - Tài khoản Thủ thư mặc định: `librarian` / `Librarian@2026` (`userId = 1`).
  - Tài khoản Độc giả mẫu (`V2__seed_demo_data.sql`): `reader1`..`reader4` / `Reader@2026` (`userId = 2..5`, thẻ `PDR-2026-0001`..`PDR-2026-0004`).
- `POST /api/auth/register` — Đăng ký tài khoản độc giả mới (`READER`, bắt đầu từ `userId >= 6`).
- `POST /api/cards/issue` — Cấp thẻ mượn cho `userId` (`LIBRARIAN`, mỗi user tối đa 1 thẻ).
- `POST /api/cards/{cardNo}/renew` — Gia hạn ngày hết hạn thẻ thêm `validityMonths` tháng (mặc định 12, chỉ cho phép khi không còn khóa phạt `OVERDUE_FINE`/`LOST_BOOK_FINE`, tự mở lại thẻ `EXPIRED` → `ACTIVE`).
- `GET /api/patrons?status=ACTIVE|LOCKED|EXPIRED&keyword=&page=0&size=20` — Danh sách toàn bộ bạn đọc `READER` (bao gồm cả tài khoản mới đăng ký chưa có thẻ khi không lọc `status`, tự động suy diễn `EXPIRED` theo `expiryDate`).
- `GET /api/patrons/stats` — Thống kê tổng bạn đọc và số thẻ hiệu lực theo trạng thái (Ảnh 4).
- `GET /api/patrons/me` — Hồ sơ & thẻ điện tử của bạn đọc đang đăng nhập (Ảnh 2).
- `PUT /api/patrons/me` — Bạn đọc tự cập nhật hồ sơ cá nhân (`fullName`, `email`, `phone`), đồng thời đồng bộ snapshot `patronName`/`patronEmail` sang S3 & S4 (best-effort).
- `GET /api/patrons/{id}` — Chi tiết bạn đọc theo `userId` (`LIBRARIAN`).

## 4. Định dạng lỗi chuẩn (`4xx` / `5xx`)
```json
{
  "timestamp": "2026-12-09T14:00:00+07:00",
  "status": 404,
  "errorCode": "CARD_NOT_FOUND",
  "message": "Member card not found: PDR-2026-9999",
  "path": "/api/cards/PDR-2026-9999/validate",
  "validationErrors": null
}
```
