import { useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  AlertTriangle,
  ArrowDownToLine,
  ArrowRight,
  ArrowUpFromLine,
  Barcode,
  BookX,
  CheckCircle2,
  CreditCard,
  RotateCcw,
  Search,
  ShieldAlert,
  UserCheck,
} from 'lucide-react';
import { toast } from 'sonner';
import { borrowingApi } from '@/api/borrowing.api';
import { catalogApi } from '@/api/catalog.api';
import { fineApi } from '@/api/fine.api';
import { identityApi } from '@/api/identity.api';
import { Badge } from '@/components/ui/Badge';
import { Modal } from '@/components/ui/Modal';
import { Pagination } from '@/components/ui/Pagination';
import { EmptyState, ErrorAlert, LoadingRows } from '@/components/ui/States';
import { extractApiError } from '@/lib/error-mapper';
import { cn, formatDate, formatVnd, getInitials } from '@/lib/formatters';
import { queryKeys } from '@/lib/query-keys';
import type { CheckinResponse, LoanResponse, ReportLostResponse } from '@/types/borrowing';
import type { CopyDetailResponse } from '@/types/catalog';

const QUICK_TEST_CARDS = ['PDR-2026-0001', 'PDR-2026-0002', 'PDR-2026-0003', 'PDR-2026-0004'];
const LOST_FEE_PRESETS = [100_000, 150_000, 200_000, 300_000];

export function CirculationDeskPage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const queryClient = useQueryClient();

  const [cardInput, setCardInput] = useState(searchParams.get('cardNumber') || '');
  const [activeCardNo, setActiveCardNo] = useState(searchParams.get('cardNumber') || '');

  const [barcodeInput, setBarcodeInput] = useState(searchParams.get('checkinBarcode') || '');
  const [scannedCopy, setScannedCopy] = useState<CopyDetailResponse | null>(null);
  const [scannedCopyLoan, setScannedCopyLoan] = useState<LoanResponse | null>(null);
  const [scanningCopy, setScanningCopy] = useState(false);
  const [scanError, setScanError] = useState<string | null>(null);

  const [lastCheckin, setLastCheckin] = useState<CheckinResponse | null>(null);
  const [lastLostReport, setLastLostReport] = useState<ReportLostResponse | null>(null);
  const [lostTarget, setLostTarget] = useState<LoanResponse | null>(null);
  const [replacementFeeInput, setReplacementFeeInput] = useState('150000');
  const [tableTab, setTableTab] = useState<'ACTIVE_LOANS' | 'AVAILABLE_COPIES'>('ACTIVE_LOANS');
  const [loansPage, setLoansPage] = useState(0);
  const [copiesPage, setCopiesPage] = useState(0);

  // Tự động tra cứu nếu chuyển từ Quầy Thu Ngân sang với ?checkinBarcode=...
  useEffect(() => {
    const paramBarcode = searchParams.get('checkinBarcode');
    if (paramBarcode) {
      setBarcodeInput(paramBarcode);
      void lookupBarcode(paramBarcode);
    }
    const paramCard = searchParams.get('cardNumber');
    if (paramCard) {
      setCardInput(paramCard);
      setActiveCardNo(paramCard);
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const cardQuery = useQuery({
    queryKey: queryKeys.cardValidate(activeCardNo),
    queryFn: () => identityApi.validateCard(activeCardNo),
    enabled: Boolean(activeCardNo.trim()),
    retry: false,
  });

  const patron = cardQuery.data;
  const patronId = patron?.patronId ?? 0;

  const patronSummaryQuery = useQuery({
    queryKey: queryKeys.patronLoanSummary(patronId),
    queryFn: () => borrowingApi.getPatronLoanSummary(patronId),
    enabled: Boolean(patronId),
  });

  const patronUnpaidQuery = useQuery({
    queryKey: queryKeys.patronUnpaidSummary(patronId),
    queryFn: () => fineApi.getPatronUnpaidSummary(patronId),
    enabled: Boolean(patronId),
  });

  const loansQuery = useQuery({
    queryKey: queryKeys.loansSearch({
      cardNumber: activeCardNo || undefined,
      status: 'ACTIVE',
      page: loansPage,
    }),
    queryFn: () =>
      borrowingApi.searchLoans({
        cardNumber: activeCardNo || undefined,
        status: 'ACTIVE',
        page: loansPage,
        size: 10,
      }),
    enabled: tableTab === 'ACTIVE_LOANS',
  });

  const availableCopiesQuery = useQuery({
    queryKey: ['copies', 'available', copiesPage],
    queryFn: () => catalogApi.searchCopies({ status: 'AVAILABLE', page: copiesPage, size: 10 }),
    enabled: tableTab === 'AVAILABLE_COPIES',
  });

  async function lookupBarcode(rawCode: string) {
    const code = rawCode.trim();
    if (!code) return;
    setScanError(null);
    setScanningCopy(true);
    setScannedCopy(null);
    setScannedCopyLoan(null);
    try {
      const copy = await catalogApi.getCopyByBarcode(code);
      setScannedCopy(copy);
      if (copy.status === 'BORROWED') {
        try {
          const activeLoan = await borrowingApi.getActiveLoanByCopyBarcode(copy.barcode);
          setScannedCopyLoan(activeLoan);
        } catch {
          setScannedCopyLoan(null);
        }
      }
    } catch (err) {
      setScanError(extractApiError(err).message);
    } finally {
      setScanningCopy(false);
    }
  }

  function refreshAllAfterCirculation() {
    void queryClient.invalidateQueries({ queryKey: ['loans'] });
    void queryClient.invalidateQueries({ queryKey: ['copies'] });
    void queryClient.invalidateQueries({ queryKey: ['books'] });
    void queryClient.invalidateQueries({ queryKey: ['fines'] });
    if (activeCardNo) {
      void queryClient.invalidateQueries({ queryKey: queryKeys.cardValidate(activeCardNo) });
    }
    if (patronId) {
      void queryClient.invalidateQueries({ queryKey: queryKeys.patronLoanSummary(patronId) });
      void queryClient.invalidateQueries({ queryKey: queryKeys.patronUnpaidSummary(patronId) });
    }
  }

  const checkoutMutation = useMutation({
    mutationFn: (payload: { cardNumber: string; copyBarcode: string }) =>
      borrowingApi.checkout(payload),
    onSuccess: (loan) => {
      toast.success(
        `Cho mượn thành công "${loan.bookTitle}" (${loan.copyBarcode}) — Hạn trả ${formatDate(loan.dueDate)}`,
      );
      setScannedCopy(null);
      setScannedCopyLoan(null);
      setBarcodeInput('');
      setLastCheckin(null);
      setLastLostReport(null);
      refreshAllAfterCirculation();
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  const checkinMutation = useMutation({
    mutationFn: (copyBarcode: string) => borrowingApi.checkin({ copyBarcode }),
    onSuccess: (res) => {
      setLastLostReport(null);
      setLastCheckin(res);
      if (res.fineIncurred && res.fineSettlement && res.fineSettlement.amount > 0) {
        toast.warning(
          `Đã nhận trả "${res.loan.bookTitle}" (trễ ${res.daysLate} ngày). Chốt phạt ${formatVnd(res.fineSettlement.amount)} — Chuyển sang Quầy Thu Ngân để thu tiền!`,
        );
      } else {
        toast.success(`Đã nhận trả thành công "${res.loan.bookTitle}" (${res.loan.copyBarcode}).`);
      }
      setScannedCopy(null);
      setScannedCopyLoan(null);
      setBarcodeInput('');
      if (searchParams.get('checkinBarcode')) {
        searchParams.delete('checkinBarcode');
        setSearchParams(searchParams, { replace: true });
      }
      refreshAllAfterCirculation();
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  const reportLostMutation = useMutation({
    mutationFn: ({ loanId, replacementFee }: { loanId: number; replacementFee: number }) =>
      borrowingApi.reportLost(loanId, { replacementFee }),
    onSuccess: (res) => {
      setLastCheckin(null);
      setLastLostReport(res);
      setLostTarget(null);
      setScannedCopy(null);
      setScannedCopyLoan(null);
      setBarcodeInput('');
      if (res.totalFineAmount > 0) {
        toast.warning(
          `Đã báo mất "${res.loan.bookTitle}" (${res.loan.copyBarcode}). Tổng chốt phạt ${formatVnd(res.totalFineAmount)} — Chuyển sang Quầy Thu Ngân để thu tiền!`,
        );
      } else {
        toast.success(`Đã ghi nhận mất sách "${res.loan.bookTitle}" (${res.loan.copyBarcode}).`);
      }
      refreshAllAfterCirculation();
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  function openLostModal(loan: LoanResponse) {
    setLostTarget(loan);
    setReplacementFeeInput('150000');
  }

  function handleConfirmLost(e: FormEvent) {
    e.preventDefault();
    if (!lostTarget) return;
    const numericFee = Number(replacementFeeInput.replace(/[^\d]/g, ''));
    if (!Number.isFinite(numericFee) || numericFee < 0) {
      toast.error('Phí đền sách phải là số lớn hơn hoặc bằng 0.');
      return;
    }
    reportLostMutation.mutate({ loanId: lostTarget.id, replacementFee: numericFee });
  }

  function handleValidateCard(e: FormEvent) {
    e.preventDefault();
    if (!cardInput.trim()) {
      setActiveCardNo('');
      return;
    }
    setActiveCardNo(cardInput.trim());
    setLoansPage(0);
  }

  function handleScanCopy(e: FormEvent) {
    e.preventDefault();
    void lookupBarcode(barcodeInput);
  }

  const unpaidAmount = patronUnpaidQuery.data?.totalUnpaidAmount ?? 0;
  const overdueLoansCount = patronSummaryQuery.data?.overdueCount ?? 0;
  const canCheckout =
    Boolean(patron?.valid) &&
    unpaidAmount === 0 &&
    overdueLoansCount === 0 &&
    (patronSummaryQuery.data?.activeLoansCount ?? 0) < 5;

  return (
    <div className="space-y-6">
      {/* Tiêu đề */}
      <div className="flex flex-wrap items-end justify-between gap-3">
        <div>
          <p className="text-[11px] font-bold tracking-wider text-blue-700 uppercase">
            Pandora Circulation POS
          </p>
          <h1 className="text-2xl font-extrabold tracking-tight text-slate-900">
            Quầy Lưu Hành (Mượn / Trả Sách)
          </h1>
          <p className="mt-0.5 text-sm text-slate-500">
            Quét mã thẻ bạn đọc để kiểm tra điều kiện mượn, hoặc quét trực tiếp mã bản sao (`BC-xxxx`)
            để Check-out / Check-in.
          </p>
        </div>
        <button
          type="button"
          onClick={() => refreshAllAfterCirculation()}
          className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 shadow-xs transition hover:bg-slate-50"
        >
          <RotateCcw className="h-3.5 w-3.5" />
          Làm mới dữ liệu
        </button>
      </div>

      {/* Banner kết quả Check-in vừa chốt phạt (Spec v1.1) */}
      {lastCheckin && (
        <div
          className={cn(
            'flex flex-wrap items-center justify-between gap-4 rounded-2xl border p-4 shadow-sm',
            lastCheckin.fineIncurred && (lastCheckin.fineSettlement?.amount ?? 0) > 0
              ? 'border-amber-300 bg-amber-50 text-amber-950'
              : 'border-emerald-200 bg-emerald-50 text-emerald-950',
          )}
        >
          <div className="flex items-start gap-3">
            {lastCheckin.fineIncurred && (lastCheckin.fineSettlement?.amount ?? 0) > 0 ? (
              <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-amber-600" />
            ) : (
              <CheckCircle2 className="mt-0.5 h-5 w-5 shrink-0 text-emerald-600" />
            )}
            <div>
              <p className="text-sm font-bold">
                Đã Check-in: {lastCheckin.loan.bookTitle} ({lastCheckin.loan.copyBarcode}) — Bạn đọc:{' '}
                {lastCheckin.loan.patronName}
              </p>
              <p className="mt-0.5 text-xs">
                {lastCheckin.fineIncurred && lastCheckin.fineSettlement
                  ? `Trễ ${lastCheckin.daysLate} ngày. Tiền phạt đã được chốt cố định là ${formatVnd(lastCheckin.fineSettlement.amount)}. Bây giờ thủ thư có thể thu phạt để tự động mở khóa thẻ.`
                  : lastCheckin.daysLate > 0
                    ? `Trễ ${lastCheckin.daysLate} ngày (trong thời gian ân hạn 3 ngày — không phát sinh tiền phạt).`
                    : 'Trả đúng hạn — bản sao đã sẵn sàng trở lại kệ.'}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            {lastCheckin.fineIncurred && (lastCheckin.fineSettlement?.amount ?? 0) > 0 && (
              <Link
                to={`/admin/patrons?focusPatronId=${lastCheckin.loan.patronId}`}
                className="inline-flex items-center gap-1.5 rounded-xl bg-blue-700 px-4 py-2 text-xs font-bold text-white shadow-sm hover:bg-blue-800"
              >
                Thu phạt & Mở khóa thẻ
                <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            )}
            <button
              type="button"
              onClick={() => setLastCheckin(null)}
              className="rounded-lg px-2.5 py-1.5 text-xs font-semibold text-slate-600 hover:bg-black/5"
            >
              Ẩn
            </button>
          </div>
        </div>
      )}

      {/* Banner kết quả Báo mất sách */}
      {lastLostReport && (
        <div className="flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-rose-300 bg-rose-50 p-4 text-rose-950 shadow-sm">
          <div className="flex items-start gap-3">
            <BookX className="mt-0.5 h-5 w-5 shrink-0 text-rose-600" />
            <div>
              <p className="text-sm font-bold">
                Đã báo mất sách: {lastLostReport.loan.bookTitle} ({lastLostReport.loan.copyBarcode}) — Bạn
                đọc: {lastLostReport.loan.patronName}
              </p>
              <p className="mt-0.5 text-xs">
                Bản sao đã chuyển sang trạng thái <strong>LOST</strong> và phiếu mượn đã đóng. Tổng phạt
                chốt thu: <strong>{formatVnd(lastLostReport.totalFineAmount)}</strong> (Phạt trễ hạn:{' '}
                {formatVnd(lastLostReport.overdueFineAmount)} + Phí đền sách:{' '}
                {formatVnd(lastLostReport.replacementFee)}).
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            {lastLostReport.totalFineAmount > 0 && (
              <Link
                to={`/admin/patrons?focusPatronId=${lastLostReport.loan.patronId}`}
                className="inline-flex items-center gap-1.5 rounded-xl bg-rose-700 px-4 py-2 text-xs font-bold text-white shadow-sm hover:bg-rose-800"
              >
                Thu phạt & Mở khóa thẻ
                <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            )}
            <button
              type="button"
              onClick={() => setLastLostReport(null)}
              className="rounded-lg px-2.5 py-1.5 text-xs font-semibold text-slate-600 hover:bg-black/5"
            >
              Ẩn
            </button>
          </div>
        </div>
      )}

      {/* Bố cục 2 cột bám sát Ảnh 3 */}
      <div className="grid gap-6 lg:grid-cols-12">
        {/* Cột trái: Quét thẻ & Hồ sơ bạn đọc */}
        <section className="space-y-4 lg:col-span-4">
          <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
            <h2 className="flex items-center gap-2 text-sm font-extrabold text-slate-900">
              <CreditCard className="h-4 w-4 text-blue-700" />
              Hồ sơ Bạn đọc
            </h2>

            {/* Form quét/nhập mã thẻ (bổ sung cho thiếu sót của Ảnh 3) */}
            <form onSubmit={handleValidateCard} className="mt-3 flex gap-2">
              <input
                type="text"
                value={cardInput}
                onChange={(e) => setCardInput(e.target.value)}
                placeholder="Nhập/quét mã thẻ (PDR-2026-...)"
                className="min-w-0 flex-1 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 font-mono text-xs text-slate-900 focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-600/15 focus:outline-none"
              />
              <button
                type="submit"
                className="shrink-0 rounded-xl bg-blue-700 px-3.5 py-2 text-xs font-bold text-white transition hover:bg-blue-800"
              >
                Kiểm tra
              </button>
            </form>

            {/* Nút chọn nhanh thẻ demo */}
            <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
              <span className="text-[11px] text-slate-400">Thẻ mẫu:</span>
              {QUICK_TEST_CARDS.map((code) => (
                <button
                  key={code}
                  type="button"
                  onClick={() => {
                    setCardInput(code);
                    setActiveCardNo(code);
                    setLoansPage(0);
                  }}
                  className={cn(
                    'rounded-md border px-2 py-0.5 font-mono text-[11px] font-semibold transition',
                    activeCardNo === code
                      ? 'border-blue-600 bg-blue-50 text-blue-800'
                      : 'border-slate-200 bg-slate-50 text-slate-600 hover:bg-slate-100',
                  )}
                >
                  {code.slice(-4)}
                </button>
              ))}
              {activeCardNo && (
                <button
                  type="button"
                  onClick={() => {
                    setCardInput('');
                    setActiveCardNo('');
                  }}
                  className="ml-auto text-[11px] font-semibold text-slate-500 hover:text-rose-600"
                >
                  Xóa chọn
                </button>
              )}
            </div>

            {/* Hiển thị kết quả kiểm tra thẻ */}
            <div className="mt-5 border-t border-slate-100 pt-5">
              {!activeCardNo ? (
                <div className="py-6 text-center text-xs text-slate-500">
                  <UserCheck className="mx-auto mb-2 h-8 w-8 text-slate-300" />
                  <p className="font-semibold text-slate-700">Chưa chọn bạn đọc</p>
                  <p className="mt-1">
                    Quét mã thẻ để <strong>Check-out</strong>. Với thao tác <strong>Check-in</strong>{' '}
                    trả sách, bạn có thể quét thẳng mã bản sao ở khung bên phải.
                  </p>
                </div>
              ) : cardQuery.isLoading ? (
                <LoadingRows rows={2} />
              ) : cardQuery.isError ? (
                <ErrorAlert error={cardQuery.error} />
              ) : patron ? (
                <div className="flex flex-col items-center text-center">
                  <div className="flex h-20 w-20 items-center justify-center rounded-full bg-gradient-to-br from-blue-800 to-indigo-900 text-2xl font-extrabold text-white shadow-md">
                    {getInitials(patron.fullName)}
                  </div>
                  <h3 className="mt-3 text-lg font-extrabold text-slate-900">{patron.fullName}</h3>
                  <p className="font-mono text-xs font-semibold text-slate-500">
                    {patron.cardNumber} · ID: {patron.patronId}
                  </p>

                  {/* Pill trạng thái thẻ khớp Ảnh 3 */}
                  <div className="mt-3 w-full">
                    {patron.status === 'LOCKED' ? (
                      <div className="rounded-xl border border-rose-200 bg-rose-50 px-3 py-2 text-xs font-bold text-rose-700">
                        Đã khóa — {patron.lockReason || 'OVERDUE_FINE'}
                        {unpaidAmount > 0 ? `: ${formatVnd(unpaidAmount)}` : ''}
                      </div>
                    ) : patron.status === 'EXPIRED' ? (
                      <div className="rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-xs font-bold text-amber-800">
                        Thẻ đã hết hạn sử dụng
                      </div>
                    ) : unpaidAmount > 0 ? (
                      <div className="rounded-xl border border-amber-200 bg-amber-50 px-3 py-2 text-xs font-bold text-amber-800">
                        Đang nợ phạt: {formatVnd(unpaidAmount)}
                      </div>
                    ) : overdueLoansCount > 0 ? (
                      <div className="rounded-xl border border-rose-200 bg-rose-50 px-3 py-2 text-xs font-bold text-rose-700">
                        Có {overdueLoansCount} sách quá hạn (≥ 4 ngày) — Tạm ngưng cho mượn
                      </div>
                    ) : (
                      <div className="rounded-xl border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs font-bold text-emerald-700">
                        Thẻ hợp lệ — Sẵn sàng cho mượn
                      </div>
                    )}
                  </div>

                  {/* Thông số chi tiết */}
                  <div className="mt-4 grid w-full grid-cols-2 gap-2 text-left text-xs">
                    <div className="rounded-xl bg-slate-50 p-2.5">
                      <span className="text-slate-400">Hạn thẻ</span>
                      <p className="mt-0.5 font-bold text-slate-800 tabular-nums">
                        {formatDate(patron.expiryDate)}
                      </p>
                    </div>
                    <div className="rounded-xl bg-slate-50 p-2.5">
                      <span className="text-slate-400">Đang mượn</span>
                      <p className="mt-0.5 font-bold text-slate-800 tabular-nums">
                        {patronSummaryQuery.data?.activeLoansCount ?? 0} /{' '}
                        {patronSummaryQuery.data?.maxActiveLoans ?? 5} cuốn
                      </p>
                    </div>
                  </div>

                  {/* Chỉ dẫn Spec v1.1 khi thẻ bị khóa, còn nợ phạt hoặc có sách quá hạn >= 4 ngày */}
                  {(patron.status === 'LOCKED' || unpaidAmount > 0 || overdueLoansCount > 0) && (
                    <div className="mt-4 w-full space-y-2.5">
                      {overdueLoansCount > 0 && (
                        <div className="flex items-start gap-2 rounded-xl border border-amber-200 bg-amber-50 p-2.5 text-left text-[11px] text-amber-900">
                          <ShieldAlert className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
                          <span>
                            <strong>Lưu ý Spec v1.1:</strong> Độc giả còn {overdueLoansCount} sách quá
                            hạn chưa trả. Hãy bấm <strong>Check-in</strong> hoặc <strong>Báo mất</strong>{' '}
                            ở bảng bên phải trước khi cho mượn tiếp hoặc thu phạt.
                          </span>
                        </div>
                      )}
                      {(patron.status === 'LOCKED' || unpaidAmount > 0) && (
                        <Link
                          to={`/admin/patrons?focusPatronId=${patron.patronId}`}
                          className="inline-flex w-full items-center justify-center gap-2 rounded-xl bg-[#1e3a8a] px-4 py-2.5 text-xs font-bold text-white shadow-sm transition hover:bg-blue-950"
                        >
                          Thu phạt & Mở khóa thẻ
                          <ArrowRight className="h-3.5 w-3.5" />
                        </Link>
                      )}
                    </div>
                  )}
                </div>
              ) : null}
            </div>
          </div>
        </section>

        {/* Cột phải: Quét Barcode sách & Bảng thao tác Check-out / Check-in */}
        <section className="space-y-4 lg:col-span-8">
          <div className="rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
            <h2 className="flex items-center gap-2 text-sm font-extrabold text-slate-900">
              <Barcode className="h-4 w-4 text-blue-700" />
              Quét mã vạch bản sao sách (Check-out / Check-in)
            </h2>

            <form onSubmit={handleScanCopy} className="mt-3 flex flex-col gap-2 sm:flex-row">
              <div className="relative flex-1">
                <Search className="pointer-events-none absolute top-1/2 left-3.5 h-4 w-4 -translate-y-1/2 text-slate-400" />
                <input
                  type="text"
                  value={barcodeInput}
                  onChange={(e) => setBarcodeInput(e.target.value)}
                  placeholder="Quét hoặc nhập mã bản sao vật lý (ví dụ: BC-0001, BC-0005, BC-0009)..."
                  className="w-full rounded-xl border border-slate-200 bg-slate-50/70 py-2.5 pr-4 pl-10 font-mono text-sm text-slate-900 focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-600/15 focus:outline-none"
                />
              </div>
              <button
                type="submit"
                disabled={scanningCopy}
                className="shrink-0 rounded-xl bg-blue-700 px-5 py-2.5 text-sm font-bold text-white shadow-sm transition hover:bg-blue-800 disabled:opacity-60"
              >
                {scanningCopy ? 'Đang tra...' : 'Tra cứu mã vạch'}
              </button>
            </form>

            {scanError && (
              <div className="mt-3 rounded-xl border border-rose-200 bg-rose-50 px-4 py-2.5 text-xs font-semibold text-rose-700">
                {scanError}
              </div>
            )}

            {/* Kết quả bản sao vừa quét */}
            {scannedCopy && (
              <div className="mt-4 rounded-2xl border border-blue-200 bg-blue-50/60 p-4">
                <div className="flex flex-wrap items-center justify-between gap-4">
                  <div>
                    <div className="flex items-center gap-2">
                      <span className="font-mono text-sm font-extrabold text-blue-900">
                        {scannedCopy.barcode}
                      </span>
                      <Badge
                        variant={
                          scannedCopy.status === 'AVAILABLE'
                            ? 'emerald'
                            : scannedCopy.status === 'BORROWED'
                              ? 'amber'
                              : 'slate'
                        }
                        dot
                      >
                        {scannedCopy.status === 'AVAILABLE'
                          ? 'Sẵn sàng trên kệ'
                          : scannedCopy.status === 'BORROWED'
                            ? 'Đang được mượn'
                            : scannedCopy.status}
                      </Badge>
                    </div>
                    <h3 className="mt-1 text-base font-bold text-slate-900">{scannedCopy.title}</h3>
                    <p className="text-xs text-slate-600">
                      ISBN: <span className="font-mono">{scannedCopy.isbn}</span> · Vị trí:{' '}
                      {scannedCopy.shelfLocation}
                    </p>
                    {scannedCopyLoan && (
                      <p className="mt-1.5 text-xs font-semibold text-amber-800">
                        Người đang mượn: {scannedCopyLoan.patronName} ({scannedCopyLoan.cardNumber}) · Hạn
                        trả: {formatDate(scannedCopyLoan.dueDate)}
                        {scannedCopyLoan.daysLate > 0 ? ` — Trễ ${scannedCopyLoan.daysLate} ngày` : ''}
                      </p>
                    )}
                  </div>

                  <div className="flex items-center gap-2">
                    {scannedCopy.status === 'AVAILABLE' && (
                      <button
                        type="button"
                        disabled={!canCheckout || checkoutMutation.isPending}
                        title={
                          !patron
                            ? 'Hãy quét mã thẻ bạn đọc ở cột trái trước khi Check-out'
                            : !canCheckout
                              ? 'Thẻ bạn đọc không hợp lệ, đã đủ 5 cuốn hoặc còn nợ phạt'
                              : undefined
                        }
                        onClick={() =>
                          patron &&
                          checkoutMutation.mutate({
                            cardNumber: patron.cardNumber,
                            copyBarcode: scannedCopy.barcode,
                          })
                        }
                        className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-4 py-2.5 text-xs font-bold text-white shadow-sm transition hover:bg-emerald-700 disabled:cursor-not-allowed disabled:opacity-50"
                      >
                        <ArrowUpFromLine className="h-4 w-4" />
                        {checkoutMutation.isPending ? 'Đang ghi mượn...' : 'Cho mượn (Check-out)'}
                      </button>
                    )}

                    {scannedCopy.status === 'BORROWED' && (
                      <>
                        <button
                          type="button"
                          disabled={checkinMutation.isPending}
                          onClick={() => checkinMutation.mutate(scannedCopy.barcode)}
                          className="inline-flex items-center gap-1.5 rounded-xl bg-blue-700 px-4 py-2.5 text-xs font-bold text-white shadow-sm transition hover:bg-blue-800 disabled:opacity-50"
                        >
                          <ArrowDownToLine className="h-4 w-4" />
                          {checkinMutation.isPending ? 'Đang nhận trả...' : 'Nhận trả sách (Check-in)'}
                        </button>
                        {scannedCopyLoan && (
                          <button
                            type="button"
                            disabled={reportLostMutation.isPending}
                            onClick={() => openLostModal(scannedCopyLoan)}
                            className="inline-flex items-center gap-1.5 rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs font-bold text-rose-700 transition hover:bg-rose-600 hover:text-white disabled:opacity-50"
                          >
                            <BookX className="h-4 w-4" />
                            Báo mất
                          </button>
                        )}
                      </>
                    )}
                  </div>
                </div>
              </div>
            )}

            {/* Tabs bảng POS */}
            <div className="mt-5 flex flex-wrap items-center justify-between gap-2 border-b border-slate-200 pb-3">
              <div className="flex gap-1.5">
                <button
                  type="button"
                  onClick={() => setTableTab('ACTIVE_LOANS')}
                  className={cn(
                    'rounded-xl px-3.5 py-2 text-xs font-bold transition',
                    tableTab === 'ACTIVE_LOANS'
                      ? 'bg-blue-700 text-white'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200',
                  )}
                >
                  {activeCardNo
                    ? `Sách đang mượn (${activeCardNo})`
                    : 'Tất cả phiếu đang mượn'}
                </button>
                <button
                  type="button"
                  onClick={() => setTableTab('AVAILABLE_COPIES')}
                  className={cn(
                    'rounded-xl px-3.5 py-2 text-xs font-bold transition',
                    tableTab === 'AVAILABLE_COPIES'
                      ? 'bg-blue-700 text-white'
                      : 'bg-slate-100 text-slate-600 hover:bg-slate-200',
                  )}
                >
                  Bản sao sẵn trên kệ (Check-out nhanh)
                </button>
              </div>
            </div>

            {/* Bảng dữ liệu */}
            {tableTab === 'ACTIVE_LOANS' ? (
              loansQuery.isLoading ? (
                <LoadingRows rows={4} />
              ) : loansQuery.isError ? (
                <div className="pt-4">
                  <ErrorAlert error={loansQuery.error} onRetry={() => void loansQuery.refetch()} />
                </div>
              ) : !loansQuery.data || loansQuery.data.items.length === 0 ? (
                <div className="pt-4">
                  <EmptyState
                    title="Không có phiếu mượn đang hoạt động"
                    description={
                      activeCardNo
                        ? `Bạn đọc ${activeCardNo} hiện không giữ cuốn sách nào.`
                        : 'Chưa có sách nào đang được mượn trong hệ thống.'
                    }
                  />
                </div>
              ) : (
                <div className="mt-3 overflow-x-auto">
                  <table className="w-full min-w-[680px] text-left text-sm">
                    <thead>
                      <tr className="border-b border-slate-100 text-[11px] font-bold tracking-wider text-slate-400 uppercase">
                        <th className="py-3 pr-3">Mã bản sao</th>
                        <th className="px-3 py-3">Đầu sách</th>
                        <th className="px-3 py-3">Bạn đọc</th>
                        <th className="px-3 py-3">Hạn trả</th>
                        <th className="px-3 py-3">Trạng thái</th>
                        <th className="py-3 pl-3 text-right">Thao tác</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {loansQuery.data.items.map((loan) => {
                        const stateMeta =
                          loan.effectiveState === 'OVERDUE'
                            ? { label: `Quá hạn (${loan.daysLate} ngày)`, variant: 'rose' as const }
                            : loan.effectiveState === 'GRACE'
                              ? { label: `Ân hạn (${loan.daysLate} ngày)`, variant: 'amber' as const }
                              : { label: 'Trong hạn', variant: 'emerald' as const };
                        return (
                          <tr key={loan.id} className="hover:bg-slate-50/80">
                            <td className="py-3 pr-3 font-mono text-xs font-bold text-slate-900">
                              {loan.copyBarcode}
                            </td>
                            <td className="px-3 py-3">
                              <p className="font-semibold text-slate-900">{loan.bookTitle}</p>
                              <p className="text-xs text-slate-400">
                                Gia hạn: {loan.renewalCount}/{loan.maxRenewals}
                              </p>
                            </td>
                            <td className="px-3 py-3">
                              <p className="text-xs font-semibold text-slate-800">{loan.patronName}</p>
                              <button
                                type="button"
                                onClick={() => {
                                  setCardInput(loan.cardNumber);
                                  setActiveCardNo(loan.cardNumber);
                                }}
                                className="font-mono text-[11px] text-blue-700 hover:underline"
                              >
                                {loan.cardNumber}
                              </button>
                            </td>
                            <td className="px-3 py-3 text-xs font-medium text-slate-700 tabular-nums">
                              {formatDate(loan.dueDate)}
                            </td>
                            <td className="px-3 py-3">
                              <Badge variant={stateMeta.variant}>{stateMeta.label}</Badge>
                            </td>
                            <td className="py-3 pl-3 text-right">
                              <div className="inline-flex items-center justify-end gap-1.5">
                                <button
                                  type="button"
                                  disabled={checkinMutation.isPending}
                                  onClick={() => checkinMutation.mutate(loan.copyBarcode)}
                                  className="rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-bold text-slate-800 shadow-2xs transition hover:border-blue-600 hover:bg-blue-600 hover:text-white disabled:opacity-50"
                                >
                                  Check-in
                                </button>
                                <button
                                  type="button"
                                  disabled={reportLostMutation.isPending}
                                  onClick={() => openLostModal(loan)}
                                  className="rounded-lg border border-rose-200 bg-rose-50 px-2.5 py-1.5 text-xs font-bold text-rose-700 transition hover:bg-rose-600 hover:text-white disabled:opacity-50"
                                >
                                  Báo mất
                                </button>
                              </div>
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                  <Pagination
                    page={loansQuery.data.page}
                    totalPages={loansQuery.data.totalPages}
                    totalElements={loansQuery.data.totalElements}
                    size={loansQuery.data.size}
                    onPageChange={setLoansPage}
                  />
                </div>
              )
            ) : availableCopiesQuery.isLoading ? (
              <LoadingRows rows={4} />
            ) : availableCopiesQuery.isError ? (
              <div className="pt-4">
                <ErrorAlert error={availableCopiesQuery.error} />
              </div>
            ) : !availableCopiesQuery.data || availableCopiesQuery.data.items.length === 0 ? (
              <div className="pt-4">
                <EmptyState title="Không còn bản sao rảnh trên kệ" />
              </div>
            ) : (
              <div className="mt-3 overflow-x-auto">
                <table className="w-full min-w-[640px] text-left text-sm">
                  <thead>
                    <tr className="border-b border-slate-100 text-[11px] font-bold tracking-wider text-slate-400 uppercase">
                      <th className="py-3 pr-3">Mã bản sao</th>
                      <th className="px-3 py-3">Đầu sách</th>
                      <th className="px-3 py-3">Vị trí kệ</th>
                      <th className="px-3 py-3">Trạng thái</th>
                      <th className="py-3 pl-3 text-right">Thao tác</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {availableCopiesQuery.data.items.map((copy) => (
                      <tr key={copy.copyId} className="hover:bg-slate-50/80">
                        <td className="py-3 pr-3 font-mono text-xs font-bold text-slate-900">
                          {copy.barcode}
                        </td>
                        <td className="px-3 py-3">
                          <p className="font-semibold text-slate-900">{copy.title}</p>
                          <p className="font-mono text-[11px] text-slate-400">{copy.isbn}</p>
                        </td>
                        <td className="px-3 py-3 text-xs text-slate-600">{copy.shelfLocation}</td>
                        <td className="px-3 py-3">
                          <Badge variant="emerald" dot>
                            Sẵn sàng
                          </Badge>
                        </td>
                        <td className="py-3 pl-3 text-right">
                          <button
                            type="button"
                            disabled={!canCheckout || checkoutMutation.isPending}
                            title={
                              !canCheckout
                                ? 'Hãy chọn một thẻ bạn đọc hợp lệ ở cột trái trước'
                                : `Cho ${patron?.fullName} mượn bản sao ${copy.barcode}`
                            }
                            onClick={() =>
                              patron &&
                              checkoutMutation.mutate({
                                cardNumber: patron.cardNumber,
                                copyBarcode: copy.barcode,
                              })
                            }
                            className="rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-1.5 text-xs font-bold text-emerald-700 transition hover:bg-emerald-600 hover:text-white disabled:cursor-not-allowed disabled:opacity-45"
                          >
                            Check-out
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
                <Pagination
                  page={availableCopiesQuery.data.page}
                  totalPages={availableCopiesQuery.data.totalPages}
                  totalElements={availableCopiesQuery.data.totalElements}
                  size={availableCopiesQuery.data.size}
                  onPageChange={setCopiesPage}
                />
              </div>
            )}
          </div>
        </section>
      </div>
      {/* Modal xác nhận Báo mất sách & nhập phí đền sách */}
      <Modal
        open={Boolean(lostTarget)}
        onClose={() => setLostTarget(null)}
        title="Báo mất sách & Chốt phí bồi thường"
        subtitle="Chuyển bản sao sang LOST, đóng phiếu mượn và chốt khoản phạt để thu tiền/mở khóa thẻ"
        size="md"
      >
        {lostTarget && (
          <form onSubmit={handleConfirmLost} className="space-y-4">
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-3.5 text-xs text-slate-700">
              <p className="text-sm font-bold text-slate-900">{lostTarget.bookTitle}</p>
              <p className="mt-1">
                Mã bản sao: <span className="font-mono font-bold">{lostTarget.copyBarcode}</span> · Phiếu
                mượn #{lostTarget.id}
              </p>
              <p className="mt-0.5">
                Bạn đọc: <strong>{lostTarget.patronName}</strong> ({lostTarget.cardNumber}) · Hạn trả:{' '}
                {formatDate(lostTarget.dueDate)}
                {lostTarget.daysLate > 0 ? ` (trễ ${lostTarget.daysLate} ngày)` : ' (trong hạn)'}
              </p>
            </div>

            <div>
              <label className="mb-1.5 block text-xs font-semibold text-slate-700">
                Phí đền sách (VNĐ) *
              </label>
              <input
                type="text"
                inputMode="numeric"
                required
                value={replacementFeeInput}
                onChange={(e) => setReplacementFeeInput(e.target.value.replace(/[^\d]/g, ''))}
                placeholder="150000"
                className="w-full rounded-xl border border-slate-200 bg-white px-3.5 py-2.5 text-sm font-bold text-slate-900 tabular-nums focus:border-rose-500 focus:ring-2 focus:ring-rose-500/15 focus:outline-none"
              />
              <div className="mt-2 flex flex-wrap gap-1.5">
                {LOST_FEE_PRESETS.map((preset) => (
                  <button
                    key={preset}
                    type="button"
                    onClick={() => setReplacementFeeInput(String(preset))}
                    className={cn(
                      'rounded-lg border px-2.5 py-1 text-[11px] font-bold transition tabular-nums',
                      Number(replacementFeeInput) === preset
                        ? 'border-rose-500 bg-rose-50 text-rose-700'
                        : 'border-slate-200 bg-slate-50 text-slate-600 hover:bg-slate-100',
                    )}
                  >
                    {formatVnd(preset)}
                  </button>
                ))}
              </div>
            </div>

            <div className="space-y-1.5 rounded-xl border border-rose-200 bg-rose-50/70 p-3.5 text-xs">
              <div className="flex justify-between text-slate-700">
                <span>Phạt trễ hạn tích lũy:</span>
                <strong className="tabular-nums">{formatVnd(lostTarget.estimatedFineAmount)}</strong>
              </div>
              <div className="flex justify-between text-slate-700">
                <span>Phí đền sách:</span>
                <strong className="tabular-nums">
                  {formatVnd(Number(replacementFeeInput.replace(/[^\d]/g, '')) || 0)}
                </strong>
              </div>
              <div className="flex justify-between border-t border-rose-200 pt-2 text-sm font-extrabold text-rose-800">
                <span>Tổng phạt chốt thu:</span>
                <span className="tabular-nums">
                  {formatVnd(
                    lostTarget.estimatedFineAmount +
                      (Number(replacementFeeInput.replace(/[^\d]/g, '')) || 0),
                  )}
                </span>
              </div>
            </div>

            <p className="text-[11px] text-slate-500">
              Sau khi xác nhận, job quét quá hạn hằng đêm sẽ ngừng cộng phạt cho phiếu này, và thủ thư
              có thể thu phạt hoặc miễn phạt ngay tại Quầy Thu Ngân để tự động mở khóa thẻ.
            </p>

            <div className="flex justify-end gap-2 border-t border-slate-100 pt-3">
              <button
                type="button"
                onClick={() => setLostTarget(null)}
                className="rounded-xl border border-slate-200 px-4 py-2 text-xs font-bold text-slate-700 hover:bg-slate-50"
              >
                Hủy
              </button>
              <button
                type="submit"
                disabled={reportLostMutation.isPending}
                className="inline-flex items-center gap-1.5 rounded-xl bg-rose-600 px-4 py-2 text-xs font-bold text-white shadow-sm hover:bg-rose-700 disabled:opacity-50"
              >
                <BookX className="h-3.5 w-3.5" />
                {reportLostMutation.isPending ? 'Đang xử lý...' : 'Xác nhận báo mất'}
              </button>
            </div>
          </form>
        )}
      </Modal>
    </div>
  );
}
