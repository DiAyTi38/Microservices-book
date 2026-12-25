import axios from 'axios';
import type { ApiErrorResponse } from '@/types/common';

const ERROR_CODE_MESSAGES: Record<string, string> = {
  UNAUTHORIZED: 'Phiên đăng nhập đã hết hạn hoặc bạn chưa đăng nhập.',
  FORBIDDEN: 'Bạn không có quyền thực hiện thao tác này.',
  INVALID_CREDENTIALS: 'Tên đăng nhập hoặc mật khẩu không chính xác.',
  USERNAME_EXISTS: 'Tên đăng nhập đã tồn tại trong hệ thống.',
  USERNAME_ALREADY_EXISTS: 'Tên đăng nhập đã tồn tại trong hệ thống.',
  EMAIL_EXISTS: 'Email này đã được đăng ký cho tài khoản khác.',
  EMAIL_ALREADY_EXISTS: 'Email này đã được đăng ký cho tài khoản khác.',
  CARD_NOT_FOUND: 'Không tìm thấy mã thẻ bạn đọc này.',
  CARD_ALREADY_EXISTS: 'Bạn đọc này đã được cấp thẻ thư viện.',
  CARD_NOT_ACTIVE: 'Thẻ bạn đọc hiện không ở trạng thái hoạt động (bị khóa hoặc hết hạn).',
  CARD_LOCKED: 'Thẻ bạn đọc đang bị khóa do vi phạm quá hạn.',
  CARD_EXPIRED: 'Thẻ bạn đọc đã hết hạn sử dụng.',
  CARD_EXPIRED_CANNOT_ACTIVATE: 'Thẻ đã hết hạn sử dụng — vui lòng gia hạn thẻ trước khi kích hoạt.',
  FINE_LOCK_CANNOT_MANUAL_UNLOCK:
    'Không thể mở khóa thủ công khi thẻ đang bị khóa do nợ phạt; vui lòng thu phạt hoặc miễn phạt tại Quầy Thu Ngân.',
  CARD_HAS_FINE_LOCK:
    'Không thể gia hạn thẻ khi bạn đọc vẫn còn khóa do nợ phạt; vui lòng xử lý khoản phạt trước.',
  COPY_NOT_FOUND: 'Không tìm thấy bản sao sách với mã vạch này.',
  COPY_NOT_AVAILABLE: 'Bản sao sách này hiện không có sẵn để cho mượn.',
  COPY_STATUS_CONFLICT: 'Trạng thái bản sao vừa thay đổi bởi thao tác khác, vui lòng tải lại.',
  COPY_CURRENTLY_BORROWED: 'Không thể đổi trạng thái thủ công bản sao đang được mượn; hãy dùng Quầy Lưu Hành.',
  FORBIDDEN_COPY_TRANSITION: 'Chỉ hệ thống mượn trả mới được chuyển trạng thái vào/ra Đang mượn (BORROWED).',
  HELD_STATUS_NOT_SUPPORTED:
    'Trạng thái Tạm giữ (HELD) không được hỗ trợ ở phiên bản hiện tại (chưa mở đặt giữ chỗ); hãy chọn Sẵn sàng, Bảo trì hoặc Báo mất.',
  MAX_ACTIVE_LOANS_REACHED: 'Bạn đọc đã đạt hạn ngạch tối đa 5 cuốn sách đang mượn.',
  OVERDUE_LOAN_EXISTS: 'Bạn đọc đang có sách quá hạn (từ 4 ngày trở lên) chưa trả nên tạm không thể mượn thêm hoặc gia hạn.',
  UNPAID_FINE_EXISTS: 'Bạn đọc còn khoản tiền phạt chưa thanh toán nên không thể mượn hoặc gia hạn.',
  UNPAID_FINES_EXIST: 'Bạn đọc còn khoản tiền phạt chưa thanh toán nên không thể mượn hoặc gia hạn.',
  MAX_RENEWALS_REACHED: 'Phiếu mượn này đã đạt giới hạn tối đa 2 lần gia hạn.',
  OVERDUE_LOAN_CANNOT_RENEW: 'Sách đã quá hạn không thể gia hạn online, vui lòng trả sách tại quầy.',
  LOAN_OVERDUE_CANNOT_RENEW: 'Sách đã quá hạn không thể gia hạn online, vui lòng trả sách tại quầy.',
  LOAN_NOT_FOUND: 'Không tìm thấy phiếu mượn đang hoạt động cho bản sao này.',
  LOAN_ALREADY_LOST: 'Phiếu mượn này đã được báo mất trước đó.',
  LOAN_NOT_ACTIVE: 'Chỉ có thể thao tác trên phiếu mượn đang hoạt động.',
  LOST_REPORT_FAILED: 'Không thể hoàn tất báo mất sách; trạng thái bản sao đã được hoàn tác.',
  LOAN_NOT_RETURNED:
    'Bắt buộc quét trả sách (Check-in) tại Quầy Lưu Hành trước khi thu tiền phạt để chốt số tiền cuối cùng.',
  FINE_ALREADY_SETTLED: 'Khoản phạt này đã được thanh toán hoặc miễn phạt trước đó.',
  FINE_NOT_FOUND: 'Không tìm thấy khoản phạt này.',
  DUPLICATE_PAYMENT_REFERENCE: 'Mã giao dịch tham chiếu này đã tồn tại trong sổ thu ngân.',
  MIXED_PATRON_FINES: 'Chỉ có thể thanh toán gộp các khoản phạt của cùng một bạn đọc.',
  BOOK_HAS_ACTIVE_COPIES: 'Không thể xóa đầu sách khi vẫn còn bản sao đang mượn hoặc đang giữ.',
  ISBN_ALREADY_EXISTS: 'Mã ISBN này đã tồn tại trong danh mục.',
  BARCODE_ALREADY_EXISTS: 'Mã vạch bản sao này đã tồn tại.',
  JOB_ALREADY_RUNNING: 'Tác vụ quét quá hạn hiện đang chạy, vui lòng đợi hoàn tất.',
  DOWNSTREAM_SERVICE_UNAVAILABLE:
    'Một microservice liên kết tạm thời không phản hồi. Hãy kiểm tra cả 5 dịch vụ đang chạy.',
};

export function extractApiError(error: unknown): {
  code: string;
  message: string;
  status?: number;
  validationErrors?: Record<string, string> | null;
} {
  if (axios.isAxiosError<ApiErrorResponse>(error)) {
    const data = error.response?.data;
    const status = error.response?.status;

    if (!error.response) {
      return {
        code: 'NETWORK_ERROR',
        message: 'Không thể kết nối tới máy chủ API. Hãy kiểm tra các microservice backend đã khởi chạy chưa.',
      };
    }

    const code = data?.errorCode || `HTTP_${status ?? 500}`;
    const mapped = ERROR_CODE_MESSAGES[code];
    let message = mapped || data?.message || 'Đã xảy ra lỗi không xác định từ hệ thống.';

    if (data?.validationErrors && Object.keys(data.validationErrors).length > 0) {
      const firstDetail = Object.values(data.validationErrors)[0];
      message = `${message} (${firstDetail})`;
    }

    return {
      code,
      message,
      status,
      validationErrors: data?.validationErrors,
    };
  }

  if (error instanceof Error) {
    return { code: 'CLIENT_ERROR', message: error.message };
  }
  return { code: 'UNKNOWN', message: 'Đã xảy ra lỗi ngoài ý muốn.' };
}
