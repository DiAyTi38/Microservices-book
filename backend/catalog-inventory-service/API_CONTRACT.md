# `catalog-inventory-service` API Contract (Port `8082`)

> Tài liệu chuẩn cho **Dev 3 (`borrowing-reservation-service`)** và **Frontend (Mobile App Ảnh 1 & Desktop Web Ảnh 5)**.

## 1. Cơ chế xác thực
- **Public OPAC / Mobile App (Ảnh 1):** Các endpoint đọc danh mục (`GET /api/books`, `GET /api/books/search`, `GET /api/books/{id}`, `GET /api/books/{id}/copies`, `GET /api/authors/**`, `GET /api/categories/**`) cho phép truy cập công khai (`permitAll`).
- **Thủ thư / Admin:** Gửi header `Authorization: Bearer <jwt_token>` (`LIBRARIAN` hoặc `ADMIN`).
- **Service-to-Service (Dev 3 OpenFeign):** Gửi header `X-Internal-Secret: <INTERNAL_API_SECRET>`.

---

## 2. Endpoints tích hợp cho Dev 3 (`borrowing-reservation-service`)

### 2.1. Tra cứu bản sao theo Barcode — `GET /api/copies/{barcode}`
- **Headers:** `X-Internal-Secret: <secret>` (hoặc Bearer JWT của `LIBRARIAN`/`ADMIN`)
- **Response `200 OK`:**
```json
{
  "copyId": 9,
  "barcode": "BC-0009",
  "bookId": 5,
  "isbn": "9781617294549",
  "title": "Microservices Patterns",
  "status": "AVAILABLE",
  "shelfLocation": "Floor 2 / Tech / Shelf 02"
}
```
- **Lỗi `404 Not Found`:** `errorCode = "COPY_NOT_FOUND"`

### 2.2. Cập nhật trạng thái bản sao nguyên tử — `PATCH /api/copies/{barcode}/status`
- **Headers:** `X-Internal-Secret: <secret>` (hoặc Bearer JWT của `LIBRARIAN`/`ADMIN`)
- **Request Body:**
```json
{
  "expectedCurrentStatus": "AVAILABLE",
  "newStatus": "BORROWED"
}
```
- **Response `200 OK`:** Trả về `CopyDetailResponse` với `status` mới.
- **Lỗi `409 Conflict`:** `errorCode = "COPY_STATUS_CONFLICT"` khi trạng thái thực tế trong DB khác `expectedCurrentStatus`.
- **Lỗi `404 Not Found`:** `errorCode = "COPY_NOT_FOUND"`.

---

## 3. Endpoints cho Giao diện Mobile (Ảnh 1) & Desktop Holdings (Ảnh 5)
- `GET /api/books/search?keyword=&categoryId=&featured=&availableOnly=false&page=0&size=20&sortBy=id&sortDir=asc`
- `GET /api/books/{id}` — Chi tiết đầu sách kèm `totalCopies`, `availableCopies`, `borrowedCopies`, `heldCopies`, `reservable`. *(Lưu ý Spec v1.1: `reservable = true` khi `availableCopies == 0` chỉ phục vụ hiển thị trạng thái hết bản sao sẵn sàng trên UI Ảnh 1; S3 không cung cấp API đặt giữ sách).*
- `GET /api/books/{id}/copies` — Danh sách từng mã vạch bản sao của đầu sách (phục vụ popup `Copies` ở Ảnh 5).
- `GET /api/books/stats` — Thống kê tồn kho tổng thể (`LIBRARIAN`/`ADMIN`).
- `POST /api/books`, `PUT /api/books/{id}`, `DELETE /api/books/{id}` — Quản lý đầu sách (`LIBRARIAN`/`ADMIN`).
- `POST /api/books/{id}/copies` — Nhập thêm bản sao vật lý mới (`LIBRARIAN`/`ADMIN`).
- `GET /api/authors`, `POST /api/authors`, `PUT /api/authors/{id}`
- `GET /api/categories`, `POST /api/categories`, `PUT /api/categories/{id}`
