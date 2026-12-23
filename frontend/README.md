# Pandora Library — Frontend (ReactJS + TypeScript + Vite)

Ứng dụng ReactJS SPA duy nhất phục vụ cả 2 vai trò (**Cổng Bạn Đọc** mobile-first và **Cổng Thủ Thư POS & Quản trị** desktop), kết nối trực tiếp tới 5 Spring Boot Microservices (`8081`–`8085`) theo **Spec v1.1**.

## 1. Khởi chạy nhanh

```bash
cd frontend
cp .env.example .env
npm install
npm run dev
```

Mở trình duyệt tại `http://localhost:5173`.
Mặc định `vite.config.ts` tự proxy 5 microservices:
- `/api/auth/`, `/api/patrons`, `/api/cards` → `http://localhost:8081` (`identity-service`)
- `/api/books`, `/api/copies`, `/api/authors`, `/api/categories` → `http://localhost:8082` (`catalog-inventory-service`)
- `/api/circulation`, `/api/loans` → `http://localhost:8083` (`borrowing-reservation-service`)
- `/api/fines` → `http://localhost:8084` (`fine-penalty-service`)
- `/api/notifications` → `http://localhost:8085` (`notification-service`)

## 2. Tài khoản Demo nhanh (Seed Data)

| Vai trò | Username | Mật khẩu | Trang đích |
| :--- | :--- | :--- | :--- |
| Thủ thư | `librarian` | `Librarian@2026` | `/admin/circulation` |
| Bạn đọc 1 (Bình thường) | `reader1` | `Reader@2026` | `/reader/account` |
| Bạn đọc 2 (Sắp đến hạn) | `reader2` | `Reader@2026` | `/reader/account` |
| Bạn đọc 3 (Ân hạn 3 ngày) | `reader3` | `Reader@2026` | `/reader/account` |
| Bạn đọc 4 (Bị khóa, phạt 45.000đ) | `reader4` | `Reader@2026` | `/reader/account` |

## 3. Lệnh kiểm thử

```bash
npm run typecheck
npm run build
```
