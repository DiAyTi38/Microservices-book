import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  BellRing,
  CheckCircle2,
  Clock,
  Download,
  ExternalLink,
  Mail,
  Play,
  RefreshCw,
  Search,
  ShieldCheck,
  Wallet,
  Zap,
} from 'lucide-react';
import { toast } from 'sonner';
import { fineApi } from '@/api/fine.api';
import { notificationApi } from '@/api/notification.api';
import { Badge } from '@/components/ui/Badge';
import { Pagination } from '@/components/ui/Pagination';
import { EmptyState, ErrorAlert, LoadingRows } from '@/components/ui/States';
import { MAILPIT_URL } from '@/lib/api-client';
import { extractApiError } from '@/lib/error-mapper';
import {
  cn,
  exportCsvFile,
  formatDate,
  formatDateTime,
  formatTimeOnly,
  formatVnd,
} from '@/lib/formatters';
import { queryKeys } from '@/lib/query-keys';
import type { FineStatus } from '@/types/fine';

export function BackgroundJobsPage() {
  const queryClient = useQueryClient();

  const [activeTab, setActiveTab] = useState<'FINES' | 'FINE_JOBS' | 'NOTIF_LOGS'>('FINES');
  const [fineCardFilter, setFineCardFilter] = useState('');
  const [fineStatusFilter, setFineStatusFilter] = useState<FineStatus | ''>('');
  const [finesPage, setFinesPage] = useState(0);
  const [fineJobsPage, setFineJobsPage] = useState(0);
  const [notifLogsPage, setNotifLogsPage] = useState(0);

  const fineJobStatusQuery = useQuery({
    queryKey: queryKeys.fineJobStatus,
    queryFn: () => fineApi.getJobStatus(),
  });

  const dashboardStatsQuery = useQuery({
    queryKey: queryKeys.fineDashboardStats,
    queryFn: () => fineApi.getDashboardStats(),
  });

  const notifJobLogsQuery = useQuery({
    queryKey: queryKeys.notificationJobLogs(0),
    queryFn: () => notificationApi.getJobExecutionLogs(0, 5),
  });

  const notifSummaryLogsQuery = useQuery({
    queryKey: queryKeys.notificationLogs({ page: 0, size: 5 }),
    queryFn: () => notificationApi.getLogs({ page: 0, size: 5 }),
  });

  const finesTableQuery = useQuery({
    queryKey: queryKeys.finesSearch({
      status: fineStatusFilter,
      cardNumber: fineCardFilter,
      page: finesPage,
    }),
    queryFn: () =>
      fineApi.searchFines({
        status: fineStatusFilter,
        cardNumber: fineCardFilter,
        page: finesPage,
        size: 10,
      }),
    enabled: activeTab === 'FINES',
  });

  const fineJobsTableQuery = useQuery({
    queryKey: queryKeys.fineJobLogs(fineJobsPage),
    queryFn: () => fineApi.getJobLogs(fineJobsPage, 10),
    enabled: activeTab === 'FINE_JOBS',
  });

  const notifTableQuery = useQuery({
    queryKey: queryKeys.notificationLogs({ page: notifLogsPage, size: 10 }),
    queryFn: () => notificationApi.getLogs({ page: notifLogsPage, size: 10 }),
    enabled: activeTab === 'NOTIF_LOGS',
  });

  function refreshAll() {
    void queryClient.invalidateQueries({ queryKey: ['fines'] });
    void queryClient.invalidateQueries({ queryKey: ['notifications'] });
    toast.info('Đã làm mới trạng thái các tiến trình ngầm.');
  }

  const triggerOverdueMutation = useMutation({
    mutationFn: () => fineApi.triggerOverdueScan(),
    onSuccess: (log) => {
      toast.success(
        `Quét quá hạn hoàn tất (${log.durationMs}ms): Đã quét ${log.scannedCount} phiếu, xử lý ${log.affectedCount} trường hợp.`,
      );
      void queryClient.invalidateQueries({ queryKey: ['fines'] });
      void queryClient.invalidateQueries({ queryKey: ['patrons'] });
      void queryClient.invalidateQueries({ queryKey: ['notifications'] });
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  const triggerReminderMutation = useMutation({
    mutationFn: () => notificationApi.triggerDueReminders(),
    onSuccess: (res) => {
      toast.success(
        `Nhắc hạn hoàn tất (${res.durationMs}ms): Quét ${res.scannedCount} phiếu, gửi ${res.sentCount} thông báo (bỏ qua ${res.skippedCount}, lỗi ${res.failedCount}).`,
      );
      void queryClient.invalidateQueries({ queryKey: ['notifications'] });
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  const fineJobStatus = fineJobStatusQuery.data;
  const lastFineRun = fineJobStatus?.lastExecution ?? dashboardStatsQuery.data?.lastScanJob;
  const lastNotifRun = notifJobLogsQuery.data?.items?.[0];
  const stats = dashboardStatsQuery.data;

  function handleExportFinesCsv() {
    const items = finesTableQuery.data?.items ?? [];
    if (items.length === 0) {
      toast.info('Không có bản ghi phạt để xuất.');
      return;
    }
    exportCsvFile(
      'pandora-overdue-fines-audit.csv',
      ['Fine ID', 'Mã thẻ', 'Độc giả', 'Tên sách', 'Mã bản sao', 'Hạn trả', 'Ngày trễ', 'Tiền phạt', 'Trạng thái'],
      items.map((f) => [
        f.id,
        f.cardNumber,
        f.patronName,
        f.bookTitle,
        f.copyBarcode,
        f.dueDate,
        f.daysLate,
        f.amount,
        f.status,
      ]),
    );
    toast.success(`Đã xuất ${items.length} dòng nhật ký phạt.`);
  }

  return (
    <div className="space-y-6">
      {/* Header giống Ảnh 6 */}
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-[11px] font-bold tracking-wider text-blue-700 uppercase">
            Hệ Thống Quản Lý Thư Viện / Tiến Trình Hệ Thống
          </p>
          <h1 className="text-2xl font-extrabold tracking-tight text-slate-900">
            GIÁM SÁT TÁC VỤ NGẦM (BACKGROUND JOBS)
          </h1>
          <p className="mt-0.5 text-sm text-slate-500">
            Tự động rà soát phiếu mượn quá hạn, tính toán tiền phạt lũy kế, khóa thẻ vi phạm và phân phối email nhắc hạn.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={refreshAll}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-4 py-2.5 text-xs font-bold text-slate-700 shadow-2xs transition hover:bg-slate-50"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Làm mới trạng thái
          </button>
          <button
            type="button"
            disabled={triggerOverdueMutation.isPending}
            onClick={() => triggerOverdueMutation.mutate()}
            className="inline-flex items-center gap-1.5 rounded-xl bg-blue-700 px-4 py-2.5 text-xs font-bold text-white shadow-sm transition hover:bg-blue-800 disabled:opacity-60"
          >
            <Zap className="h-4 w-4" />
            {triggerOverdueMutation.isPending
              ? 'Đang chạy quét quá hạn...'
              : 'Kích hoạt chạy quét thủ công (Trigger Run Now)'}
          </button>
        </div>
      </div>

      {/* Banner Trạng thái các Service thực tế (bỏ RFID Mesh Broker & Database Janitor ảo) */}
      <div className="flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-emerald-200 bg-white p-4 shadow-sm">
        <div className="flex items-center gap-3">
          <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-2xl bg-emerald-50 text-emerald-600 ring-1 ring-emerald-200">
            <ShieldCheck className="h-6 w-6" />
          </div>
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <p className="text-sm font-extrabold text-slate-900">
                Các Tiến Trình Tự Động Đang Hoạt Động
              </p>
              <Badge variant="emerald">S4 & S5 READY</Badge>
            </div>
            <p className="mt-0.5 text-xs text-slate-500">
              Theo dõi trực tiếp Fine Cron Engine (Port 8084) và Notification Dispatcher (Port 8085).
            </p>
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <div className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs">
            <p className="text-[11px] text-slate-500">Fine Cron Engine (S4)</p>
            <p className="font-bold text-emerald-700">
              ● {fineJobStatus?.running ? 'Đang chạy quét' : 'Sẵn sàng'}
            </p>
          </div>
          <div className="rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs">
            <p className="text-[11px] text-slate-500">Notification Dispatcher (S5)</p>
            <p className="font-bold text-emerald-700">
              ● {notifJobLogsQuery.isError ? 'Mất kết nối' : 'Sẵn sàng'}
            </p>
          </div>
          <a
            href={MAILPIT_URL}
            target="_blank"
            rel="noreferrer"
            className="inline-flex items-center gap-1.5 rounded-xl border border-blue-200 bg-blue-50 px-3.5 py-2.5 text-xs font-bold text-blue-700 transition hover:bg-blue-100"
          >
            <Mail className="h-3.5 w-3.5" />
            Mở Mailpit Xem Email
            <ExternalLink className="h-3 w-3" />
          </a>
        </div>
      </div>

      {/* 3 Thẻ KPI chính khớp Ảnh 6 với 100% dữ liệu thật */}
      <div className="grid gap-5 lg:grid-cols-3">
        {/* Card 1: OVERDUE & FINE SCANNER */}
        <div className="flex flex-col justify-between rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
          <div>
            <div className="flex items-start justify-between gap-2">
              <div className="flex items-center gap-2.5">
                <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-blue-50 text-blue-700">
                  <Clock className="h-5 w-5" />
                </div>
                <div>
                  <h2 className="text-xs font-extrabold tracking-wider text-slate-900 uppercase">
                    Overdue & Fine Scanner
                  </h2>
                  <p className="text-[11px] text-slate-400">
                    {fineJobStatus?.jobName || 'overdue-fine-scan'}
                  </p>
                </div>
              </div>
              <Badge
                variant={
                  lastFineRun?.status === 'FAILED'
                    ? 'rose'
                    : lastFineRun?.status === 'PARTIAL_SUCCESS'
                      ? 'amber'
                      : 'emerald'
                }
                dot
              >
                {lastFineRun?.status || 'Chưa chạy'}
              </Badge>
            </div>

            <div className="mt-4 space-y-2 rounded-xl bg-slate-50 p-3.5 text-xs">
              <div className="flex justify-between">
                <span className="text-slate-500">Chạy lần cuối:</span>
                <span className="font-bold text-slate-900 tabular-nums">
                  {lastFineRun ? formatDateTime(lastFineRun.executedAt) : 'Chưa có lượt chạy'}
                </span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-500">Đã quét / Xử lý:</span>
                <span className="font-extrabold text-blue-700 tabular-nums">
                  {lastFineRun?.scannedCount ?? 0} phiếu · {lastFineRun?.affectedCount ?? 0} xử lý
                </span>
              </div>
            </div>

            <div className="mt-3 space-y-1.5 text-xs text-slate-600">
              <div className="flex justify-between">
                <span>Lịch Cron ({fineJobStatus?.timezone || 'Asia/Ho_Chi_Minh'}):</span>
                <span className="font-mono font-bold text-slate-800">
                  {fineJobStatus?.cronExpression || '0 0 0 * * *'}
                </span>
              </div>
              <div className="flex justify-between">
                <span>Thời lượng quét:</span>
                <span className="font-semibold text-slate-800 tabular-nums">
                  {lastFineRun ? `${lastFineRun.durationMs} ms` : '—'}
                </span>
              </div>
            </div>
          </div>

          <button
            type="button"
            disabled={triggerOverdueMutation.isPending}
            onClick={() => triggerOverdueMutation.mutate()}
            className="mt-4 inline-flex w-full items-center justify-center gap-1.5 rounded-xl bg-blue-50 px-4 py-2.5 text-xs font-bold text-blue-700 transition hover:bg-blue-700 hover:text-white disabled:opacity-50"
          >
            <Play className="h-3.5 w-3.5" />
            {triggerOverdueMutation.isPending ? 'Đang quét...' : 'Chạy lại Scanner quá hạn'}
          </button>
        </div>

        {/* Card 2: NOTIFICATION DISPATCHER */}
        <div className="flex flex-col justify-between rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
          <div>
            <div className="flex items-start justify-between gap-2">
              <div className="flex items-center gap-2.5">
                <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-indigo-50 text-indigo-700">
                  <BellRing className="h-5 w-5" />
                </div>
                <div>
                  <h2 className="text-xs font-extrabold tracking-wider text-slate-900 uppercase">
                    Notification Dispatcher
                  </h2>
                  <p className="text-[11px] text-slate-400">Batch Service: S5 Mailer & In-App</p>
                </div>
              </div>
              <Badge
                variant={lastNotifRun?.status === 'FAILED' ? 'rose' : 'blue'}
                dot
              >
                {lastNotifRun?.status || 'Sẵn sàng'}
              </Badge>
            </div>

            <div className="mt-4 space-y-2 rounded-xl bg-slate-50 p-3.5 text-xs">
              <div className="flex justify-between">
                <span className="text-slate-500">Tổng nhật ký thông báo:</span>
                <span className="font-extrabold text-slate-900 tabular-nums">
                  {notifSummaryLogsQuery.data?.totalElements ?? 0} bản ghi
                </span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-500">Lần chạy nhắc hạn gần nhất:</span>
                <span className="font-bold text-emerald-700 tabular-nums">
                  {lastNotifRun
                    ? `${lastNotifRun.affectedCount}/${lastNotifRun.scannedCount} đã gửi`
                    : 'Chưa chạy'}
                </span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-500">Thời điểm gần nhất:</span>
                <span className="font-semibold text-slate-700 tabular-nums">
                  {lastNotifRun ? formatDateTime(lastNotifRun.executedAt) : '—'}
                </span>
              </div>
            </div>
          </div>

          <button
            type="button"
            disabled={triggerReminderMutation.isPending}
            onClick={() => triggerReminderMutation.mutate()}
            className="mt-4 inline-flex w-full items-center justify-center gap-1.5 rounded-xl bg-indigo-50 px-4 py-2.5 text-xs font-bold text-indigo-700 transition hover:bg-indigo-700 hover:text-white disabled:opacity-50"
          >
            <BellRing className="h-3.5 w-3.5" />
            {triggerReminderMutation.isPending
              ? 'Đang gửi nhắc hạn...'
              : 'Chạy job nhắc hạn (còn 2 ngày)'}
          </button>
        </div>

        {/* Card 3: TỔNG HỢP TIỀN PHẠT (Dữ liệu thực từ S4 DashboardStats) */}
        <div className="flex flex-col justify-between rounded-2xl border border-slate-200/80 bg-white p-5 shadow-sm">
          <div>
            <div className="flex items-start justify-between gap-2">
              <div className="flex items-center gap-2.5">
                <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-emerald-50 text-emerald-700">
                  <Wallet className="h-5 w-5" />
                </div>
                <div>
                  <h2 className="text-xs font-extrabold tracking-wider text-slate-900 uppercase">
                    Tổng Hợp Tiền Phạt Hệ Thống
                  </h2>
                  <p className="text-[11px] text-slate-400">Số liệu thời gian thực từ S4</p>
                </div>
              </div>
              <Badge variant="rose">
                {stats?.unpaidFineCount ?? 0} chưa nộp
              </Badge>
            </div>

            <div className="mt-4 rounded-xl bg-slate-50 p-3.5">
              <p className="text-[11px] font-semibold text-slate-500">Tổng tiền phạt chưa thu:</p>
              <p className="mt-0.5 text-2xl font-extrabold text-blue-700 tabular-nums">
                {formatVnd(stats?.totalUnpaidAmount ?? 0)}
              </p>
              <div className="mt-2.5 flex flex-wrap items-center justify-between gap-2 border-t border-slate-200/80 pt-2 text-xs tabular-nums">
                <span className="text-slate-600">
                  Đã thu hôm nay:{' '}
                  <strong className="text-emerald-700">
                    {formatVnd(stats?.totalCollectedToday ?? 0)}
                  </strong>
                </span>
                <span className="text-slate-600">
                  Tổng đã thu:{' '}
                  <strong className="text-slate-900">
                    {formatVnd(stats?.totalCollectedAllTime ?? 0)}
                  </strong>
                </span>
              </div>
            </div>

            <div className="mt-2.5 flex items-center justify-between rounded-xl bg-rose-50 px-3 py-2 text-xs font-bold text-rose-700 tabular-nums">
              <span>Độc giả đang nợ phạt / Miễn phạt:</span>
              <span>
                {stats?.delinquentPatronCount ?? 0} độc giả · {stats?.waivedFineCount ?? 0} miễn
              </span>
            </div>
          </div>

          <Link
            to="/admin/patrons"
            className="mt-4 inline-flex w-full items-center justify-center gap-1.5 rounded-xl border border-slate-200 bg-white px-4 py-2.5 text-xs font-bold text-slate-700 transition hover:bg-slate-50"
          >
            Mở Quầy Thu Ngân & Sổ Cái Phạt
          </Link>
        </div>
      </div>

      {/* Bảng Nhật Ký Kiểm Toán (3 Tab dữ liệu thật từ S4 & S5) */}
      <section className="overflow-hidden rounded-2xl border border-slate-200/80 bg-white shadow-sm">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-4">
          <div>
            <h2 className="text-sm font-extrabold text-slate-900 uppercase">
              Nhật ký xử lý quá hạn & Tác vụ hệ thống (Audit Logs)
            </h2>
            <p className="mt-0.5 text-xs text-slate-500">
              Tra cứu trực tiếp bản ghi phạt phát sinh, lịch sử chạy Cron Job và nhật ký phân phối Email/In-App.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-1.5">
            {[
              { id: 'FINES' as const, label: 'Danh sách phạt phát sinh' },
              { id: 'FINE_JOBS' as const, label: 'Lịch sử chạy Job S4' },
              { id: 'NOTIF_LOGS' as const, label: 'Nhật ký Email / In-App S5' },
            ].map((tab) => (
              <button
                key={tab.id}
                type="button"
                onClick={() => setActiveTab(tab.id)}
                className={cn(
                  'rounded-xl px-3.5 py-2 text-xs font-bold transition',
                  activeTab === tab.id
                    ? 'bg-blue-700 text-white shadow-xs'
                    : 'bg-slate-100 text-slate-600 hover:bg-slate-200',
                )}
              >
                {tab.label}
              </button>
            ))}
          </div>
        </div>

        {/* Tab 1: Danh sách phạt phát sinh (khớp cấu trúc cột Ảnh 6) */}
        {activeTab === 'FINES' && (
          <>
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 bg-slate-50/50 px-5 py-3">
              <div className="relative min-w-[220px] flex-1 max-w-sm">
                <Search className="pointer-events-none absolute top-1/2 left-3 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
                <input
                  type="text"
                  value={fineCardFilter}
                  onChange={(e) => {
                    setFineCardFilter(e.target.value);
                    setFinesPage(0);
                  }}
                  placeholder="Lọc theo mã thẻ (PDR-2026-...)"
                  className="w-full rounded-xl border border-slate-200 bg-white py-1.5 pr-3 pl-8 font-mono text-xs focus:border-blue-600 focus:outline-none"
                />
              </div>

              <div className="flex items-center gap-2">
                <select
                  value={fineStatusFilter}
                  onChange={(e) => {
                    setFineStatusFilter(e.target.value as FineStatus | '');
                    setFinesPage(0);
                  }}
                  className="rounded-xl border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700"
                >
                  <option value="">Trạng thái: Tất cả</option>
                  <option value="UNPAID">Chưa thanh toán</option>
                  <option value="PAID">Đã thanh toán</option>
                  <option value="WAIVED">Đã miễn phạt</option>
                </select>
                <button
                  type="button"
                  onClick={handleExportFinesCsv}
                  className="inline-flex items-center gap-1 rounded-xl border border-slate-200 bg-white px-3 py-1.5 text-xs font-bold text-slate-700 hover:bg-slate-100"
                >
                  <Download className="h-3.5 w-3.5" />
                  Xuất CSV
                </button>
              </div>
            </div>

            {finesTableQuery.isLoading ? (
              <LoadingRows rows={4} />
            ) : finesTableQuery.isError ? (
              <div className="p-4">
                <ErrorAlert error={finesTableQuery.error} />
              </div>
            ) : !finesTableQuery.data || finesTableQuery.data.items.length === 0 ? (
              <div className="p-4">
                <EmptyState title="Chưa có khoản phạt nào khớp bộ lọc" />
              </div>
            ) : (
              <>
                <div className="overflow-x-auto">
                  <table className="w-full min-w-[780px] text-left text-sm">
                    <thead>
                      <tr className="border-b border-slate-100 text-[11px] font-bold tracking-wider text-slate-400 uppercase">
                        <th className="px-4 py-3">Cập nhật</th>
                        <th className="px-3 py-3">Mã thẻ</th>
                        <th className="px-3 py-3">Độc giả & Sách</th>
                        <th className="px-3 py-3">Quá hạn</th>
                        <th className="px-3 py-3">Tiền phạt</th>
                        <th className="px-3 py-3">Trạng thái</th>
                        <th className="px-4 py-3 text-right">Xử lý</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {finesTableQuery.data.items.map((f) => (
                        <tr key={f.id} className="hover:bg-slate-50/70">
                          <td className="px-4 py-3 text-xs text-slate-500 tabular-nums">
                            {formatTimeOnly(f.lastCalculatedAt || f.updatedAt)}
                            <p className="text-[10px] text-slate-400">
                              Hạn: {formatDate(f.dueDate)}
                            </p>
                          </td>
                          <td className="px-3 py-3 font-mono text-xs font-bold text-blue-700">
                            {f.cardNumber}
                          </td>
                          <td className="px-3 py-3">
                            <p className="text-xs font-bold text-slate-900">{f.patronName}</p>
                            <p className="text-xs text-slate-500">
                              {f.bookTitle} ({f.copyBarcode})
                            </p>
                          </td>
                          <td className="px-3 py-3">
                            <Badge variant={f.daysLate >= 4 ? 'rose' : 'amber'}>
                              {f.daysLate} ngày
                            </Badge>
                          </td>
                          <td className="px-3 py-3 text-xs font-extrabold text-rose-600 tabular-nums">
                            +{formatVnd(f.amount)}
                          </td>
                          <td className="px-3 py-3">
                            <Badge
                              variant={
                                f.status === 'PAID'
                                  ? 'emerald'
                                  : f.status === 'WAIVED'
                                    ? 'indigo'
                                    : 'rose'
                              }
                            >
                              {f.status === 'PAID'
                                ? 'Đã thanh toán'
                                : f.status === 'WAIVED'
                                  ? 'Đã miễn phạt'
                                  : 'Chưa nộp / Khóa thẻ'}
                            </Badge>
                          </td>
                          <td className="px-4 py-3 text-right">
                            <Link
                              to={`/admin/patrons?focusPatronId=${f.patronId}`}
                              className="text-xs font-bold text-blue-700 hover:underline"
                            >
                              [Thu ngân]
                            </Link>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <Pagination
                  page={finesTableQuery.data.page}
                  totalPages={finesTableQuery.data.totalPages}
                  totalElements={finesTableQuery.data.totalElements}
                  size={finesTableQuery.data.size}
                  onPageChange={setFinesPage}
                />
              </>
            )}
          </>
        )}

        {/* Tab 2: Lịch sử chạy Job S4 */}
        {activeTab === 'FINE_JOBS' &&
          (fineJobsTableQuery.isLoading ? (
            <LoadingRows rows={4} />
          ) : fineJobsTableQuery.isError ? (
            <div className="p-4">
              <ErrorAlert error={fineJobsTableQuery.error} />
            </div>
          ) : !fineJobsTableQuery.data || fineJobsTableQuery.data.items.length === 0 ? (
            <div className="p-4">
              <EmptyState title="Chưa có lịch sử chạy Job Quét Quá Hạn" />
            </div>
          ) : (
            <>
              <div className="overflow-x-auto">
                <table className="w-full min-w-[700px] text-left text-sm">
                  <thead>
                    <tr className="border-b border-slate-100 text-[11px] font-bold tracking-wider text-slate-400 uppercase">
                      <th className="px-4 py-3">Thời điểm</th>
                      <th className="px-3 py-3">Loại kích hoạt</th>
                      <th className="px-3 py-3">Đã quét</th>
                      <th className="px-3 py-3">Số ca xử lý</th>
                      <th className="px-3 py-3">Thời lượng</th>
                      <th className="px-3 py-3">Kết quả</th>
                      <th className="px-4 py-3">Ghi chú</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 text-xs">
                    {fineJobsTableQuery.data.items.map((log) => (
                      <tr key={log.id} className="hover:bg-slate-50/70">
                        <td className="px-4 py-3 font-medium text-slate-800 tabular-nums">
                          {formatDateTime(log.executedAt)}
                        </td>
                        <td className="px-3 py-3">
                          <Badge variant={log.triggerType === 'MANUAL' ? 'indigo' : 'slate'}>
                            {log.triggerType === 'MANUAL' ? 'Thủ công' : 'Lịch 00:00'}
                          </Badge>
                        </td>
                        <td className="px-3 py-3 font-bold tabular-nums">{log.scannedCount}</td>
                        <td className="px-3 py-3 font-bold text-blue-700 tabular-nums">
                          {log.affectedCount}
                        </td>
                        <td className="px-3 py-3 tabular-nums">{log.durationMs} ms</td>
                        <td className="px-3 py-3">
                          <Badge
                            variant={
                              log.status === 'SUCCESS'
                                ? 'emerald'
                                : log.status === 'PARTIAL_SUCCESS'
                                  ? 'amber'
                                  : 'rose'
                            }
                          >
                            {log.status}
                          </Badge>
                        </td>
                        <td className="px-4 py-3 text-slate-600">{log.message || '—'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <Pagination
                page={fineJobsTableQuery.data.page}
                totalPages={fineJobsTableQuery.data.totalPages}
                totalElements={fineJobsTableQuery.data.totalElements}
                size={fineJobsTableQuery.data.size}
                onPageChange={setFineJobsPage}
              />
            </>
          ))}

        {/* Tab 3: Nhật ký phân phối Email / In-App S5 */}
        {activeTab === 'NOTIF_LOGS' &&
          (notifTableQuery.isLoading ? (
            <LoadingRows rows={4} />
          ) : notifTableQuery.isError ? (
            <div className="p-4">
              <ErrorAlert error={notifTableQuery.error} />
            </div>
          ) : !notifTableQuery.data || notifTableQuery.data.items.length === 0 ? (
            <div className="p-4">
              <EmptyState title="Chưa có nhật ký gửi thông báo" />
            </div>
          ) : (
            <>
              <div className="overflow-x-auto">
                <table className="w-full min-w-[760px] text-left text-sm">
                  <thead>
                    <tr className="border-b border-slate-100 text-[11px] font-bold tracking-wider text-slate-400 uppercase">
                      <th className="px-4 py-3">Thời gian</th>
                      <th className="px-3 py-3">Người nhận</th>
                      <th className="px-3 py-3">Loại</th>
                      <th className="px-3 py-3">Kênh</th>
                      <th className="px-3 py-3">Tiêu đề</th>
                      <th className="px-4 py-3">Trạng thái</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 text-xs">
                    {notifTableQuery.data.items.map((n) => (
                      <tr key={n.id} className="hover:bg-slate-50/70">
                        <td className="px-4 py-3 text-slate-500 tabular-nums">
                          {formatDateTime(n.sentAt || n.createdAt)}
                        </td>
                        <td className="px-3 py-3">
                          <p className="font-semibold text-slate-800">Patron #{n.patronId}</p>
                          <p className="text-[11px] text-slate-500">{n.recipientEmail || 'In-App'}</p>
                        </td>
                        <td className="px-3 py-3">
                          <Badge variant="blue">{n.type}</Badge>
                        </td>
                        <td className="px-3 py-3 font-semibold text-slate-600">{n.channel}</td>
                        <td className="px-3 py-3 max-w-xs truncate font-medium text-slate-900">
                          {n.title}
                        </td>
                        <td className="px-4 py-3">
                          <Badge
                            variant={
                              n.status === 'SENT'
                                ? 'emerald'
                                : n.status === 'FAILED'
                                  ? 'rose'
                                  : 'amber'
                            }
                            dot
                          >
                            {n.status}
                          </Badge>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
              <Pagination
                page={notifTableQuery.data.page}
                totalPages={notifTableQuery.data.totalPages}
                totalElements={notifTableQuery.data.totalElements}
                size={notifTableQuery.data.size}
                onPageChange={setNotifLogsPage}
              />
            </>
          ))}

        {/* Thanh chân trang kích hoạt nhanh khớp Ảnh 6 */}
        <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 bg-slate-50/70 px-5 py-3.5 text-xs text-slate-600">
          <span className="inline-flex items-center gap-1.5">
            <CheckCircle2 className="h-4 w-4 text-blue-600" />
            Bạn có thể kích hoạt tiến trình rà soát quá hạn hoặc nhắc hạn ngay lập tức mà không cần chờ lịch 00:00 hằng ngày.
          </span>
          <button
            type="button"
            disabled={triggerOverdueMutation.isPending}
            onClick={() => triggerOverdueMutation.mutate()}
            className="inline-flex items-center gap-1.5 rounded-xl bg-blue-700 px-4 py-2 text-xs font-bold text-white shadow-xs hover:bg-blue-800 disabled:opacity-60"
          >
            <Zap className="h-3.5 w-3.5" />
            Kích hoạt chạy quét thủ công
          </button>
        </div>
      </section>
    </div>
  );
}
