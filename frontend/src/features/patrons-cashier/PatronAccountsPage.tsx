import { useEffect, useMemo, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  ArrowRight,
  Banknote,
  CalendarPlus,
  CheckCircle2,
  CreditCard,
  Download,
  HandCoins,
  Lock,
  Printer,
  QrCode,
  RefreshCw,
  Scale,
  Search,
  ShieldCheck,
  Unlock,
  UserPlus,
} from 'lucide-react';
import { QRCodeSVG } from 'qrcode.react';
import { toast } from 'sonner';
import { fineApi } from '@/api/fine.api';
import { identityApi } from '@/api/identity.api';
import { Badge } from '@/components/ui/Badge';
import { Modal } from '@/components/ui/Modal';
import { Pagination } from '@/components/ui/Pagination';
import { EmptyState, ErrorAlert, LoadingRows } from '@/components/ui/States';
import { extractApiError } from '@/lib/error-mapper';
import { cn, exportCsvFile, formatDate, formatVnd, getInitials } from '@/lib/formatters';
import { queryKeys } from '@/lib/query-keys';
import type { FineResponse, PaymentMethod } from '@/types/fine';
import type { CardStatus, PatronSummaryResponse } from '@/types/identity';
import { RegisterPatronModal } from './RegisterPatronModal';

export function PatronAccountsPage() {
  const [searchParams] = useSearchParams();
  const queryClient = useQueryClient();

  const [searchInput, setSearchInput] = useState('');
  const [debouncedKeyword, setDebouncedKeyword] = useState('');
  const [statusFilter, setStatusFilter] = useState<CardStatus | ''>('');
  const [page, setPage] = useState(0);
  const [size] = useState(10);

  const [focusedPatronId, setFocusedPatronId] = useState<number | null>(() => {
    const param = searchParams.get('focusPatronId');
    return param ? Number(param) : null;
  });

  const [registerModalOpen, setRegisterModalOpen] = useState(false);

  // Trạng thái Quầy Thu Ngân (Cashier Desk)
  const [paymentMethod, setPaymentMethod] = useState<PaymentMethod>('CASH');
  const [cashTendered, setCashTendered] = useState('');
  const [vietQrRef, setVietQrRef] = useState('');
  const [printAfterPay, setPrintAfterPay] = useState(false);
  const [payingAll, setPayingAll] = useState(false);

  // Modal Miễn phạt (Waive)
  const [waiveTarget, setWaiveTarget] = useState<FineResponse | null>(null);
  const [waiveReason, setWaiveReason] = useState('');

  // Modal Gia hạn thẻ (H5)
  const [renewCardModalOpen, setRenewCardModalOpen] = useState(false);
  const [renewMonths, setRenewMonths] = useState(12);

  useEffect(() => {
    const t = window.setTimeout(() => {
      setDebouncedKeyword(searchInput.trim());
      setPage(0);
    }, 300);
    return () => window.clearTimeout(t);
  }, [searchInput]);

  useEffect(() => {
    const param = searchParams.get('focusPatronId');
    if (param) setFocusedPatronId(Number(param));
  }, [searchParams]);

  const statsQuery = useQuery({
    queryKey: queryKeys.patronsStats,
    queryFn: () => identityApi.getPatronStats(),
  });

  const fineStatsQuery = useQuery({
    queryKey: queryKeys.fineDashboardStats,
    queryFn: () => fineApi.getDashboardStats(),
  });

  const patronsParams = { status: statusFilter, keyword: debouncedKeyword, page, size };
  const patronsQuery = useQuery({
    queryKey: queryKeys.patronsList(patronsParams),
    queryFn: () => identityApi.getPatrons(patronsParams),
  });

  const patrons = patronsQuery.data?.items ?? [];
  const patronIds = useMemo(() => patrons.map((p) => p.patronId), [patrons]);

  // Batch API S4 chống N+1 query cho cột Fine Balance!
  const batchFinesQuery = useQuery({
    queryKey: queryKeys.batchPatronFines(patronIds),
    queryFn: () => fineApi.getBatchPatronSummaries(patronIds),
    enabled: patronIds.length > 0,
  });

  // Tự chọn bạn đọc đầu tiên đang bị khóa hoặc có nợ phạt nếu chưa chọn ai
  useEffect(() => {
    if (focusedPatronId || patrons.length === 0) return;
    const locked = patrons.find((p) => p.cardStatus === 'LOCKED');
    setFocusedPatronId((locked ?? patrons[0]).patronId);
  }, [focusedPatronId, patrons]);

  const focusedPatronQuery = useQuery({
    queryKey: queryKeys.patronDetail(focusedPatronId ?? 0),
    queryFn: () => identityApi.getPatronById(focusedPatronId!),
    enabled: Boolean(focusedPatronId),
  });

  const focusedPatron: PatronSummaryResponse | undefined =
    focusedPatronQuery.data ?? patrons.find((p) => p.patronId === focusedPatronId);

  const unpaidFinesQuery = useQuery({
    queryKey: queryKeys.patronFines(focusedPatronId ?? 0, 'UNPAID'),
    queryFn: () => fineApi.getPatronFines(focusedPatronId!, 'UNPAID'),
    enabled: Boolean(focusedPatronId),
  });

  function refreshAll() {
    void queryClient.invalidateQueries({ queryKey: ['patrons'] });
    void queryClient.invalidateQueries({ queryKey: ['fines'] });
    void queryClient.invalidateQueries({ queryKey: ['cards'] });
  }

  const issueCardMutation = useMutation({
    mutationFn: (userId: number) => identityApi.issueCard({ userId, validityMonths: 12 }),
    onSuccess: (card) => {
      toast.success(`Đã cấp thẻ ${card.cardNumber} cho ${card.fullName}!`);
      refreshAll();
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  const toggleCardStatusMutation = useMutation({
    mutationFn: (vars: { cardNumber: string; next: CardStatus; reason?: string | null }) =>
      identityApi.updateCardStatus(vars.cardNumber, {
        status: vars.next,
        lockReason: vars.reason ?? null,
      }),
    onSuccess: (card) => {
      toast.success(
        card.status === 'ACTIVE'
          ? `Đã mở khóa thẻ ${card.cardNumber}`
          : card.lockReason
            ? `Cập nhật thẻ ${card.cardNumber}: vẫn khóa (${card.lockReason})`
            : `Đã khóa thẻ ${card.cardNumber}`,
      );
      refreshAll();
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  const renewCardMutation = useMutation({
    mutationFn: (vars: { cardNumber: string; validityMonths: number }) =>
      identityApi.renewCard(vars.cardNumber, { validityMonths: vars.validityMonths }),
    onSuccess: (card) => {
      toast.success(
        `Đã gia hạn thẻ ${card.cardNumber} đến ${formatDate(card.expiryDate)} (${card.status})!`,
      );
      setRenewCardModalOpen(false);
      refreshAll();
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  const waiveMutation = useMutation({
    mutationFn: () =>
      fineApi.waiveFine(waiveTarget!.id, {
        reason: waiveReason.trim(),
      }),
    onSuccess: (res) => {
      toast.success(
        res.cardUnlocked
          ? 'Đã miễn phạt và tự động mở khóa thẻ bạn đọc!'
          : 'Đã miễn khoản phạt thành công.',
      );
      setWaiveTarget(null);
      setWaiveReason('');
      refreshAll();
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  const unpaidFines = unpaidFinesQuery.data ?? [];
  const payableFines = unpaidFines.filter((f) => Boolean(f.returnedDate));
  const unreturnedFines = unpaidFines.filter((f) => !f.returnedDate);

  const totalUnpaid = unpaidFines.reduce((sum, f) => sum + f.amount, 0);
  const totalPayableNow = payableFines.reduce((sum, f) => sum + f.amount, 0);

  const tenderedNum = Number(cashTendered.replace(/[^\d]/g, '')) || 0;
  const changeDue = paymentMethod === 'CASH' ? Math.max(0, tenderedNum - totalPayableNow) : 0;

  async function handleConfirmPayment() {
    if (payableFines.length === 0) {
      toast.error('Chưa có khoản phạt nào đủ điều kiện thu (sách quá hạn cần được Check-in trước).');
      return;
    }
    if (paymentMethod === 'CASH' && tenderedNum > 0 && tenderedNum < totalPayableNow) {
      toast.error('Số tiền khách đưa nhỏ hơn tổng tiền phạt cần thanh toán.');
      return;
    }

    setPayingAll(true);
    try {
      const res = await fineApi.payBatchFines({
        fineIds: payableFines.map((f) => f.id),
        paymentMethod,
        referenceCode: paymentMethod === 'VIETQR' ? vietQrRef.trim() || undefined : undefined,
      });
      toast.success(
        res.cardUnlocked
          ? `Đã thu ${res.paidCount} khoản phạt (${formatVnd(res.totalAmountPaid)} · Mã ${res.referenceCode}) và TỰ ĐỘNG MỞ KHÓA THẺ!`
          : `Đã thu thành công ${res.paidCount} khoản phạt (${formatVnd(res.totalAmountPaid)} · Mã ${res.referenceCode}).`,
      );
      setCashTendered('');
      setVietQrRef('');
      refreshAll();
      if (printAfterPay) {
        window.setTimeout(() => window.print(), 300);
      }
    } catch (err) {
      toast.error(extractApiError(err).message);
      refreshAll();
    } finally {
      setPayingAll(false);
    }
  }

  function handleExportCsv() {
    if (patrons.length === 0) {
      toast.info('Không có dữ liệu bạn đọc để xuất.');
      return;
    }
    const fineMap = batchFinesQuery.data?.summaries ?? {};
    exportCsvFile(
      'pandora-patrons-roster.csv',
      ['Patron ID', 'Họ và tên', 'Username', 'Email', 'Mã thẻ', 'Trạng thái thẻ', 'Hạn thẻ', 'Nợ phạt (VNĐ)'],
      patrons.map((p) => [
        p.patronId,
        p.fullName,
        p.username,
        p.email,
        p.cardNumber || 'Chưa cấp thẻ',
        p.cardStatus || 'NO_CARD',
        p.expiryDate || '',
        fineMap[String(p.patronId)] ?? 0,
      ]),
    );
    toast.success(`Đã xuất ${patrons.length} hồ sơ bạn đọc ra CSV.`);
  }

  const stats = statsQuery.data;
  const fineMap = batchFinesQuery.data?.summaries ?? {};

  return (
    <div className="space-y-5">
      {/* Header giống Ảnh 4 */}
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-[11px] font-bold tracking-wider text-blue-700 uppercase">
            Pandora Circulation Core / Bạn đọc & Thu Ngân
          </p>
          <h1 className="text-2xl font-extrabold tracking-tight text-slate-900">
            Quản lý Hồ sơ Bạn đọc & Thu Tiền Phạt
          </h1>
          <p className="mt-0.5 text-sm text-slate-500">
            Quản lý tài khoản bạn đọc, cấp thẻ thư viện, đối soát vi phạm quá hạn và thu phạt tự động mở khóa thẻ.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={handleExportCsv}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3.5 py-2.5 text-xs font-bold text-slate-700 shadow-2xs transition hover:bg-slate-50"
          >
            <Download className="h-3.5 w-3.5" />
            Xuất danh sách
          </button>
          <button
            type="button"
            onClick={() => setRegisterModalOpen(true)}
            className="inline-flex items-center gap-1.5 rounded-xl bg-blue-700 px-4 py-2.5 text-xs font-bold text-white shadow-sm transition hover:bg-blue-800"
          >
            <UserPlus className="h-4 w-4" />
            Đăng ký bạn đọc mới
          </button>
        </div>
      </div>

      {/* Thanh tìm kiếm & tab trạng thái khớp Ảnh 4 */}
      <div className="flex flex-wrap items-center gap-3 rounded-2xl border border-slate-200/80 bg-white p-3.5 shadow-sm">
        <div className="relative min-w-[240px] flex-1">
          <Search className="pointer-events-none absolute top-1/2 left-3.5 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
            placeholder="Tìm theo Họ tên, Mã thẻ (PDR-...), Username hoặc Email..."
            className="w-full rounded-xl border border-slate-200 bg-slate-50/70 py-2 pr-4 pl-10 text-sm focus:border-blue-600 focus:bg-white focus:outline-none"
          />
        </div>

        <div className="flex flex-wrap items-center gap-1.5">
          {[
            { value: '' as const, label: 'Tất cả', count: stats?.totalPatrons },
            { value: 'ACTIVE' as const, label: 'Hoạt động', count: stats?.activeCards },
            { value: 'LOCKED' as const, label: 'Bị khóa / Quá hạn', count: stats?.lockedCards },
            { value: 'EXPIRED' as const, label: 'Hết hạn', count: stats?.expiredCards },
          ].map((tab) => (
            <button
              key={tab.value || 'ALL'}
              type="button"
              onClick={() => {
                setStatusFilter(tab.value);
                setPage(0);
              }}
              className={cn(
                'rounded-xl px-3 py-2 text-xs font-bold transition tabular-nums',
                statusFilter === tab.value
                  ? 'bg-blue-700 text-white shadow-xs'
                  : tab.value === 'LOCKED'
                    ? 'bg-rose-50 text-rose-700 hover:bg-rose-100'
                    : 'bg-slate-100 text-slate-600 hover:bg-slate-200',
              )}
            >
              {tab.label} {tab.count !== undefined ? `(${tab.count})` : ''}
            </button>
          ))}

          <button
            type="button"
            onClick={refreshAll}
            title="Làm mới"
            className="rounded-xl border border-slate-200 p-2 text-slate-600 hover:bg-slate-50"
          >
            <RefreshCw className="h-4 w-4" />
          </button>
        </div>
      </div>

      {/* Bố cục chính 2 cột: Danh sách Bạn đọc (Trái) & Quầy Thu Ngân (Phải) */}
      <div className="grid gap-6 lg:grid-cols-12">
        {/* Cột trái: Bảng Patron Registry */}
        <section className="overflow-hidden rounded-2xl border border-slate-200/80 bg-white shadow-sm lg:col-span-7 xl:col-span-8">
          <div className="flex items-center justify-between border-b border-slate-100 px-5 py-3.5">
            <h2 className="text-sm font-extrabold text-slate-900">Danh sách bạn đọc</h2>
            <span className="inline-flex items-center gap-1.5 text-xs font-semibold text-emerald-700">
              <ShieldCheck className="h-4 w-4" />
              Đồng bộ S1 & S4 Batch API
            </span>
          </div>

          {patronsQuery.isLoading ? (
            <LoadingRows rows={5} />
          ) : patronsQuery.isError ? (
            <div className="p-4">
              <ErrorAlert error={patronsQuery.error} onRetry={() => void patronsQuery.refetch()} />
            </div>
          ) : patrons.length === 0 ? (
            <div className="p-4">
              <EmptyState title="Không tìm thấy bạn đọc phù hợp" />
            </div>
          ) : (
            <>
              <div className="overflow-x-auto">
                <table className="w-full min-w-[680px] text-left text-sm">
                  <thead>
                    <tr className="border-b border-slate-100 bg-slate-50/60 text-[11px] font-bold tracking-wider text-slate-400 uppercase">
                      <th className="px-4 py-3">Hồ sơ bạn đọc</th>
                      <th className="px-3 py-3">Mã thẻ</th>
                      <th className="px-3 py-3">Hạn thẻ</th>
                      <th className="px-3 py-3">Nợ phạt</th>
                      <th className="px-3 py-3">Trạng thái</th>
                      <th className="px-4 py-3 text-right">Thao tác</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {patrons.map((p) => {
                      const fineAmount = fineMap[String(p.patronId)] ?? 0;
                      const isSelected = p.patronId === focusedPatronId;
                      return (
                        <tr
                          key={p.patronId}
                          onClick={() => setFocusedPatronId(p.patronId)}
                          className={cn(
                            'cursor-pointer transition',
                            isSelected ? 'bg-blue-50/70' : 'hover:bg-slate-50/80',
                          )}
                        >
                          <td className="px-4 py-3.5">
                            <div className="flex items-center gap-3">
                              <div
                                className={cn(
                                  'flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-xs font-bold',
                                  p.cardStatus === 'LOCKED'
                                    ? 'bg-rose-100 text-rose-700'
                                    : 'bg-blue-100 text-blue-800',
                                )}
                              >
                                {getInitials(p.fullName)}
                              </div>
                              <div className="min-w-0">
                                <p className="truncate font-bold text-slate-900">{p.fullName}</p>
                                <p className="truncate text-xs text-slate-500">
                                  ID: {p.patronId} · {p.email}
                                </p>
                              </div>
                            </div>
                          </td>
                          <td className="px-3 py-3.5 font-mono text-xs font-semibold text-slate-700">
                            {p.cardNumber || <span className="text-slate-400 italic">Chưa cấp</span>}
                          </td>
                          <td className="px-3 py-3.5 text-xs text-slate-600 tabular-nums">
                            {formatDate(p.expiryDate)}
                          </td>
                          <td className="px-3 py-3.5 tabular-nums">
                            <span
                              className={cn(
                                'text-xs font-bold',
                                fineAmount > 0 ? 'text-rose-600' : 'text-slate-600',
                              )}
                            >
                              {formatVnd(fineAmount)}
                            </span>
                          </td>
                          <td className="px-3 py-3.5">
                            {p.cardStatus === 'ACTIVE' ? (
                              <Badge variant="emerald" dot>
                                Hoạt động
                              </Badge>
                            ) : p.cardStatus === 'LOCKED' ? (
                              <Badge variant="rose" dot>
                                Bị khóa
                              </Badge>
                            ) : p.cardStatus === 'EXPIRED' ? (
                              <Badge variant="amber" dot>
                                Hết hạn
                              </Badge>
                            ) : (
                              <Badge variant="slate">Chưa có thẻ</Badge>
                            )}
                          </td>
                          <td
                            className="px-4 py-3.5 text-right"
                            onClick={(e) => e.stopPropagation()}
                          >
                            {!p.cardNumber ? (
                              <button
                                type="button"
                                disabled={issueCardMutation.isPending}
                                onClick={() => issueCardMutation.mutate(p.patronId)}
                                className="inline-flex items-center gap-1 rounded-lg border border-blue-200 bg-blue-50 px-3 py-1.5 text-xs font-bold text-blue-700 hover:bg-blue-700 hover:text-white"
                              >
                                <CreditCard className="h-3.5 w-3.5" />
                                Cấp thẻ
                              </button>
                            ) : p.cardStatus === 'LOCKED' || fineAmount > 0 ? (
                              <button
                                type="button"
                                onClick={() => setFocusedPatronId(p.patronId)}
                                className="inline-flex items-center gap-1 rounded-lg bg-blue-700 px-3 py-1.5 text-xs font-bold text-white shadow-2xs hover:bg-blue-800"
                              >
                                <HandCoins className="h-3.5 w-3.5" />
                                Thu phạt
                              </button>
                            ) : (
                              <button
                                type="button"
                                onClick={() => setFocusedPatronId(p.patronId)}
                                className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                              >
                                Chi tiết
                              </button>
                            )}
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
              {patronsQuery.data && (
                <Pagination
                  page={patronsQuery.data.page}
                  totalPages={patronsQuery.data.totalPages}
                  totalElements={patronsQuery.data.totalElements}
                  size={patronsQuery.data.size}
                  onPageChange={setPage}
                />
              )}
            </>
          )}
        </section>

        {/* Cột phải: Circulation Cashier Desk giống Ảnh 4 */}
        <section className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm lg:col-span-5 xl:col-span-4">
          <div className="flex items-center justify-between border-b border-slate-100 pb-3">
            <h2 className="flex items-center gap-2 text-sm font-extrabold text-blue-900">
              <HandCoins className="h-4 w-4 text-blue-700" />
              Quầy Thu Ngân & Xử Lý Phạt
            </h2>
            {focusedPatron?.cardStatus && (
              <Badge
                variant={
                  focusedPatron.cardStatus === 'LOCKED'
                    ? 'rose'
                    : focusedPatron.cardStatus === 'ACTIVE'
                      ? 'emerald'
                      : 'amber'
                }
              >
                {focusedPatron.cardStatus === 'LOCKED'
                  ? 'Thẻ đang khóa'
                  : focusedPatron.cardStatus === 'ACTIVE'
                    ? 'Đang hoạt động'
                    : 'Hết hạn'}
              </Badge>
            )}
          </div>

          {!focusedPatron ? (
            <div className="py-10 text-center text-xs text-slate-500">
              Chọn một bạn đọc ở bảng bên trái để xem sổ phạt và thực hiện thu tiền.
            </div>
          ) : (
            <div className="mt-4 space-y-4">
              {/* Hồ sơ bạn đọc đang chọn */}
              <div className="flex items-center justify-between gap-3 rounded-2xl bg-slate-50 p-3.5">
                <div className="flex items-center gap-3">
                  <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl bg-blue-700 text-sm font-extrabold text-white">
                    {getInitials(focusedPatron.fullName)}
                  </div>
                  <div className="min-w-0">
                    <p className="truncate font-bold text-slate-900">{focusedPatron.fullName}</p>
                    <p className="font-mono text-xs text-slate-500">
                      {focusedPatron.cardNumber || 'Chưa có thẻ'} · ID: {focusedPatron.patronId}
                    </p>
                  </div>
                </div>

                {focusedPatron.cardNumber && (
                  <div className="flex items-center gap-1.5">
                    <button
                      type="button"
                      disabled={renewCardMutation.isPending}
                      title="Gia hạn thời hạn thẻ thư viện"
                      onClick={() => {
                        setRenewMonths(12);
                        setRenewCardModalOpen(true);
                      }}
                      className={cn(
                        'rounded-lg border p-2 transition',
                        focusedPatron.cardStatus === 'EXPIRED'
                          ? 'border-amber-300 bg-amber-50 text-amber-700 hover:bg-amber-100'
                          : 'border-slate-200 bg-white text-blue-700 hover:bg-blue-50',
                      )}
                    >
                      <CalendarPlus className="h-4 w-4" />
                    </button>
                    <button
                      type="button"
                      disabled={toggleCardStatusMutation.isPending}
                      title={
                        focusedPatron.cardStatus === 'LOCKED'
                          ? 'Mở khóa thủ công (không bỏ qua được khóa nợ phạt)'
                          : 'Khóa thẻ thủ công'
                      }
                      onClick={() =>
                        toggleCardStatusMutation.mutate({
                          cardNumber: focusedPatron.cardNumber!,
                          next: focusedPatron.cardStatus === 'LOCKED' ? 'ACTIVE' : 'LOCKED',
                          reason:
                            focusedPatron.cardStatus === 'LOCKED' ? null : 'MANUAL_LIBRARIAN_LOCK',
                        })
                      }
                      className="rounded-lg border border-slate-200 bg-white p-2 text-slate-600 transition hover:bg-slate-100"
                    >
                      {focusedPatron.cardStatus === 'LOCKED' ? (
                        <Unlock className="h-4 w-4 text-emerald-600" />
                      ) : (
                        <Lock className="h-4 w-4 text-rose-600" />
                      )}
                    </button>
                  </div>
                )}
              </div>

              {/* Danh sách các khoản phạt chưa thanh toán */}
              <div>
                <p className="mb-2 text-[11px] font-bold tracking-wider text-slate-400 uppercase">
                  Chi tiết các khoản phạt chưa nộp ({unpaidFines.length})
                </p>

                {unpaidFinesQuery.isLoading ? (
                  <LoadingRows rows={2} />
                ) : unpaidFines.length === 0 ? (
                  <div className="flex flex-col items-center rounded-2xl border border-emerald-200 bg-emerald-50/60 px-4 py-6 text-center">
                    <CheckCircle2 className="h-7 w-7 text-emerald-600" />
                    <p className="mt-2 text-sm font-bold text-emerald-900">Không có khoản phạt tồn đọng</p>
                    <p className="mt-0.5 text-xs text-emerald-700">
                      Bạn đọc hiện không nợ phí phạt nào trên hệ thống.
                    </p>
                  </div>
                ) : (
                  <div className="space-y-2.5">
                    {unpaidFines.map((fine) => {
                      const isReturned = Boolean(fine.returnedDate);
                      const isLostBook = fine.fineType === 'LOST_BOOK';
                      const replacementFee = fine.replacementFee ?? 0;
                      const overduePart = Math.max(0, fine.amount - replacementFee);
                      return (
                        <div
                          key={fine.id}
                          className={cn(
                            'rounded-2xl border p-3.5 text-xs',
                            isReturned
                              ? 'border-slate-200 bg-white'
                              : 'border-amber-300 bg-amber-50/60',
                          )}
                        >
                          <div className="flex items-start justify-between gap-2">
                            <div className="flex flex-wrap items-center gap-1.5">
                              <p className="font-bold text-slate-900">{fine.bookTitle}</p>
                              {isLostBook && <Badge variant="rose">Mất sách</Badge>}
                            </div>
                            <span className="shrink-0 text-sm font-extrabold text-rose-600 tabular-nums">
                              {formatVnd(fine.amount)}
                            </span>
                          </div>
                          <p className="mt-1 text-slate-500 tabular-nums">
                            Mã: <span className="font-mono font-semibold">{fine.copyBarcode}</span>
                            {isLostBook ? (
                              <>
                                {' '}· Đền sách <strong className="text-rose-700">{formatVnd(replacementFee)}</strong>
                                {overduePart > 0 && (
                                  <> + Trễ {fine.daysLate} ngày ({formatVnd(overduePart)})</>
                                )}
                              </>
                            ) : (
                              <>
                                {' '}· Trễ <strong className="text-rose-700">{fine.daysLate} ngày</strong> ×{' '}
                                {formatVnd(fine.dailyRate)}/ngày
                              </>
                            )}
                          </p>

                          {!isReturned ? (
                            <div className="mt-2.5 flex flex-wrap items-center justify-between gap-2 rounded-xl bg-amber-100/80 px-2.5 py-2 text-[11px] text-amber-950">
                              <span className="flex items-center gap-1 font-semibold">
                                <AlertTriangle className="h-3.5 w-3.5 shrink-0 text-amber-700" />
                                Chưa trả / chưa báo mất (xử lý tại Quầy Lưu Hành trước)
                              </span>
                              <Link
                                to={`/admin/circulation?checkinBarcode=${encodeURIComponent(fine.copyBarcode)}&cardNumber=${encodeURIComponent(fine.cardNumber)}`}
                                className="inline-flex items-center gap-1 rounded-lg bg-amber-700 px-2.5 py-1 font-bold text-white hover:bg-amber-800"
                              >
                                Xử lý ngay
                                <ArrowRight className="h-3 w-3" />
                              </Link>
                            </div>
                          ) : (
                            <div className="mt-2 flex items-center justify-between text-[11px]">
                              <span className="font-semibold text-emerald-700">
                                {isLostBook
                                  ? `Đã chốt báo mất: ${formatDate(fine.returnedDate)}`
                                  : `Đã chốt ngày trả: ${formatDate(fine.returnedDate)}`}
                              </span>
                              <button
                                type="button"
                                onClick={() => {
                                  setWaiveTarget(fine);
                                  setWaiveReason('');
                                }}
                                className="font-semibold text-indigo-700 hover:underline"
                              >
                                Miễn phạt (Waive)
                              </button>
                            </div>
                          )}
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>

              {/* Khối Thanh toán (chỉ bật khi có khoản phạt chưa nộp) */}
              {unpaidFines.length > 0 && (
                <div className="space-y-3.5 border-t border-slate-100 pt-4">
                  <div className="flex items-center justify-between rounded-2xl bg-blue-50 px-4 py-3">
                    <div>
                      <p className="text-xs font-bold text-blue-900">Tổng phải thu ngay:</p>
                      {unreturnedFines.length > 0 && (
                        <p className="text-[11px] text-amber-700">
                          Tổng nợ {formatVnd(totalUnpaid)} ({unreturnedFines.length} sách chưa Check-in)
                        </p>
                      )}
                    </div>
                    <span className="text-xl font-extrabold text-blue-700 tabular-nums">
                      {formatVnd(totalPayableNow)}
                    </span>
                  </div>

                  {/* Chọn phương thức thanh toán */}
                  <div>
                    <p className="mb-1.5 text-[11px] font-bold tracking-wider text-slate-400 uppercase">
                      Phương thức thanh toán
                    </p>
                    <div className="grid grid-cols-2 gap-2">
                      <button
                        type="button"
                        onClick={() => setPaymentMethod('CASH')}
                        className={cn(
                          'inline-flex items-center justify-center gap-1.5 rounded-xl border py-2.5 text-xs font-bold transition',
                          paymentMethod === 'CASH'
                            ? 'border-blue-700 bg-blue-700 text-white shadow-xs'
                            : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50',
                        )}
                      >
                        <Banknote className="h-4 w-4" />
                        Tiền mặt tại quầy
                      </button>
                      <button
                        type="button"
                        onClick={() => setPaymentMethod('VIETQR')}
                        className={cn(
                          'inline-flex items-center justify-center gap-1.5 rounded-xl border py-2.5 text-xs font-bold transition',
                          paymentMethod === 'VIETQR'
                            ? 'border-blue-700 bg-blue-700 text-white shadow-xs'
                            : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50',
                        )}
                      >
                        <QrCode className="h-4 w-4" />
                        Chuyển khoản VietQR
                      </button>
                    </div>
                  </div>

                  {paymentMethod === 'CASH' ? (
                    <div className="space-y-2 rounded-xl bg-slate-50 p-3 text-xs">
                      <div className="flex items-center justify-between gap-2">
                        <label className="font-semibold text-slate-600">Tiền khách đưa:</label>
                        <input
                          type="text"
                          inputMode="numeric"
                          value={cashTendered}
                          onChange={(e) => setCashTendered(e.target.value)}
                          placeholder={String(totalPayableNow)}
                          className="w-32 rounded-lg border border-slate-200 bg-white px-2.5 py-1.5 text-right font-bold tabular-nums focus:border-blue-600 focus:outline-none"
                        />
                      </div>
                      <div className="flex items-center justify-between">
                        <span className="font-semibold text-slate-600">Tiền thối lại:</span>
                        <span className="font-extrabold text-emerald-700 tabular-nums">
                          {formatVnd(changeDue)}
                        </span>
                      </div>
                    </div>
                  ) : (
                    <div className="flex flex-col items-center space-y-2.5 rounded-xl border border-slate-200 bg-slate-50 p-3.5 text-center">
                      <QRCodeSVG
                        value={`PANDORA-FINE|${focusedPatron.cardNumber || focusedPatron.patronId}|${totalPayableNow}`}
                        size={132}
                      />
                      <p className="text-[11px] font-medium text-slate-600">
                        Quét VietQR thanh toán <strong>{formatVnd(totalPayableNow)}</strong>
                      </p>
                      <input
                        type="text"
                        value={vietQrRef}
                        onChange={(e) => setVietQrRef(e.target.value)}
                        placeholder="Mã giao dịch ngân hàng (tùy chọn)"
                        className="w-full rounded-lg border border-slate-200 bg-white px-3 py-1.5 font-mono text-xs"
                      />
                    </div>
                  )}

                  <button
                    type="button"
                    disabled={payableFines.length === 0 || payingAll}
                    onClick={() => void handleConfirmPayment()}
                    className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-blue-700 px-4 py-3 text-xs font-bold text-white shadow-md shadow-blue-700/20 transition hover:bg-blue-800 disabled:cursor-not-allowed disabled:opacity-50"
                  >
                    <CheckCircle2 className="h-4 w-4" />
                    {payingAll
                      ? 'Đang xác nhận thanh toán...'
                      : paymentMethod === 'CASH'
                        ? 'Xác nhận thu tiền mặt & Mở khóa thẻ'
                        : 'Xác nhận VietQR & Mở khóa thẻ'}
                  </button>

                  <label className="flex cursor-pointer items-center justify-between text-xs text-slate-600">
                    <span className="inline-flex items-center gap-2">
                      <input
                        type="checkbox"
                        checked={printAfterPay}
                        onChange={(e) => setPrintAfterPay(e.target.checked)}
                        className="h-4 w-4 rounded border-slate-300 text-blue-600"
                      />
                      In biên lai thu phạt sau khi xác nhận
                    </span>
                    <Printer className="h-3.5 w-3.5 text-slate-400" />
                  </label>
                </div>
              )}
            </div>
          )}
        </section>
      </div>

      {/* Chân trang: Dữ liệu thật từ S4 + Chính sách phạt đúng Spec v1.1 (bỏ widget phần cứng COM4 giả) */}
      <div className="grid gap-5 md:grid-cols-2">
        <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
          <h3 className="text-sm font-extrabold text-slate-900">
            Tổng quan Thu Ngân thực tế (Fine Service S4)
          </h3>
          <div className="mt-3 grid grid-cols-2 gap-3 sm:grid-cols-4">
            <div className="rounded-xl bg-emerald-50 p-3">
              <p className="text-[11px] font-semibold text-emerald-700">Thu hôm nay</p>
              <p className="mt-1 text-base font-extrabold text-emerald-900 tabular-nums">
                {formatVnd(fineStatsQuery.data?.totalCollectedToday ?? 0)}
              </p>
            </div>
            <div className="rounded-xl bg-blue-50 p-3">
              <p className="text-[11px] font-semibold text-blue-700">Tổng đã thu</p>
              <p className="mt-1 text-base font-extrabold text-blue-900 tabular-nums">
                {formatVnd(fineStatsQuery.data?.totalCollectedAllTime ?? 0)}
              </p>
            </div>
            <div className="rounded-xl bg-rose-50 p-3">
              <p className="text-[11px] font-semibold text-rose-700">Chưa thu</p>
              <p className="mt-1 text-base font-extrabold text-rose-900 tabular-nums">
                {formatVnd(fineStatsQuery.data?.totalUnpaidAmount ?? 0)}
              </p>
            </div>
            <div className="rounded-xl bg-slate-100 p-3">
              <p className="text-[11px] font-semibold text-slate-600">Độc giả nợ phạt</p>
              <p className="mt-1 text-base font-extrabold text-slate-900 tabular-nums">
                {fineStatsQuery.data?.delinquentPatronCount ?? 0}
              </p>
            </div>
          </div>
        </div>

        <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
          <h3 className="flex items-center gap-2 text-sm font-extrabold text-slate-900">
            <Scale className="h-4 w-4 text-blue-700" />
            Chính sách Phạt & Khóa Thẻ (Spec v1.1)
          </h3>
          <ul className="mt-3 space-y-1.5 text-xs text-slate-600">
            <li>
              • <strong>Đơn giá phạt quá hạn:</strong> 5.000 đ / ngày / cuốn (trần tối đa 90 ngày).
            </li>
            <li>
              • <strong>Thời gian ân hạn (Grace Period):</strong> Trễ 1–3 ngày không tính phạt, chưa khóa thẻ.
            </li>
            <li>
              • <strong>Khóa thẻ tự động:</strong> Khóa ngay từ <strong>ngày trễ thứ 4</strong> trở đi
              (`OVERDUE_FINE`).
            </li>
            <li>
              • <strong>Quy trình mở khóa:</strong> Bắt buộc <strong>Check-in trả sách</strong> trước khi
              thu phạt/miễn phạt; thẻ tự động mở lại <code>ACTIVE</code> khi hết khoản nợ.
            </li>
          </ul>
        </div>
      </div>

      {/* Modal Đăng ký bạn đọc mới */}
      <RegisterPatronModal open={registerModalOpen} onClose={() => setRegisterModalOpen(false)} />

      {/* Modal Miễn phạt (Waive) */}
      <Modal
        open={Boolean(waiveTarget)}
        onClose={() => setWaiveTarget(null)}
        title="Miễn phạt cho bạn đọc (Waive Fine)"
        subtitle={
          waiveTarget
            ? `${waiveTarget.bookTitle} (${waiveTarget.copyBarcode}) — ${formatVnd(waiveTarget.amount)}`
            : undefined
        }
        size="sm"
      >
        <div className="space-y-4">
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">
              Lý do miễn phạt *
            </label>
            <textarea
              rows={3}
              required
              value={waiveReason}
              onChange={(e) => setWaiveReason(e.target.value)}
              placeholder="Ví dụ: Lỗi hệ thống quét thẻ / Bạn đọc có xác nhận nghỉ ốm..."
              className="w-full rounded-xl border border-slate-200 p-3 text-sm focus:border-blue-600 focus:outline-none"
            />
          </div>
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => setWaiveTarget(null)}
              className="rounded-xl border border-slate-200 px-4 py-2 text-xs font-bold text-slate-700"
            >
              Hủy
            </button>
            <button
              type="button"
              disabled={!waiveReason.trim() || waiveMutation.isPending}
              onClick={() => waiveMutation.mutate()}
              className="rounded-xl bg-indigo-700 px-4 py-2 text-xs font-bold text-white hover:bg-indigo-800 disabled:opacity-50"
            >
              {waiveMutation.isPending ? 'Đang xử lý...' : 'Xác nhận miễn phạt'}
            </button>
          </div>
        </div>
      </Modal>

      {/* Modal Gia hạn thẻ thư viện (H5) */}
      <Modal
        open={renewCardModalOpen && Boolean(focusedPatron?.cardNumber)}
        onClose={() => setRenewCardModalOpen(false)}
        title="Gia hạn Thẻ Bạn Đọc"
        subtitle={
          focusedPatron?.cardNumber
            ? `${focusedPatron.fullName} · ${focusedPatron.cardNumber} (hiện hết hạn: ${formatDate(focusedPatron.expiryDate)})`
            : undefined
        }
        size="sm"
      >
        {focusedPatron?.cardNumber && (
          <div className="space-y-4">
            <div>
              <label className="mb-1.5 block text-xs font-semibold text-slate-700">
                Thời gian gia hạn thêm
              </label>
              <select
                value={renewMonths}
                onChange={(e) => setRenewMonths(Number(e.target.value))}
                className="w-full rounded-xl border border-slate-200 bg-white px-3.5 py-2.5 text-sm font-bold text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value={6}>+6 tháng</option>
                <option value={12}>+12 tháng (1 năm)</option>
                <option value={24}>+24 tháng (2 năm)</option>
                <option value={36}>+36 tháng (3 năm)</option>
              </select>
              <p className="mt-1.5 text-[11px] text-slate-500">
                Nếu thẻ đã hết hạn, thời hạn mới tính từ hôm nay và tự động kích hoạt lại <code>ACTIVE</code>{' '}
                (chỉ cho phép khi không còn khóa do nợ phạt).
              </p>
            </div>
            <div className="flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setRenewCardModalOpen(false)}
                className="rounded-xl border border-slate-200 px-4 py-2 text-xs font-bold text-slate-700"
              >
                Hủy
              </button>
              <button
                type="button"
                disabled={renewCardMutation.isPending}
                onClick={() =>
                  renewCardMutation.mutate({
                    cardNumber: focusedPatron.cardNumber!,
                    validityMonths: renewMonths,
                  })
                }
                className="inline-flex items-center gap-1.5 rounded-xl bg-blue-700 px-4 py-2 text-xs font-bold text-white hover:bg-blue-800 disabled:opacity-50"
              >
                <CalendarPlus className="h-3.5 w-3.5" />
                {renewCardMutation.isPending ? 'Đang gia hạn...' : 'Xác nhận gia hạn'}
              </button>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}
