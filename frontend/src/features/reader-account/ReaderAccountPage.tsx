import { useState } from 'react';
import { Link, useOutletContext } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  Bell,
  BookOpen,
  CalendarClock,
  CheckCircle2,
  ChevronRight,
  CreditCard,
  Mail,
  Pencil,
  Phone,
  QrCode,
  RefreshCw,
  ShieldAlert,
  UserRound,
  Wallet,
} from 'lucide-react';
import { QRCodeSVG } from 'qrcode.react';
import { toast } from 'sonner';
import { borrowingApi } from '@/api/borrowing.api';
import { catalogApi } from '@/api/catalog.api';
import { fineApi } from '@/api/fine.api';
import { identityApi } from '@/api/identity.api';
import { Badge } from '@/components/ui/Badge';
import { BarcodeDisplay } from '@/components/ui/BarcodeDisplay';
import { BookCover } from '@/components/ui/BookCover';
import { Modal } from '@/components/ui/Modal';
import { EmptyState, ErrorAlert, LoadingRows } from '@/components/ui/States';
import { useAuth } from '@/features/auth/AuthContext';
import { extractApiError } from '@/lib/error-mapper';
import { calculateLoanProgress, cn, formatDate, formatVnd, getInitials } from '@/lib/formatters';
import { queryKeys } from '@/lib/query-keys';
import type { LoanResponse } from '@/types/borrowing';
import { EditProfileModal } from './EditProfileModal';

interface ReaderOutletCtx {
  openNotifications: () => void;
  unreadCount: number;
}

function ActiveLoanCard({
  loan,
  onRenew,
  renewing,
}: {
  loan: LoanResponse;
  onRenew: (loanId: number) => void;
  renewing: boolean;
}) {
  // Enrich bìa sách & tác giả từ S2 (cache dài hạn qua TanStack Query)
  const bookQuery = useQuery({
    queryKey: queryKeys.bookDetail(loan.bookId),
    queryFn: () => catalogApi.getBookById(loan.bookId),
    staleTime: 10 * 60_000,
    retry: false,
  });

  const progress = calculateLoanProgress(loan.loanDate, loan.dueDate);
  const isOverdue = loan.effectiveState === 'OVERDUE';
  const isGrace = loan.effectiveState === 'GRACE';
  const isDueSoon = !isOverdue && !isGrace && progress.remainingDays <= 3;

  const badgeText = isOverdue
    ? `Quá hạn ${loan.daysLate} ngày`
    : isGrace
      ? `Ân hạn (trễ ${loan.daysLate} ngày)`
      : progress.remainingDays === 0
        ? 'Hạn trả hôm nay'
        : `Còn ${progress.remainingDays} ngày`;

  const badgeVariant = isOverdue ? 'rose' : isGrace || isDueSoon ? 'amber' : 'emerald';

  const disabledReason = !loan.canRenew
    ? isOverdue || isGrace
      ? 'Sách đã quá hạn không thể gia hạn online'
      : loan.renewalCount >= loan.maxRenewals
        ? `Đã đạt tối đa ${loan.maxRenewals} lần gia hạn`
        : 'Không đủ điều kiện gia hạn (kiểm tra trạng thái thẻ hoặc tiền phạt)'
    : undefined;

  return (
    <div className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-sm">
      <div className="flex items-start gap-3.5">
        <BookCover
          title={loan.bookTitle}
          author={bookQuery.data?.authorName}
          coverImageUrl={bookQuery.data?.coverImageUrl}
          size="md"
        />
        <div className="min-w-0 flex-1">
          <div className="flex items-start justify-between gap-2">
            <h3 className="text-base font-bold leading-snug text-slate-900">{loan.bookTitle}</h3>
            <Badge variant={badgeVariant}>{badgeText}</Badge>
          </div>
          <p className="mt-0.5 text-xs text-slate-500">
            {bookQuery.data?.authorName ? `Tác giả: ${bookQuery.data.authorName} · ` : ''}
            Mã bản sao: <span className="font-mono font-semibold text-slate-700">{loan.copyBarcode}</span>
          </p>
          <div className="mt-2 space-y-0.5 text-xs text-slate-600 tabular-nums">
            <p>
              Ngày mượn: <strong className="text-slate-800">{formatDate(loan.loanDate)}</strong>
            </p>
            <p>
              Hạn trả:{' '}
              <strong
                className={cn(
                  isOverdue ? 'text-rose-700' : isGrace || isDueSoon ? 'text-amber-700' : 'text-slate-800',
                )}
              >
                {formatDate(loan.dueDate)}
              </strong>
            </p>
          </div>
        </div>
      </div>

      {/* Thanh tiến độ thời gian mượn khớp Ảnh 2 */}
      <div className="mt-3.5">
        <div className="mb-1 flex items-center justify-between text-xs">
          <span className="text-slate-500 tabular-nums">
            Thời gian mượn: {Math.min(progress.elapsedDays, progress.totalDays)}/{progress.totalDays}{' '}
            ngày
          </span>
          <span
            className={cn(
              'font-semibold',
              isOverdue
                ? 'text-rose-600'
                : isGrace || isDueSoon
                  ? 'text-amber-600'
                  : 'text-emerald-600',
            )}
          >
            {isOverdue
              ? `Ước tính phạt: ${formatVnd(loan.estimatedFineAmount)}`
              : isGrace
                ? 'Đang trong 3 ngày ân hạn (0đ)'
                : isDueSoon
                  ? 'Sắp đến hạn'
                  : 'Trong hạn mượn'}
          </span>
        </div>
        <div className="h-2 w-full overflow-hidden rounded-full bg-slate-100">
          <div
            className={cn(
              'h-full rounded-full transition-all',
              isOverdue
                ? 'bg-rose-500'
                : isGrace || isDueSoon
                  ? 'bg-amber-500'
                  : 'bg-emerald-500',
            )}
            style={{ width: `${progress.percent}%` }}
          />
        </div>
      </div>

      {/* Hàng chân thẻ: Số lần gia hạn + Nút gia hạn online */}
      <div className="mt-3.5 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-3">
        <span className="text-xs font-medium text-slate-500 tabular-nums">
          Đã gia hạn: <strong className="text-slate-800">{loan.renewalCount}/{loan.maxRenewals}</strong> lần
        </span>
        <button
          type="button"
          disabled={!loan.canRenew || renewing}
          title={disabledReason}
          onClick={() => onRenew(loan.id)}
          className={cn(
            'inline-flex items-center gap-1.5 rounded-xl px-3.5 py-2 text-xs font-bold transition',
            loan.canRenew
              ? 'border border-emerald-200 bg-emerald-50 text-emerald-700 hover:bg-emerald-600 hover:text-white'
              : 'cursor-not-allowed border border-slate-200 bg-slate-100 text-slate-400',
          )}
        >
          <RefreshCw className={cn('h-3.5 w-3.5', renewing && 'animate-spin')} />
          {renewing ? 'Đang gia hạn...' : 'Gia hạn online (+14 ngày)'}
        </button>
      </div>
      {disabledReason && (
        <p className="mt-1.5 text-right text-[11px] text-slate-400">{disabledReason}</p>
      )}
    </div>
  );
}

export function ReaderAccountPage() {
  const { session } = useAuth();
  const outletCtx = useOutletContext<ReaderOutletCtx | undefined>();
  const queryClient = useQueryClient();
  const [cardModalOpen, setCardModalOpen] = useState(false);
  const [editProfileOpen, setEditProfileOpen] = useState(false);
  const [renewingId, setRenewingId] = useState<number | null>(null);

  const patronId = session?.userId ?? 0;

  const profileQuery = useQuery({
    queryKey: queryKeys.patronsMe,
    queryFn: () => identityApi.getMyProfile(),
    enabled: Boolean(patronId),
  });

  const loanSummaryQuery = useQuery({
    queryKey: queryKeys.patronLoanSummary(patronId),
    queryFn: () => borrowingApi.getPatronLoanSummary(patronId),
    enabled: Boolean(patronId),
  });

  const unpaidSummaryQuery = useQuery({
    queryKey: queryKeys.patronUnpaidSummary(patronId),
    queryFn: () => fineApi.getPatronUnpaidSummary(patronId),
    enabled: Boolean(patronId),
  });

  const activeLoansQuery = useQuery({
    queryKey: queryKeys.patronLoans(patronId, 'ACTIVE', 0),
    queryFn: () => borrowingApi.getPatronLoans(patronId, { status: 'ACTIVE', page: 0, size: 20 }),
    enabled: Boolean(patronId),
  });

  const renewMutation = useMutation({
    mutationFn: (loanId: number) => borrowingApi.renewLoan(loanId),
    onMutate: (loanId) => setRenewingId(loanId),
    onSuccess: (updated) => {
      toast.success(`Gia hạn thành công "${updated.bookTitle}" đến ${formatDate(updated.dueDate)}!`);
      void queryClient.invalidateQueries({ queryKey: queryKeys.patronLoans(patronId, 'ACTIVE', 0) });
      void queryClient.invalidateQueries({ queryKey: queryKeys.patronLoanSummary(patronId) });
      void queryClient.invalidateQueries({ queryKey: queryKeys.notificationInbox(patronId, 0) });
    },
    onError: (err) => toast.error(extractApiError(err).message),
    onSettled: () => setRenewingId(null),
  });

  const profile = profileQuery.data;
  const loanSummary = loanSummaryQuery.data;
  const unpaidSummary = unpaidSummaryQuery.data;
  const activeLoans = activeLoansQuery.data?.items ?? [];

  const cardStatusMeta =
    profile?.cardStatus === 'ACTIVE'
      ? { label: 'Thẻ đang hoạt động', dot: 'bg-emerald-400', pill: 'bg-emerald-500/20 text-emerald-200 ring-emerald-400/40' }
      : profile?.cardStatus === 'LOCKED'
        ? { label: 'Thẻ đang bị khóa', dot: 'bg-rose-400', pill: 'bg-rose-500/25 text-rose-100 ring-rose-400/50' }
        : profile?.cardStatus === 'EXPIRED'
          ? { label: 'Thẻ đã hết hạn', dot: 'bg-amber-400', pill: 'bg-amber-500/25 text-amber-100 ring-amber-400/50' }
          : { label: 'Chưa cấp thẻ', dot: 'bg-slate-400', pill: 'bg-white/15 text-slate-200 ring-white/25' };

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      {/* Header giống Ảnh 2 */}
      <div className="flex items-start justify-between gap-3">
        <div>
          <h1 className="text-2xl font-extrabold tracking-tight text-slate-900">
            Tài khoản bạn đọc
          </h1>
          <p className="mt-0.5 text-xs font-medium text-slate-500">
            Pandora Library System · Cơ sở Trung tâm
          </p>
        </div>
        {outletCtx && (
          <button
            type="button"
            onClick={outletCtx.openNotifications}
            className="relative flex h-10 w-10 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-700 shadow-sm transition hover:bg-slate-50 md:hidden"
            aria-label="Hộp thư thông báo"
          >
            <Bell className="h-4 w-4" />
            {outletCtx.unreadCount > 0 && (
              <span className="absolute top-1.5 right-1.5 h-2.5 w-2.5 rounded-full bg-rose-500 ring-2 ring-white" />
            )}
          </button>
        )}
      </div>

      {profileQuery.isError && (
        <ErrorAlert error={profileQuery.error} onRetry={() => void profileQuery.refetch()} />
      )}

      {/* Thẻ Bạn Đọc Điện Tử — Dark Navy Gradient giống Ảnh 2 */}
      <section className="overflow-hidden rounded-3xl bg-gradient-to-br from-[#1e3a8a] via-[#172554] to-[#0f172a] p-5 text-white shadow-xl shadow-blue-950/20">
        <div className="flex items-start justify-between">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-white/15 ring-1 ring-white/20">
              <BookOpen className="h-5 w-5 text-blue-200" />
            </div>
            <div>
              <p className="text-[10px] font-bold tracking-widest text-blue-200 uppercase">
                Thẻ bạn đọc điện tử
              </p>
              <p className="text-base font-extrabold">Pandora Library</p>
            </div>
          </div>
          <CreditCard className="h-6 w-6 text-blue-300/60" />
        </div>

        <div className="mt-5 flex items-center gap-4">
          <div className="relative flex h-14 w-14 shrink-0 items-center justify-center rounded-full bg-white/15 text-lg font-extrabold text-white ring-2 ring-white/25">
            {getInitials(profile?.fullName ?? session?.fullName)}
            <span
              className={cn(
                'absolute right-0 bottom-0 h-3.5 w-3.5 rounded-full ring-2 ring-blue-950',
                cardStatusMeta.dot,
              )}
            />
          </div>
          <div className="min-w-0">
            <p className="text-[10px] font-semibold tracking-wider text-blue-200/80 uppercase">
              Họ và tên bạn đọc
            </p>
            <p className="truncate text-xl font-extrabold">
              {profile?.fullName ?? session?.fullName}
            </p>
            <div className="mt-1 flex flex-wrap items-center gap-2">
              <span className="text-xs font-medium text-blue-200 tabular-nums">
                ID: {profile?.patronId ?? session?.userId}
              </span>
              <span
                className={cn(
                  'rounded-full px-2.5 py-0.5 text-[11px] font-semibold ring-1',
                  cardStatusMeta.pill,
                )}
              >
                {cardStatusMeta.label}
              </span>
            </div>
          </div>
        </div>

        <div className="mt-5 flex flex-wrap items-center justify-between gap-2 border-t border-white/15 pt-3.5">
          <div>
            <p className="font-mono text-sm font-bold tracking-wider text-blue-100">
              {profile?.cardNumber || 'CHƯA CẤP MÃ THẺ'}
            </p>
            {profile?.expiryDate && (
              <p className="text-[11px] text-blue-200/75 tabular-nums">
                Hiệu lực đến: {formatDate(profile.expiryDate)}
              </p>
            )}
          </div>
          {profile?.cardNumber ? (
            <button
              type="button"
              onClick={() => setCardModalOpen(true)}
              className="inline-flex items-center gap-1 rounded-xl bg-emerald-500/20 px-3 py-1.5 text-xs font-bold text-emerald-300 ring-1 ring-emerald-400/35 transition hover:bg-emerald-500/30"
            >
              <QrCode className="h-3.5 w-3.5" />
              Mở mã quét mượn trả
              <ChevronRight className="h-3.5 w-3.5" />
            </button>
          ) : (
            <span className="text-xs text-amber-300">Liên hệ quầy thủ thư để cấp thẻ</span>
          )}
        </div>
      </section>

      {/* Thông tin cá nhân & Liên hệ */}
      <section className="rounded-2xl border border-slate-200/80 bg-white p-4 shadow-sm sm:p-5">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 pb-3">
          <div>
            <h2 className="text-sm font-extrabold text-slate-900">Thông tin tài khoản</h2>
            <p className="text-xs text-slate-500">
              Email này được dùng để nhận xác nhận mượn sách, gia hạn, nhắc hạn và biên lai phạt
            </p>
          </div>
          <button
            type="button"
            disabled={!profile}
            onClick={() => setEditProfileOpen(true)}
            className="inline-flex items-center gap-1.5 rounded-xl border border-blue-200 bg-blue-50 px-3.5 py-2 text-xs font-bold text-blue-700 transition hover:bg-blue-700 hover:text-white disabled:cursor-not-allowed disabled:opacity-50"
          >
            <Pencil className="h-3.5 w-3.5" />
            Chỉnh sửa thông tin
          </button>
        </div>

        <dl className="mt-3.5 grid gap-3 sm:grid-cols-3">
          <div className="flex items-start gap-2.5 rounded-xl bg-slate-50/80 p-3">
            <UserRound className="mt-0.5 h-4 w-4 shrink-0 text-blue-600" />
            <div className="min-w-0">
              <dt className="text-[11px] font-semibold text-slate-400">Tên đăng nhập</dt>
              <dd className="mt-0.5 truncate font-mono text-xs font-bold text-slate-800">
                {profile?.username ?? session?.username ?? '—'}
              </dd>
            </div>
          </div>

          <div className="flex items-start gap-2.5 rounded-xl bg-slate-50/80 p-3">
            <Mail className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
            <div className="min-w-0">
              <dt className="text-[11px] font-semibold text-slate-400">Email nhận thông báo</dt>
              <dd className="mt-0.5 truncate text-xs font-bold text-slate-800">
                {profile?.email ?? session?.email ?? '—'}
              </dd>
            </div>
          </div>

          <div className="flex items-start gap-2.5 rounded-xl bg-slate-50/80 p-3">
            <Phone className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
            <div className="min-w-0">
              <dt className="text-[11px] font-semibold text-slate-400">Số điện thoại</dt>
              <dd className="mt-0.5 truncate text-xs font-bold text-slate-800 tabular-nums">
                {profile?.phone || <span className="font-normal text-slate-400 italic">Chưa cập nhật</span>}
              </dd>
            </div>
          </div>
        </dl>
      </section>

      {/* Cảnh báo nếu thẻ đang bị khóa */}
      {profile?.cardStatus === 'LOCKED' && (
        <div className="flex items-start gap-3 rounded-2xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-900">
          <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0 text-rose-600" />
          <div>
            <p className="font-bold">Thẻ thư viện của bạn hiện đang bị khóa ({profile.lockReason || 'OVERDUE_FINE'})</p>
            <p className="mt-0.5 text-xs text-rose-700">
              Vui lòng mang sách quá hạn đến Quầy Lưu Hành để quét trả (Check-in), sau đó hoàn tất
              thanh toán tiền phạt tại quầy thu ngân để hệ thống tự động mở khóa thẻ.
            </p>
          </div>
        </div>
      )}

      {/* 3 Thẻ KPI giống Ảnh 2 */}
      <section className="grid grid-cols-3 gap-3">
        <div className="rounded-2xl border border-slate-200/80 bg-white p-3.5 shadow-sm">
          <div className="flex items-center justify-between text-xs font-semibold text-slate-500">
            <span>Đang mượn</span>
            <BookOpen className="h-4 w-4 text-blue-600" />
          </div>
          <p className="mt-2 text-2xl font-extrabold text-slate-900 tabular-nums">
            {loanSummary?.activeLoansCount ?? activeLoans.length}{' '}
            <span className="text-xs font-semibold text-slate-500">cuốn</span>
          </p>
          <p className="mt-1 text-[11px] text-slate-500 tabular-nums">
            Hạn ngạch: {loanSummary?.maxActiveLoans ?? 5} cuốn
          </p>
        </div>

        <div className="rounded-2xl border border-slate-200/80 bg-white p-3.5 shadow-sm">
          <div className="flex items-center justify-between text-xs font-semibold text-slate-500">
            <span>Hạn trả gần nhất</span>
            <CalendarClock className="h-4 w-4 text-amber-500" />
          </div>
          {loanSummary?.nearestDueDate ? (
            <>
              <p
                className={cn(
                  'mt-2 text-2xl font-extrabold tabular-nums',
                  (loanSummary.daysUntilNearestDue ?? 0) < 0
                    ? 'text-rose-600'
                    : (loanSummary.daysUntilNearestDue ?? 99) <= 3
                      ? 'text-amber-600'
                      : 'text-slate-900',
                )}
              >
                {(loanSummary.daysUntilNearestDue ?? 0) < 0
                  ? `Trễ ${Math.abs(loanSummary.daysUntilNearestDue ?? 0)}`
                  : loanSummary.daysUntilNearestDue}{' '}
                <span className="text-xs font-semibold text-slate-500">ngày</span>
              </p>
              <p className="mt-1 text-[11px] font-medium text-amber-700 tabular-nums">
                Hạn: {formatDate(loanSummary.nearestDueDate)}
              </p>
            </>
          ) : (
            <>
              <p className="mt-2 text-xl font-extrabold text-slate-400">—</p>
              <p className="mt-1 text-[11px] text-slate-400">Không có hạn trả</p>
            </>
          )}
        </div>

        <div className="rounded-2xl border border-slate-200/80 bg-white p-3.5 shadow-sm">
          <div className="flex items-center justify-between text-xs font-semibold text-slate-500">
            <span>Phạt tồn đọng</span>
            {(unpaidSummary?.totalUnpaidAmount ?? 0) > 0 ? (
              <AlertTriangle className="h-4 w-4 text-rose-500" />
            ) : (
              <CheckCircle2 className="h-4 w-4 text-emerald-500" />
            )}
          </div>
          <p
            className={cn(
              'mt-2 text-xl font-extrabold tabular-nums sm:text-2xl',
              (unpaidSummary?.totalUnpaidAmount ?? 0) > 0 ? 'text-rose-600' : 'text-slate-900',
            )}
          >
            {formatVnd(unpaidSummary?.totalUnpaidAmount ?? 0)}
          </p>
          <p
            className={cn(
              'mt-1 text-[11px] font-semibold',
              (unpaidSummary?.totalUnpaidAmount ?? 0) > 0 ? 'text-rose-600' : 'text-emerald-600',
            )}
          >
            {(unpaidSummary?.unpaidCount ?? 0) > 0
              ? `${unpaidSummary?.unpaidCount} khoản chưa nộp`
              : 'Không nợ phí'}
          </p>
        </div>
      </section>

      {/* Sách đang mượn & gia hạn giống Ảnh 2 */}
      <section className="space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="flex items-center gap-2 text-xs font-extrabold tracking-wider text-slate-600 uppercase">
            Sách đang mượn & Gia hạn
            <span className="rounded-full bg-slate-200 px-2 py-0.5 text-[11px] font-bold text-slate-700 tabular-nums">
              {activeLoans.length}
            </span>
          </h2>
          <Link
            to="/reader/history"
            className="text-xs font-bold text-emerald-700 hover:underline"
          >
            Lịch sử trả & Phạt →
          </Link>
        </div>

        {activeLoansQuery.isLoading ? (
          <div className="rounded-2xl bg-white shadow-sm ring-1 ring-slate-200/80">
            <LoadingRows rows={2} />
          </div>
        ) : activeLoansQuery.isError ? (
          <ErrorAlert error={activeLoansQuery.error} onRetry={() => void activeLoansQuery.refetch()} />
        ) : activeLoans.length === 0 ? (
          <EmptyState
            icon={<Wallet className="h-6 w-6" />}
            title="Bạn hiện không mượn cuốn sách nào"
            description="Khám phá Kho Sách để tìm đầu sách yêu thích và mượn tại Quầy Lưu Hành."
            action={
              <Link
                to="/"
                className="rounded-xl bg-blue-700 px-4 py-2 text-xs font-bold text-white hover:bg-blue-800"
              >
                Khám phá Kho Sách
              </Link>
            }
          />
        ) : (
          <div className="space-y-3">
            {activeLoans.map((loan) => (
              <ActiveLoanCard
                key={loan.id}
                loan={loan}
                onRenew={(id) => renewMutation.mutate(id)}
                renewing={renewingId === loan.id}
              />
            ))}
          </div>
        )}
      </section>

      {/* Modal Chỉnh sửa thông tin cá nhân */}
      <EditProfileModal
        open={editProfileOpen}
        onClose={() => setEditProfileOpen(false)}
        profile={profile}
      />

      {/* Modal Mã Quét Mượn Trả (Code128 Barcode + QR) */}
      <Modal
        open={cardModalOpen}
        onClose={() => setCardModalOpen(false)}
        title="Mã quét Thẻ Bạn Đọc Điện Tử"
        subtitle="Xuất trình mã vạch hoặc mã QR này cho thủ thư tại Quầy Lưu Hành"
        size="sm"
      >
        {profile?.cardNumber && (
          <div className="flex flex-col items-center space-y-5 text-center">
            <div className="rounded-2xl border border-slate-200 bg-white p-4 shadow-inner">
              <QRCodeSVG value={profile.cardNumber} size={172} level="M" />
            </div>
            <div className="w-full overflow-x-auto rounded-2xl border border-slate-200 bg-white p-3">
              <BarcodeDisplay value={profile.cardNumber} height={52} width={1.8} className="mx-auto" />
            </div>
            <div className="w-full rounded-xl bg-slate-50 px-4 py-3 text-xs text-slate-600">
              <p className="font-bold text-slate-900">{profile.fullName}</p>
              <p className="mt-0.5 font-mono text-slate-600">{profile.cardNumber}</p>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}
