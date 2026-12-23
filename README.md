# Pandora Library — Smart Library Management System

Hệ thống Quản lý Thư viện Thông minh theo kiến trúc **5 Microservices (Spring Boot 3.5.6, Java 21, PostgreSQL 16)** kết hợp **Frontend ReactJS (Vite + TypeScript + Tailwind CSS)**.

## 0. Cấu trúc Thư mục Monorepo
```text
PandoraLibrary/
├── backend/                      # Parent pom.xml + 5 Spring Boot Microservices
│   ├── pom.xml
│   ├── identity-service/         # Port 8081
│   ├── catalog-inventory-service/# Port 8082
│   ├── borrowing-reservation-service/ # Port 8083
│   ├── fine-penalty-service/     # Port 8084
│   └── notification-service/     # Port 8085
├── frontend/                     # Ứng dụng ReactJS SPA (Cổng Bạn Đọc & Quầy Thủ Thư)
├── tests/
│   └── MANUAL_BUSINESS_TEST_CASES.md # Bộ 29 test case kiểm thử tay nghiệp vụ (Spec v1.1)
├── docker/                       # Script khởi tạo 5 logical DBs
├── docker-compose.yml            # PostgreSQL 16 + Mailpit
├── start-backend.sh              # Script khởi chạy nhanh 5 microservices (+ tùy chọn frontend)
└── .env.example                  # Biến môi trường dùng chung
```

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
- **Node.js:** 20 LTS trở lên & **npm** 10+ (để cài đặt và chạy `frontend/`)
- **Docker Desktop** (để chạy PostgreSQL 16 & Mailpit bằng `docker-compose.yml`)
- **DB Client (tùy chọn):** DBeaver / DataGrip để xem dữ liệu bảng

## 3. Hướng dẫn khởi chạy phần mềm (Full-stack)

### Bước 1: Tạo file `.env`
```bash
cp .env.example .env
```
*(Chỉnh sửa mật khẩu trong `.env` nếu cần. Tuyệt đối **không** commit `.env` lên Git.)*

### Bước 2: Khởi chạy PostgreSQL & Mailpit Docker
```bash
docker compose up -d
docker compose ps
```
- **PostgreSQL 16 (5 Logical DBs):** `localhost:5432`
- **Mailpit SMTP & Web UI (Xem email thông báo/nhắc hạn/biên lai):** SMTP `localhost:1025` — Giao diện Web UI tại `http://localhost:8025`

> **Lưu ý:** Script `docker/init-dbs.sh` chỉ chạy lần đầu khi volume `pandora_pg_data` còn trống. Trước buổi demo chính thức, nếu muốn làm mới toàn bộ dữ liệu mẫu chuẩn theo ngày hiện tại: `docker compose down -v && docker compose up -d`.

### Bước 3: Khởi chạy toàn bộ 5 Service Backend (`backend/`)
Cách nhanh nhất (tự bật Docker Postgres + Mailpit, nạp `.env`, build 1 lần và chạy cả 5 cổng `8081`–`8085`, nhấn `Ctrl+C` để dừng sạch):
```bash
./start-backend.sh                 # Build & chạy cả 5 service
./start-backend.sh --no-build      # Chạy nhanh khi không sửa code Java (~5s)
./start-backend.sh --with-frontend # Chạy cùng lúc cả 5 backend + frontend (5173)
./start-backend.sh status          # Kiểm tra trạng thái các cổng
./start-backend.sh stop            # Dừng toàn bộ service
```

Hoặc chạy lẻ từng service (Mac/Linux):
```bash
set -a && source .env && set +a
mvn -f backend/pom.xml -pl identity-service spring-boot:run
```
Hoặc cấu hình EnvFile / Environment Variables trong IntelliJ IDEA Run Configuration từ file `.env` ở thư mục gốc (chọn project Maven tại `backend/pom.xml`).

### Bước 3b: Khởi chạy Frontend ReactJS (`frontend/`)
```bash
cd frontend
cp .env.example .env
npm install
npm run dev
```
Truy cập ứng dụng tại `http://localhost:5173` (Vite tự động proxy API sang 5 port `8081`–`8085`). Xem thêm tại `frontend/README.md`.

### Bước 4: Kiểm tra Swagger UI & Tài khoản Demo Đồng bộ Liên Service
Sau khi các service chạy lên, truy cập Swagger UI tại `http://localhost:8081/swagger-ui.html` (thay `8081`..`8085` tương ứng từng service) và Mailpit UI tại `http://localhost:8025`.

| User ID | Username | Mật khẩu | Vai trò | Mã thẻ | Trạng thái mẫu (Demo Seed) |
| :-: | :--- | :--- | :---: | :--- | :--- |
| `1` | `librarian` | `Librarian@2026` | `LIBRARIAN` | *(Không có)* | Thủ thư quầy lưu hành & thu ngân |
| `2` | `reader1` | `Reader@2026` | `READER` | `PDR-2026-0001` | `ACTIVE` — Đang mượn `BC-0001` (còn 9 ngày) |
| `3` | `reader2` | `Reader@2026` | `READER` | `PDR-2026-0002` | `ACTIVE` — Đang mượn `BC-0003` (còn 2 ngày — dùng test *Trigger Run Now* nhắc hạn) |
| `4` | `reader3` | `Reader@2026` | `READER` | `PDR-2026-0003` | `ACTIVE` — Đang mượn `BC-0007` (trễ 2 ngày — trong thời gian ân hạn 3 ngày) |
| `5` | `reader4` | `Reader@2026` | `READER` | `PDR-2026-0004` | `LOCKED` (`OVERDUE_FINE`) — Đang mượn `BC-0005` trễ 9 ngày, phạt `45,000 VND` |

### Bước 5: Kiểm thử phần mềm
- **Chạy toàn bộ Unit/WebMvc Test của 5 Backend Microservices (JUnit 5):**
  ```bash
  mvn -f backend/pom.xml test
  ```
- **Kiểm tra biên dịch Frontend (TypeScript + Vite build):**
  ```bash
  npm --prefix frontend run typecheck && npm --prefix frontend run build
  ```
- **Kiểm thử tay nghiệp vụ End-to-End (29 Test Cases theo Spec v1.1):** Thực hiện theo hướng dẫn tại [tests/MANUAL_BUSINESS_TEST_CASES.md](./tests/MANUAL_BUSINESS_TEST_CASES.md).

### Xử lý nhanh lỗi thường gặp
- **`[vite] http proxy error ... ECONNREFUSED`:** Một hoặc nhiều service backend (`8081`–`8085`) chưa chạy. Chạy `./start-backend.sh status` để kiểm tra cổng nào đang `[DOWN]`, sau đó chạy `./start-backend.sh`.
- **Lỗi gửi email trên `notification-service`:** Kiểm tra container `pandora-mailpit` đã chạy chưa (`docker compose up -d`), truy cập `http://localhost:8025`.

### Lưu ý Tích hợp Frontend & Luồng Nghiệp vụ Chuẩn (Spec v1.1)
1. **Quy trình Trả sách quá hạn & Thu phạt (Ảnh 3 & Ảnh 4):** Sách quá hạn bắt buộc phải được **quét trả tại Quầy lưu hành (`POST /api/circulation/checkin`) trước** để chốt ngày trả thực tế (`returnedDate`) và số tiền phạt cuối cùng, sau đó mới thực hiện **Thu phạt / Miễn phạt (`POST /api/fines/{id}/pay` hoặc `/waive`)** để tự động mở khóa thẻ (nếu gọi thu phạt khi chưa trả sách, S4 trả về `409 LOAN_NOT_RETURNED`).
2. **Phạm vi Tính năng Đặt trước (Reservation — Ảnh 1):** Theo đặc tả *Spec v1.1*, backend S3 không triển khai API hàng chờ đặt trước (`reservations`). Cờ `reservable` và các bản sao `HELD` của Book #10 ở S2 chỉ dùng để hiển thị trạng thái hết sách trên kệ cho giao diện danh mục; Frontend không gọi API đặt giữ sách sang S3.

## 4. Quy tắc Git & Code chung
- Nhánh ổn định: `main` (không push trực tiếp).
- Nhánh tích hợp: `develop`.
- Nhánh làm việc cá nhân: tạo từ `develop`, đặt tên theo dạng `feat/dev1-identity`, `feat/dev2-catalog`, ...
- Đặt tên bảng và cột trong Flyway `V1__init.sql` hoàn toàn bằng `snake_case` chữ thường.
- Không tạo khóa ngoại (Foreign Key) chéo giữa các database khác nhau.
