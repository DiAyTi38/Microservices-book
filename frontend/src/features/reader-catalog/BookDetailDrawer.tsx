import { useQuery } from '@tanstack/react-query';
import { BookMarked, Building2, Calendar, Hash, Layers, MapPin, Tag } from 'lucide-react';
import { catalogApi } from '@/api/catalog.api';
import { Badge } from '@/components/ui/Badge';
import { BookCover } from '@/components/ui/BookCover';
import { Drawer } from '@/components/ui/Modal';
import { ErrorAlert, LoadingRows } from '@/components/ui/States';
import { queryKeys } from '@/lib/query-keys';
import type { CopyStatus } from '@/types/catalog';

const COPY_STATUS_VI: Record<CopyStatus, { label: string; variant: 'emerald' | 'blue' | 'amber' | 'rose' | 'slate' }> = {
  AVAILABLE: { label: 'Sẵn sàng trên kệ', variant: 'emerald' },
  BORROWED: { label: 'Đang được mượn', variant: 'blue' },
  HELD: { label: 'Đang tạm giữ', variant: 'amber' },
  MAINTENANCE: { label: 'Bảo trì', variant: 'slate' },
  LOST: { label: 'Báo mất', variant: 'rose' },
};

export function BookDetailDrawer({
  bookId,
  onClose,
}: {
  bookId: number | null;
  onClose: () => void;
}) {
  const bookQuery = useQuery({
    queryKey: queryKeys.bookDetail(bookId ?? 0),
    queryFn: () => catalogApi.getBookById(bookId!),
    enabled: Boolean(bookId),
  });

  const copiesQuery = useQuery({
    queryKey: queryKeys.bookCopies(bookId ?? 0),
    queryFn: () => catalogApi.getBookCopies(bookId!),
    enabled: Boolean(bookId),
  });

  const book = bookQuery.data;

  return (
    <Drawer
      open={Boolean(bookId)}
      onClose={onClose}
      title={book?.title ?? 'Chi tiết đầu sách'}
      subtitle={book?.subtitle ?? undefined}
      widthClass="max-w-xl"
    >
      {bookQuery.isLoading ? (
        <LoadingRows rows={4} />
      ) : bookQuery.isError ? (
        <ErrorAlert error={bookQuery.error} onRetry={() => void bookQuery.refetch()} />
      ) : book ? (
        <div className="space-y-6">
          {/* Header sách */}
          <div className="flex gap-4 rounded-2xl bg-gradient-to-br from-blue-950 via-blue-900 to-indigo-900 p-4 text-white">
            <BookCover
              title={book.title}
              author={book.authorName}
              coverImageUrl={book.coverImageUrl}
              size="lg"
            />
            <div className="flex flex-1 flex-col justify-between">
              <div>
                <div className="flex flex-wrap items-center gap-1.5">
                  <Badge variant={book.availableCopies > 0 ? 'emerald' : 'amber'} dot>
                    {book.availableCopies > 0
                      ? `${book.availableCopies} bản sẵn trên kệ`
                      : 'Tạm hết trên kệ'}
                  </Badge>
                  {book.featured && <Badge variant="indigo">Nổi bật</Badge>}
                </div>
                <h3 className="mt-2 text-lg font-extrabold leading-snug">{book.title}</h3>
                <p className="mt-0.5 text-sm text-blue-100">{book.authorName}</p>
              </div>

              <div className="mt-3 rounded-xl bg-white/10 px-3 py-2 text-xs text-blue-50">
                <div className="flex items-center gap-1.5 font-semibold">
                  <MapPin className="h-3.5 w-3.5 text-amber-300" />
                  <span>{book.shelfLocation}</span>
                </div>
              </div>
            </div>
          </div>

          {/* Thông tin thư mục */}
          <div className="grid grid-cols-2 gap-3 text-xs">
            <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-3">
              <span className="flex items-center gap-1 text-slate-500">
                <Hash className="h-3.5 w-3.5" /> ISBN
              </span>
              <p className="mt-1 font-mono font-bold text-slate-900">{book.isbn}</p>
            </div>
            <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-3">
              <span className="flex items-center gap-1 text-slate-500">
                <Tag className="h-3.5 w-3.5" /> Phân loại DDC & Danh mục
              </span>
              <p className="mt-1 font-bold text-slate-900">
                {book.ddcCode} · {book.categoryName}
              </p>
            </div>
            <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-3">
              <span className="flex items-center gap-1 text-slate-500">
                <Building2 className="h-3.5 w-3.5" /> Nhà xuất bản
              </span>
              <p className="mt-1 font-semibold text-slate-900">{book.publisher || 'Đang cập nhật'}</p>
            </div>
            <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-3">
              <span className="flex items-center gap-1 text-slate-500">
                <Calendar className="h-3.5 w-3.5" /> Năm xuất bản
              </span>
              <p className="mt-1 font-semibold text-slate-900 tabular-nums">
                {book.publishedYear || '—'}
              </p>
            </div>
          </div>

          {/* Mô tả */}
          {book.description && (
            <div>
              <h4 className="mb-1.5 text-xs font-bold tracking-wider text-slate-500 uppercase">
                Giới thiệu nội dung
              </h4>
              <p className="text-sm leading-relaxed text-slate-700">{book.description}</p>
            </div>
          )}

          {/* Ghi chú quy trình mượn theo Spec v1.1 */}
          <div className="rounded-xl border border-blue-200 bg-blue-50/70 px-4 py-3 text-xs leading-relaxed text-blue-900">
            <strong className="font-bold">Hướng dẫn mượn sách (Spec v1.1):</strong> Bạn đọc mang sách
            từ kệ <strong>{book.shelfLocation}</strong> cùng <strong>Thẻ bạn đọc điện tử</strong> đến
            Quầy Lưu Hành để thủ thư quét Check-out. Mỗi bạn đọc được mượn tối đa 5 cuốn (14 ngày/lần,
            gia hạn online tối đa 2 lần).
          </div>

          {/* Danh sách bản sao vật lý */}
          <div>
            <div className="mb-2.5 flex items-center justify-between">
              <h4 className="flex items-center gap-1.5 text-xs font-bold tracking-wider text-slate-500 uppercase">
                <Layers className="h-3.5 w-3.5" />
                Tình trạng bản sao vật lý ({book.totalCopies})
              </h4>
              <span className="text-xs font-medium text-slate-500 tabular-nums">
                {book.availableCopies} rảnh · {book.borrowedCopies} đang mượn
                {book.heldCopies > 0 ? ` · ${book.heldCopies} tạm giữ` : ''}
              </span>
            </div>

            {copiesQuery.isLoading ? (
              <LoadingRows rows={2} />
            ) : copiesQuery.isError ? (
              <ErrorAlert error={copiesQuery.error} />
            ) : (
              <div className="divide-y divide-slate-100 rounded-2xl border border-slate-200 bg-white">
                {(copiesQuery.data ?? []).map((copy) => {
                  const statusMeta = COPY_STATUS_VI[copy.status] ?? {
                    label: copy.status,
                    variant: 'slate' as const,
                  };
                  return (
                    <div
                      key={copy.copyId}
                      className="flex items-center justify-between gap-3 px-4 py-3 text-sm"
                    >
                      <div>
                        <p className="flex items-center gap-2 font-mono font-bold text-slate-900">
                          <BookMarked className="h-3.5 w-3.5 text-blue-700" />
                          {copy.barcode}
                        </p>
                        <p className="mt-0.5 text-xs text-slate-500">
                          {copy.shelfLocation}
                          {copy.conditionNote ? ` · ${copy.conditionNote}` : ''}
                        </p>
                      </div>
                      <Badge variant={statusMeta.variant} dot>
                        {statusMeta.label}
                      </Badge>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        </div>
      ) : null}
    </Drawer>
  );
}
