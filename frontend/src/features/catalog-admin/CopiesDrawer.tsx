import { useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus, Printer } from 'lucide-react';
import { toast } from 'sonner';
import { catalogApi } from '@/api/catalog.api';
import { Badge } from '@/components/ui/Badge';
import { BarcodeDisplay } from '@/components/ui/BarcodeDisplay';
import { Drawer } from '@/components/ui/Modal';
import { ErrorAlert, LoadingRows } from '@/components/ui/States';
import { extractApiError } from '@/lib/error-mapper';
import { formatDate } from '@/lib/formatters';
import { queryKeys } from '@/lib/query-keys';
import type { BookResponse, CopyStatus } from '@/types/catalog';

const STATUS_LABELS: Record<CopyStatus, { label: string; variant: 'emerald' | 'blue' | 'amber' | 'slate' | 'rose' }> = {
  AVAILABLE: { label: 'Sẵn sàng', variant: 'emerald' },
  BORROWED: { label: 'Đang mượn', variant: 'blue' },
  HELD: { label: 'Tạm giữ', variant: 'amber' },
  MAINTENANCE: { label: 'Bảo trì', variant: 'slate' },
  LOST: { label: 'Báo mất', variant: 'rose' },
};

export function CopiesDrawer({
  book,
  onClose,
}: {
  book: BookResponse | null;
  onClose: () => void;
}) {
  const queryClient = useQueryClient();
  const [barcode, setBarcode] = useState('');
  const [shelfLocation, setShelfLocation] = useState('');
  const [conditionNote, setConditionNote] = useState('');

  const copiesQuery = useQuery({
    queryKey: queryKeys.bookCopies(book?.id ?? 0),
    queryFn: () => catalogApi.getBookCopies(book!.id),
    enabled: Boolean(book?.id),
  });

  const addCopyMutation = useMutation({
    mutationFn: () =>
      catalogApi.addCopyToBook(book!.id, {
        barcode: barcode.trim(),
        shelfLocation: shelfLocation.trim() || book?.shelfLocation,
        conditionNote: conditionNote.trim() || undefined,
      }),
    onSuccess: (created) => {
      toast.success(`Đã nhập bản sao ${created.barcode}`);
      setBarcode('');
      setConditionNote('');
      void queryClient.invalidateQueries({ queryKey: queryKeys.bookCopies(book!.id) });
      void queryClient.invalidateQueries({ queryKey: ['books'] });
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  const statusMutation = useMutation({
    mutationFn: (vars: { barcode: string; expected: CopyStatus; next: CopyStatus }) =>
      catalogApi.updateCopyStatus(vars.barcode, {
        expectedCurrentStatus: vars.expected,
        newStatus: vars.next,
      }),
    onSuccess: (updated) => {
      toast.success(`Đã cập nhật ${updated.barcode} → ${STATUS_LABELS[updated.status].label}`);
      void queryClient.invalidateQueries({ queryKey: queryKeys.bookCopies(book!.id) });
      void queryClient.invalidateQueries({ queryKey: ['books'] });
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  function handleAddCopy(e: FormEvent) {
    e.preventDefault();
    if (!barcode.trim()) {
      toast.error('Vui lòng nhập mã vạch bản sao mới (ví dụ: BC-0099).');
      return;
    }
    addCopyMutation.mutate();
  }

  return (
    <Drawer
      open={Boolean(book)}
      onClose={onClose}
      title={book ? `Bản sao vật lý — ${book.title}` : 'Quản lý bản sao'}
      subtitle={book ? `ISBN: ${book.isbn} · Kệ mặc định: ${book.shelfLocation}` : undefined}
      widthClass="max-w-2xl"
    >
      {book && (
        <div className="space-y-5">
          {/* Form nhập bản sao mới */}
          <form
            onSubmit={handleAddCopy}
            className="rounded-2xl border border-blue-100 bg-blue-50/50 p-4"
          >
            <p className="mb-2.5 text-xs font-bold text-blue-900 uppercase">
              Nhập thêm bản sao vật lý mới
            </p>
            <div className="grid gap-2.5 sm:grid-cols-3">
              <input
                type="text"
                required
                value={barcode}
                onChange={(e) => setBarcode(e.target.value)}
                placeholder="Mã vạch (VD: BC-0099)"
                className="rounded-xl border border-slate-200 bg-white px-3 py-2 font-mono text-xs focus:border-blue-600 focus:outline-none"
              />
              <input
                type="text"
                value={shelfLocation}
                onChange={(e) => setShelfLocation(e.target.value)}
                placeholder={book.shelfLocation}
                className="rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs focus:border-blue-600 focus:outline-none"
              />
              <input
                type="text"
                value={conditionNote}
                onChange={(e) => setConditionNote(e.target.value)}
                placeholder="Ghi chú tình trạng (Mới...)"
                className="rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs focus:border-blue-600 focus:outline-none"
              />
            </div>
            <div className="mt-3 flex justify-end">
              <button
                type="submit"
                disabled={addCopyMutation.isPending}
                className="inline-flex items-center gap-1.5 rounded-xl bg-blue-700 px-4 py-2 text-xs font-bold text-white hover:bg-blue-800 disabled:opacity-60"
              >
                <Plus className="h-3.5 w-3.5" />
                {addCopyMutation.isPending ? 'Đang nhập...' : 'Thêm bản sao'}
              </button>
            </div>
          </form>

          {/* Danh sách bản sao */}
          <div className="flex items-center justify-between">
            <h3 className="text-xs font-bold tracking-wider text-slate-500 uppercase">
              Danh sách bản sao ({copiesQuery.data?.length ?? 0})
            </h3>
            <button
              type="button"
              onClick={() => window.print()}
              className="no-print inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              <Printer className="h-3.5 w-3.5" />
              In tem mã vạch
            </button>
          </div>

          {copiesQuery.isLoading ? (
            <LoadingRows rows={3} />
          ) : copiesQuery.isError ? (
            <ErrorAlert error={copiesQuery.error} />
          ) : (
            <div className="space-y-2.5">
              {(copiesQuery.data ?? []).map((copy) => {
                const meta = STATUS_LABELS[copy.status];
                const isLockedByCirculation = copy.status === 'BORROWED';
                return (
                  <div
                    key={copy.copyId}
                    className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-slate-200 bg-white p-3.5"
                  >
                    <div className="flex items-center gap-3">
                      <div className="hidden rounded-lg border border-slate-100 bg-slate-50 p-1 sm:block">
                        <BarcodeDisplay
                          value={copy.barcode}
                          height={28}
                          width={1.1}
                          fontSize={10}
                          displayValue={false}
                        />
                      </div>
                      <div>
                        <div className="flex items-center gap-2">
                          <span className="font-mono text-sm font-extrabold text-slate-900">
                            {copy.barcode}
                          </span>
                          <Badge variant={meta.variant} dot>
                            {meta.label}
                          </Badge>
                        </div>
                        <p className="mt-0.5 text-xs text-slate-500">
                          {copy.shelfLocation}
                          {copy.acquiredDate ? ` · Nhập: ${formatDate(copy.acquiredDate)}` : ''}
                          {copy.conditionNote ? ` · ${copy.conditionNote}` : ''}
                        </p>
                      </div>
                    </div>

                    <div className="no-print flex items-center gap-2">
                      {isLockedByCirculation ? (
                        <span className="text-[11px] font-medium text-slate-400">
                          Trả tại Quầy Lưu Hành
                        </span>
                      ) : (
                        <select
                          aria-label={`Đổi trạng thái ${copy.barcode}`}
                          value={copy.status}
                          disabled={statusMutation.isPending}
                          onChange={(e) => {
                            const next = e.target.value as CopyStatus;
                            if (next !== copy.status) {
                              statusMutation.mutate({
                                barcode: copy.barcode,
                                expected: copy.status,
                                next,
                              });
                            }
                          }}
                          className="rounded-lg border border-slate-200 bg-slate-50 px-2.5 py-1.5 text-xs font-semibold text-slate-700 focus:border-blue-600 focus:outline-none"
                        >
                          <option value="AVAILABLE">Sẵn sàng</option>
                          {copy.status === 'HELD' && (
                            <option value="HELD" disabled>
                              Tạm giữ (ngừng hỗ trợ)
                            </option>
                          )}
                          <option value="MAINTENANCE">Bảo trì</option>
                          <option value="LOST">Báo mất</option>
                        </select>
                      )}
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}
    </Drawer>
  );
}
