#!/usr/bin/env bash
set -euo pipefail

# ==============================================================================
# Pandora Library — Script khởi chạy nhanh cả 5 Spring Boot Microservices
# Cách dùng:
#   ./start-backend.sh                 # Bật Docker + Build 5 JAR + Chạy 5 services
#   ./start-backend.sh --no-build      # Bỏ qua bước mvn package (dùng JAR đã build)
#   ./start-backend.sh --with-frontend # Chạy kèm Vite Frontend (port 5173)
#   ./start-backend.sh status          # Kiểm tra trạng thái các cổng
#   ./start-backend.sh stop            # Dừng toàn bộ tiến trình đang chạy từ script
# ==============================================================================

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
LOG_DIR="$ROOT_DIR/logs"
PID_FILE="$LOG_DIR/pandora-dev.pids"

SERVICES=(
  "identity-service:8081"
  "catalog-inventory-service:8082"
  "borrowing-reservation-service:8083"
  "fine-penalty-service:8084"
  "notification-service:8085"
)

NO_BUILD=false
WITH_FRONTEND=false
COMMAND="start"

for arg in "$@"; do
  case "$arg" in
    --no-build) NO_BUILD=true ;;
    --with-frontend) WITH_FRONTEND=true ;;
    stop|status|start) COMMAND="$arg" ;;
    -h|--help)
      sed -n '4,13p' "$0"
      exit 0
      ;;
    *)
      echo "Tham số không hợp lệ: $arg (dùng --help để xem hướng dẫn)" >&2
      exit 1
      ;;
  esac
done

check_port() {
  local port="$1"
  lsof -iTCP:"$port" -sTCP:LISTEN -P -n >/dev/null 2>&1
}

print_status() {
  echo "=== Trạng thái Pandora Library ==="
  local infra_ports=("PostgreSQL:5432" "Mailpit UI:8025" "Frontend Vite:5173")
  for entry in "${infra_ports[@]}"; do
    local name="${entry%%:*}"
    local port="${entry##*:}"
    if check_port "$port"; then
      printf "  [UP]   %-32s :%s\n" "$name" "$port"
    else
      printf "  [DOWN] %-32s :%s\n" "$name" "$port"
    fi
  done
  for entry in "${SERVICES[@]}"; do
    local svc="${entry%%:*}"
    local port="${entry##*:}"
    if check_port "$port"; then
      printf "  [UP]   %-32s :%s  (http://localhost:%s/swagger-ui.html)\n" "$svc" "$port" "$port"
    else
      printf "  [DOWN] %-32s :%s\n" "$svc" "$port"
    fi
  done
}

stop_services() {
  if [ ! -f "$PID_FILE" ]; then
    echo "Không tìm thấy file PID ($PID_FILE). Đang kiểm tra trạng thái hiện tại:"
    print_status
    return 0
  fi

  echo "Đang dừng các tiến trình Pandora Library..."
  while IFS=: read -r name pid; do
    if [ -n "${pid:-}" ] && kill -0 "$pid" 2>/dev/null; then
      kill "$pid" 2>/dev/null || true
      echo "  - Đã gửi tín hiệu dừng $name (PID $pid)"
    fi
  done < "$PID_FILE"

  sleep 1
  while IFS=: read -r name pid; do
    if [ -n "${pid:-}" ] && kill -0 "$pid" 2>/dev/null; then
      kill -9 "$pid" 2>/dev/null || true
    fi
  done < "$PID_FILE"

  rm -f "$PID_FILE"
  echo "Đã dừng sạch toàn bộ service."
}

if [ "$COMMAND" = "status" ]; then
  print_status
  exit 0
fi

if [ "$COMMAND" = "stop" ]; then
  stop_services
  exit 0
fi

# 1. Kiểm tra file .env ở thư mục gốc
if [ ! -f "$ROOT_DIR/.env" ]; then
  echo "Lỗi: Chưa có file .env tại $ROOT_DIR/.env" >&2
  echo "Hãy chạy: cp .env.example .env" >&2
  exit 1
fi

# 2. Kiểm tra xung đột cổng trước khi chạy
CONFLICT=false
for entry in "${SERVICES[@]}"; do
  svc="${entry%%:*}"
  port="${entry##*:}"
  if check_port "$port"; then
    echo "Cảnh báo: Cổng $port ($svc) đang được sử dụng bởi tiến trình khác!" >&2
    CONFLICT=true
  fi
done
if [ "$CONFLICT" = true ]; then
  echo "Hãy dừng các service cũ (thử: ./start-backend.sh stop) trước khi khởi chạy lại." >&2
  exit 1
fi

# 3. Khởi động hạ tầng Docker (PostgreSQL + Mailpit)
echo "[1/4] Đảm bảo Docker PostgreSQL & Mailpit đang chạy..."
(cd "$ROOT_DIR" && docker compose up -d)

# 4. Nạp biến môi trường từ .env
set -a
# shellcheck disable=SC1091
source "$ROOT_DIR/.env"
set +a

mkdir -p "$LOG_DIR"
: > "$PID_FILE"

# 5. Build 1 lần toàn bộ 5 JAR (tránh race condition và tiết kiệm ~1.5GB RAM so với 5x mvn spring-boot:run)
if [ "$NO_BUILD" = false ]; then
  echo "[2/4] Đang đóng gói 5 Spring Boot JAR (mvn package -DskipTests)..."
  mvn -f "$ROOT_DIR/backend/pom.xml" -DskipTests package -q
else
  echo "[2/4] Bỏ qua bước build (--no-build)..."
fi

cleanup() {
  echo ""
  echo "Nhận tín hiệu dừng — đang tắt toàn bộ 5 services..."
  stop_services >/dev/null 2>&1 || true
  exit 0
}
trap cleanup INT TERM

# 6. Khởi chạy 5 microservice bằng java -jar (mỗi service tối đa 384MB heap cho nhẹ máy)
echo "[3/4] Đang khởi chạy 5 microservices (log lưu tại ./logs/<service>.log)..."
for entry in "${SERVICES[@]}"; do
  svc="${entry%%:*}"
  port="${entry##*:}"
  jar_path=$(find "$ROOT_DIR/backend/$svc/target" -maxdepth 1 -name "${svc}-*.jar" ! -name "*.original" | head -n 1 || true)

  if [ -z "$jar_path" ] || [ ! -f "$jar_path" ]; then
    echo "Lỗi: Không tìm thấy file JAR cho $svc. Hãy chạy lại không có --no-build." >&2
    cleanup
  fi

  java -Xms128m -Xmx384m -jar "$jar_path" > "$LOG_DIR/$svc.log" 2>&1 &
  svc_pid=$!
  echo "$svc:$svc_pid" >> "$PID_FILE"
  echo "  - Khởi động $svc (port $port, PID $svc_pid)"
done

if [ "$WITH_FRONTEND" = true ]; then
  echo "  - Khởi động Frontend Vite (port 5173)..."
  npm --prefix "$ROOT_DIR/frontend" run dev > "$LOG_DIR/frontend.log" 2>&1 &
  fe_pid=$!
  echo "frontend:$fe_pid" >> "$PID_FILE"
fi

# 7. Đợi tất cả 5 cổng sẵn sàng (tối đa 60 giây)
echo "[4/4] Đang chờ 5 microservices mở cổng..."
MAX_WAIT=60
ELAPSED=0
while [ "$ELAPSED" -lt "$MAX_WAIT" ]; do
  READY_COUNT=0
  for entry in "${SERVICES[@]}"; do
    port="${entry##*:}"
    if check_port "$port"; then
      READY_COUNT=$((READY_COUNT + 1))
    fi
  done
  if [ "$READY_COUNT" -eq "${#SERVICES[@]}" ]; then
    break
  fi
  sleep 2
  ELAPSED=$((ELAPSED + 2))
done

echo ""
print_status
echo ""
if [ "$READY_COUNT" -lt "${#SERVICES[@]}" ]; then
  echo "Cảnh báo: Một số service chưa kịp mở cổng sau ${MAX_WAIT}s. Kiểm tra log trong thư mục ./logs/"
else
  echo "Tất cả 5 microservices đã sẵn sàng! Mailpit UI: http://localhost:8025"
fi
echo "Xem log trực tiếp: tail -f logs/<ten-service>.log"
echo "Nhấn Ctrl+C để dừng toàn bộ services gọn gàng."

wait
