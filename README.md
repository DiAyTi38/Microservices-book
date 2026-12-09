# Pandora Library — Smart Library Management System

Hệ thống Quản lý Thư viện Thông minh theo kiến trúc **5 Microservices (Spring Boot 3.5.6, Java 21, PostgreSQL 16)**.

## 1. Phân bổ 5 Microservices

| Service | Phụ trách | Port | Database |
| :--- | :--- | :--- | :--- |
| `identity-service` | Dev 1 (Lead) | `8081` | `pandora_identity_db` |
| `catalog-inventory-service` | Dev 2 | `8082` | `pandora_catalog_db` |
| `borrowing-reservation-service` | Dev 3 | `8083` | `pandora_borrowing_db` |
| `fine-penalty-service` | Dev 4 | `8084` | `pandora_fine_db` |
| `notification-service` | Dev 5 | `8085` | `pandora_notification_db` |

## 2. Yêu cầu cài đặt
- **JDK:** 21 LTS (hoặc cao hơn; dự án khóa target compile ở Java 21)
- **Maven:** 3.9+
- **Docker Desktop** (để chạy PostgreSQL local bằng `docker-compose.yml`)
- **DB Client (tùy chọn):** DBeaver / DataGrip để xem dữ liệu bảng

## 3. Hướng dẫn khởi chạy nhanh (Ngày 01 - Ngày 02)

### Bước 1: Tạo file `.env`
```bash
cp .env.example .env
```
*(Chỉnh sửa mật khẩu trong `.env` nếu cần. Tuyệt đối **không** commit `.env` lên Git.)*

### Bước 2: Khởi chạy PostgreSQL Docker (1 Container — 5 Logical DBs)
```bash
docker compose up -d
docker compose logs -f pandora-postgres
```
Kiểm tra trạng thái `healthy`:
```bash
docker compose ps
```
> **Lưu ý:** Script `docker/init-dbs.sh` chỉ chạy lần đầu khi volume `pandora_pg_data` còn trống. Nếu cần reset trắng toàn bộ DB để chạy lại script init: `docker compose down -v && docker compose up -d`.

### Bước 3: Nạp biến môi trường và chạy Service của bạn
Ví dụ chạy `identity-service` (Mac/Linux):
```bash
set -a && source .env && set +a
mvn -pl identity-service spring-boot:run
```
Hoặc cấu hình EnvFile / Environment Variables trong IntelliJ IDEA Run Configuration từ file `.env`.

### Bước 4: Kiểm tra Swagger UI
Sau khi service chạy lên (từ Ngày 05), truy cập:
- `http://localhost:8081/swagger-ui.html` (thay `8081` bằng port service của bạn).

## 4. Quy tắc Git & Code chung
- Nhánh ổn định: `main` (không push trực tiếp).
- Nhánh tích hợp: `develop`.
- Nhánh làm việc cá nhân: tạo từ `develop`, đặt tên theo dạng `feat/dev1-identity`, `feat/dev2-catalog`, ...
- Đặt tên bảng và cột trong Flyway `V1__init.sql` hoàn toàn bằng `snake_case` chữ thường.
- Không tạo khóa ngoại (Foreign Key) chéo giữa các database khác nhau.
