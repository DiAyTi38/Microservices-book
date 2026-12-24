import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { ArrowLeft, BookCheck, ReceiptText } from 'lucide-react';
import { Link } from 'react-router-dom';
import { borrowingApi } from '@/api/borrowing.api';
import { fineApi } from '@/api/fine.api';
import { Badge } from '@/components/ui/Badge';
import { Pagination } from '@/components/ui/Pagination';
import { EmptyState, ErrorAlert, LoadingRows } from '@/components/ui/States';
import { useAuth } from '@/features/auth/AuthContext';
import { cn, formatDate, formatDateTime, formatVnd } from '@/lib/formatters';
import { queryKeys } from '@/lib/query-keys';

export function ReaderHistoryPage() {
  const { session } = useAuth();
  const patronId = session?.userId ?? 0;

  const [tab, setTab] = useState<'RETURNED' | 'ACTIVE' | 'LOST' | 'FINES'>('RETURNED');
  const [page, setPage] = useState(0);

  const loansQuery = useQuery({
    queryKey: queryKeys.patronLoans(patronId, tab === 'FINES' ? 'RETURNED' : tab, page),
    queryFn: () =>
      borrowingApi.getPatronLoans(patronId, {
        status: tab === 'ACTIVE' ? 'ACTIVE' : tab === 'LOST' ? 'LOST' : 'RETURNED',
        page,
        size: 10,
      }),
    enabled: Boolean(patronId) && tab !== 'FINES',
  });

  const finesQuery = useQuery({
    queryKey: queryKeys.patronFines(patronId),
    queryFn: () => fineApi.getPatronFines(patronId),
    enabled: Boolean(patronId) && tab === 'FINES',
  });

  return (
    <div className="mx-auto max-w-3xl space-y-5">
      <div className="flex items-center justify-between gap-3">
        <div>
          <Link
            to="/reader/account"
            className="mb-1 inline-flex items-center gap-1 text-xs font-semibold text-blue-700 hover:underline"
          >
            <ArrowLeft className="h-3.5 w-3.5" />
            Quay lại Thẻ & Tài khoản
          </Link>
          <h1 className="text-2xl font-extrabold text-slate-900">Phiếu mượn & Lịch sử phạt</h1>
        </div>
      </div>

      {/* Tabs */}
      <div className="flex gap-2 rounded-2xl border border-slate-200 bg-white p-1.5">
        {[
          { id: 'RETURNED' as const, label: 'Lịch sử đã trả' },
          { id: 'ACTIVE' as const, label: 'Đang mượn' },
          { id: 'LOST' as const, label: 'Báo mất' },
          { id: 'FINES' as const, label: 'Sổ tiền phạt' },
        ].map((item) => (
          <button
            key={item.id}
            type="button"
            onClick={() => {
              setTab(item.id);
              setPage(0);
            }}
            className={cn(
              'flex-1 rounded-xl px-3 py-2 text-xs font-bold transition',
              tab === item.id
                ? 'bg-blue-700 text-white shadow-sm'
                : 'text-slate-600 hover:bg-slate-100',
            )}
          >
            {item.label}
          </button>
        ))}
      </div>

      {tab !== 'FINES' ? (
        loansQuery.isLoading ? (
          <div className="rounded-2xl bg-white ring-1 ring-slate-200">
            <LoadingRows rows={4} />
          </div>
        ) : loansQuery.isError ? (
          <ErrorAlert error={loansQuery.error} onRetry={() => void loansQuery.refetch()} />
        ) : !loansQuery.data || loansQuery.data.items.length === 0 ? (
          <EmptyState
            icon={<BookCheck className="h-6 w-6" />}
            title={
              tab === 'RETURNED'
                ? 'Chưa có lịch sử trả sách'
                : tab === 'LOST'
                  ? 'Không có phiếu báo mất sách'
                  : 'Không có phiếu mượn đang hoạt động'
            }
          />
        ) : (
          <div className="overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
            <div className="divide-y divide-slate-100">
              {loansQuery.data.items.map((loan) => (
                <div key={loan.id} className="flex flex-wrap items-center justify-between gap-3 p-4">
                  <div>
                    <p className="font-bold text-slate-900">{loan.bookTitle}</p>
                    <p className="mt-0.5 text-xs text-slate-500 tabular-nums">
                      Mã bản sao: <span className="font-mono font-semibold">{loan.copyBarcode}</span> · Mượn:{' '}
                      {formatDate(loan.loanDate)} · Hạn: {formatDate(loan.dueDate)}
                    </p>
                    {loan.returnedAt && (
                      <p
                        className={cn(
                          'mt-0.5 text-xs tabular-nums',
                          loan.status === 'LOST' ? 'text-rose-700' : 'text-emerald-700',
                        )}
                      >
                        {loan.status === 'LOST' ? 'Đã báo mất lúc: ' : 'Đã trả lúc: '}
                        {formatDateTime(loan.returnedAt)}
                      </p>
                    )}
                  </div>
                  <div className="text-right">
                    <Badge
                      variant={
                        loan.status === 'RETURNED'
                          ? 'emerald'
                          : loan.status === 'LOST' || loan.effectiveState === 'OVERDUE'
                            ? 'rose'
                            : loan.effectiveState === 'GRACE'
                              ? 'amber'
                              : 'blue'
                      }
                    >
                      {loan.status === 'RETURNED'
                        ? 'Đã trả'
                        : loan.status === 'LOST'
                          ? 'Báo mất'
                          : loan.effectiveState === 'OVERDUE'
                            ? `Quá hạn ${loan.daysLate} ngày`
                            : loan.effectiveState === 'GRACE'
                              ? `Ân hạn (${loan.daysLate} ngày)`
                              : 'Đang mượn'}
                    </Badge>
                    <p className="mt-1 text-[11px] text-slate-400 tabular-nums">
                      Gia hạn: {loan.renewalCount}/{loan.maxRenewals}
                    </p>
                  </div>
                </div>
              ))}
            </div>
            <Pagination
              page={loansQuery.data.page}
              totalPages={loansQuery.data.totalPages}
              totalElements={loansQuery.data.totalElements}
              size={loansQuery.data.size}
              onPageChange={setPage}
            />
          </div>
        )
      ) : finesQuery.isLoading ? (
        <div className="rounded-2xl bg-white ring-1 ring-slate-200">
          <LoadingRows rows={3} />
        </div>
      ) : finesQuery.isError ? (
        <ErrorAlert error={finesQuery.error} onRetry={() => void finesQuery.refetch()} />
      ) : !finesQuery.data || finesQuery.data.length === 0 ? (
        <EmptyState
          icon={<ReceiptText className="h-6 w-6" />}
          title="Không có khoản phạt nào"
          description="Lịch sử mượn trả của bạn hoàn toàn sạch phí phạt."
        />
      ) : (
        <div className="space-y-3">
          {finesQuery.data.map((fine) => {
            const isLostBook = fine.fineType === 'LOST_BOOK';
            const replacementFee = fine.replacementFee ?? 0;
            const overduePart = Math.max(0, fine.amount - replacementFee);
            return (
              <div
                key={fine.id}
                className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white p-4 shadow-sm"
              >
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <p className="font-bold text-slate-900">{fine.bookTitle}</p>
                    {isLostBook && <Badge variant="rose">Mất sách</Badge>}
                  </div>
                  <p className="mt-0.5 text-xs text-slate-500 tabular-nums">
                    Mã bản sao: <span className="font-mono">{fine.copyBarcode}</span> · Hạn trả:{' '}
                    {formatDate(fine.dueDate)}
                    {isLostBook ? (
                      <>
                        {' '}· Đền sách {formatVnd(replacementFee)}
                        {overduePart > 0 ? ` + Trễ ${fine.daysLate} ngày (${formatVnd(overduePart)})` : ''}
                      </>
                    ) : (
                      <>
                        {' '}· Trễ {fine.daysLate} ngày ({formatVnd(fine.dailyRate)}/ngày)
                      </>
                    )}
                  </p>
                  <p className="mt-0.5 text-xs text-slate-500">
                    {fine.returnedDate
                      ? isLostBook
                        ? `Đã chốt báo mất ngày ${formatDate(fine.returnedDate)}`
                        : `Đã trả sách ngày ${formatDate(fine.returnedDate)}`
                      : 'Chưa trả sách — cần trả hoặc báo mất tại Quầy Lưu Hành trước khi đóng phạt'}
                  </p>
                </div>
                <div className="text-right">
                  <p className="text-base font-extrabold text-slate-900 tabular-nums">
                    {formatVnd(fine.amount)}
                  </p>
                  <Badge
                    variant={
                      fine.status === 'PAID'
                        ? 'emerald'
                        : fine.status === 'WAIVED'
                          ? 'indigo'
                          : 'rose'
                    }
                  >
                    {fine.status === 'PAID'
                      ? 'Đã thanh toán'
                      : fine.status === 'WAIVED'
                        ? 'Được miễn phạt'
                        : 'Chưa thanh toán'}
                  </Badge>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
