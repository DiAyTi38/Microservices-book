import { useEffect, useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import {
  ArrowRight,
  BookOpenCheck,
  Filter,
  MapPin,
  Search,
  Sparkles,
  X,
} from 'lucide-react';
import { catalogApi } from '@/api/catalog.api';
import { Badge } from '@/components/ui/Badge';
import { BookCover } from '@/components/ui/BookCover';
import { Pagination } from '@/components/ui/Pagination';
import { EmptyState, ErrorAlert, LoadingRows } from '@/components/ui/States';
import { cn } from '@/lib/formatters';
import { queryKeys } from '@/lib/query-keys';
import { BookDetailDrawer } from './BookDetailDrawer';

export function ReaderCatalogPage() {
  const [searchInput, setSearchInput] = useState('');
  const [debouncedKeyword, setDebouncedKeyword] = useState('');
  const [selectedCategoryId, setSelectedCategoryId] = useState<number | null>(null);
  const [availableOnly, setAvailableOnly] = useState(false);
  const [page, setPage] = useState(0);
  const [activeBookId, setActiveBookId] = useState<number | null>(null);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setDebouncedKeyword(searchInput.trim());
      setPage(0);
    }, 300);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  const categoriesQuery = useQuery({
    queryKey: queryKeys.categories,
    queryFn: () => catalogApi.listCategories(),
    staleTime: 5 * 60_000,
  });

  const featuredQuery = useQuery({
    queryKey: queryKeys.booksFeatured,
    queryFn: () => catalogApi.searchBooks({ featured: true, page: 0, size: 3 }),
    staleTime: 60_000,
  });

  const booksParams = {
    keyword: debouncedKeyword,
    categoryId: selectedCategoryId,
    availableOnly,
    page,
    size: 10,
    sortBy: 'id',
    sortDir: 'asc' as const,
  };

  const booksQuery = useQuery({
    queryKey: queryKeys.booksSearch(booksParams),
    queryFn: () => catalogApi.searchBooks(booksParams),
  });

  const featuredBook = featuredQuery.data?.items?.[0];
  const isFiltering = Boolean(debouncedKeyword || selectedCategoryId || availableOnly);

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      {/* Tiêu đề & Thanh tìm kiếm giống Ảnh 1 */}
      <section className="space-y-4">
        <div className="flex items-end justify-between gap-3">
          <div>
            <p className="text-[11px] font-bold tracking-widest text-blue-700 uppercase">
              Pandora Library
            </p>
            <h1 className="text-2xl font-extrabold tracking-tight text-slate-900 sm:text-3xl">
              Khám phá Kho Sách
            </h1>
          </div>
          <button
            type="button"
            onClick={() => {
              setAvailableOnly((prev) => !prev);
              setPage(0);
            }}
            className={cn(
              'inline-flex items-center gap-1.5 rounded-xl border px-3 py-2 text-xs font-semibold transition',
              availableOnly
                ? 'border-emerald-600 bg-emerald-50 text-emerald-800'
                : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50',
            )}
          >
            <Filter className="h-3.5 w-3.5" />
            {availableOnly ? 'Đang lọc: Còn trên kệ' : 'Chỉ hiện còn sách'}
          </button>
        </div>

        {/* Ô tìm kiếm */}
        <div className="relative">
          <Search className="pointer-events-none absolute top-1/2 left-4 h-4 w-4 -translate-y-1/2 text-slate-400" />
          <input
            type="text"
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
            placeholder="Tìm tên sách, tác giả, ISBN, mã DDC hoặc vị trí kệ..."
            className="w-full rounded-2xl border border-slate-200 bg-white py-3.5 pr-11 pl-11 text-sm text-slate-900 shadow-sm transition placeholder:text-slate-400 focus:border-blue-600 focus:ring-4 focus:ring-blue-600/10 focus:outline-none"
          />
          {searchInput && (
            <button
              type="button"
              onClick={() => setSearchInput('')}
              aria-label="Xóa từ khóa"
              className="absolute top-1/2 right-3.5 -translate-y-1/2 rounded-full p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
            >
              <X className="h-4 w-4" />
            </button>
          )}
        </div>

        {/* Dải thẻ lọc danh mục ngang */}
        <div className="flex gap-2 overflow-x-auto pb-1 no-scrollbar">
          <button
            type="button"
            onClick={() => {
              setSelectedCategoryId(null);
              setPage(0);
            }}
            className={cn(
              'shrink-0 rounded-full px-4 py-2 text-xs font-bold transition',
              selectedCategoryId === null
                ? 'bg-blue-700 text-white shadow-sm shadow-blue-700/25'
                : 'border border-slate-200 bg-white text-slate-700 hover:bg-slate-100',
            )}
          >
            Tất cả
          </button>
          {(categoriesQuery.data ?? []).map((cat) => (
            <button
              key={cat.id}
              type="button"
              onClick={() => {
                setSelectedCategoryId(cat.id);
                setPage(0);
              }}
              className={cn(
                'shrink-0 rounded-full px-4 py-2 text-xs font-semibold transition',
                selectedCategoryId === cat.id
                  ? 'bg-blue-700 text-white shadow-sm shadow-blue-700/25'
                  : 'border border-slate-200 bg-white text-slate-700 hover:bg-slate-100',
              )}
            >
              {cat.name}
            </button>
          ))}
        </div>
      </section>

      {/* Sách nổi bật trong tuần — Hero Card xanh dương theo Ảnh 1 */}
      {!isFiltering && featuredBook && (
        <section className="space-y-3">
          <div className="flex items-center justify-between">
            <h2 className="flex items-center gap-1.5 text-xs font-extrabold tracking-wider text-slate-500 uppercase">
              <Sparkles className="h-3.5 w-3.5 text-blue-600" />
              Sách nổi bật trong tuần
            </h2>
            <button
              type="button"
              onClick={() => setActiveBookId(featuredBook.id)}
              className="inline-flex items-center gap-1 text-xs font-bold text-blue-700 hover:underline"
            >
              Chi tiết <ArrowRight className="h-3.5 w-3.5" />
            </button>
          </div>

          <div className="overflow-hidden rounded-3xl bg-gradient-to-br from-[#1d4ed8] via-[#1e40af] to-[#1e3a8a] p-5 text-white shadow-xl shadow-blue-900/20">
            <div className="flex flex-col gap-5 sm:flex-row sm:items-center">
              <BookCover
                title={featuredBook.title}
                author={featuredBook.authorName}
                coverImageUrl={featuredBook.coverImageUrl}
                size="lg"
                className="mx-auto sm:mx-0"
              />

              <div className="flex flex-1 flex-col justify-between space-y-3">
                <div>
                  <span className="inline-flex items-center gap-1.5 rounded-full bg-white/15 px-3 py-1 text-xs font-semibold text-emerald-200 ring-1 ring-white/20">
                    <span
                      className={cn(
                        'h-2 w-2 rounded-full',
                        featuredBook.availableCopies > 0 ? 'bg-emerald-400' : 'bg-amber-400',
                      )}
                    />
                    {featuredBook.availableCopies > 0
                      ? `${featuredBook.availableCopies} bản có sẵn trên kệ`
                      : 'Hiện hết bản rảnh trên kệ'}
                  </span>

                  <h3 className="mt-2.5 text-xl font-extrabold leading-tight">
                    {featuredBook.title}
                  </h3>
                  <p className="mt-1 text-sm text-blue-100">{featuredBook.authorName}</p>
                </div>

                <div className="flex items-center gap-2 rounded-xl bg-white/12 px-3.5 py-2.5 text-xs text-blue-50 backdrop-blur-xs">
                  <MapPin className="h-4 w-4 shrink-0 text-blue-200" />
                  <span>
                    {featuredBook.shelfLocation} · Mã DDC{' '}
                    <strong className="font-mono">{featuredBook.ddcCode}</strong>
                  </span>
                </div>

                <button
                  type="button"
                  onClick={() => setActiveBookId(featuredBook.id)}
                  className="inline-flex w-full items-center justify-center gap-2 rounded-2xl bg-emerald-500 px-4 py-3 text-sm font-bold text-white shadow-lg shadow-emerald-950/20 transition hover:bg-emerald-600"
                >
                  <BookOpenCheck className="h-4 w-4" />
                  Xem vị trí kệ & Tình trạng bản sao
                </button>
              </div>
            </div>
          </div>
        </section>
      )}

      {/* Danh sách đầu sách */}
      <section className="space-y-3">
        <div className="flex items-center justify-between">
          <h2 className="text-xs font-extrabold tracking-wider text-slate-500 uppercase">
            {isFiltering ? 'Kết quả tìm kiếm' : 'Danh mục kho sách'}
          </h2>
          <span className="text-xs font-semibold text-slate-500 tabular-nums">
            {booksQuery.data ? `${booksQuery.data.totalElements} đầu sách` : ''}
          </span>
        </div>

        {booksQuery.isLoading ? (
          <div className="rounded-2xl bg-white shadow-sm ring-1 ring-slate-200/80">
            <LoadingRows rows={5} />
          </div>
        ) : booksQuery.isError ? (
          <ErrorAlert error={booksQuery.error} onRetry={() => void booksQuery.refetch()} />
        ) : !booksQuery.data || booksQuery.data.items.length === 0 ? (
          <EmptyState
            title="Không tìm thấy đầu sách phù hợp"
            description="Thử tìm theo tên sách khác, mã ISBN hoặc xóa bộ lọc danh mục đang chọn."
            action={
              isFiltering ? (
                <button
                  type="button"
                  onClick={() => {
                    setSearchInput('');
                    setSelectedCategoryId(null);
                    setAvailableOnly(false);
                  }}
                  className="rounded-xl bg-blue-700 px-4 py-2 text-xs font-bold text-white hover:bg-blue-800"
                >
                  Đặt lại bộ lọc
                </button>
              ) : undefined
            }
          />
        ) : (
          <div className="space-y-3">
            {booksQuery.data.items.map((book) => {
              const isAvailable = book.availableCopies > 0;
              return (
                <article
                  key={book.id}
                  onClick={() => setActiveBookId(book.id)}
                  className="group flex cursor-pointer items-start gap-4 rounded-2xl border border-slate-200/80 bg-white p-4 shadow-sm transition hover:border-blue-300 hover:shadow-md"
                >
                  <BookCover
                    title={book.title}
                    author={book.authorName}
                    coverImageUrl={book.coverImageUrl}
                    size="md"
                  />

                  <div className="min-w-0 flex-1">
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <h3 className="truncate text-base font-bold text-slate-900 group-hover:text-blue-700">
                          {book.title}
                        </h3>
                        <p className="truncate text-xs font-medium text-slate-500">
                          {book.authorName} · {book.categoryName}
                        </p>
                      </div>
                      <Badge variant={isAvailable ? 'emerald' : 'amber'}>
                        {isAvailable ? 'Sẵn sàng' : 'Hết trên kệ'}
                      </Badge>
                    </div>

                    <p className="mt-2 flex items-center gap-1.5 text-xs text-slate-600">
                      <MapPin className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                      <span className="truncate">{book.shelfLocation}</span>
                    </p>

                    <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-slate-100 pt-2.5">
                      <span className="text-xs font-medium text-slate-500 tabular-nums">
                        <strong className="text-slate-800">{book.availableCopies}</strong> bản rảnh ·{' '}
                        {book.borrowedCopies} đang mượn
                        {book.heldCopies > 0 ? ` · ${book.heldCopies} tạm giữ` : ''}
                      </span>

                      <span className="rounded-lg bg-blue-50 px-3 py-1 text-xs font-bold text-blue-700 transition group-hover:bg-blue-700 group-hover:text-white">
                        Xem bản sao
                      </span>
                    </div>
                  </div>
                </article>
              );
            })}

            <div className="overflow-hidden rounded-2xl border border-slate-200/80 bg-white">
              <Pagination
                page={booksQuery.data.page}
                totalPages={booksQuery.data.totalPages}
                totalElements={booksQuery.data.totalElements}
                size={booksQuery.data.size}
                onPageChange={setPage}
              />
            </div>
          </div>
        )}
      </section>

      <BookDetailDrawer bookId={activeBookId} onClose={() => setActiveBookId(null)} />
    </div>
  );
}
