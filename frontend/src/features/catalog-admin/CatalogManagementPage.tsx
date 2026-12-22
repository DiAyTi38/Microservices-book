import { useEffect, useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Download,
  Edit3,
  Layers,
  MapPin,
  Plus,
  Printer,
  RotateCcw,
  Search,
  Trash2,
} from 'lucide-react';
import { toast } from 'sonner';
import { catalogApi } from '@/api/catalog.api';
import { Badge } from '@/components/ui/Badge';
import { BarcodeDisplay } from '@/components/ui/BarcodeDisplay';
import { BookCover } from '@/components/ui/BookCover';
import { Modal } from '@/components/ui/Modal';
import { Pagination } from '@/components/ui/Pagination';
import { EmptyState, ErrorAlert, LoadingRows } from '@/components/ui/States';
import { extractApiError } from '@/lib/error-mapper';
import { exportCsvFile } from '@/lib/formatters';
import { queryKeys } from '@/lib/query-keys';
import type { BookCopyResponse, BookResponse } from '@/types/catalog';
import { BookFormModal } from './BookFormModal';
import { CopiesDrawer } from './CopiesDrawer';

export function CatalogManagementPage() {
  const queryClient = useQueryClient();

  const [searchInput, setSearchInput] = useState('');
  const [debouncedKeyword, setDebouncedKeyword] = useState('');
  const [categoryId, setCategoryId] = useState<number | null>(null);
  const [availableOnly, setAvailableOnly] = useState(false);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(10);

  const [selectedBookIds, setSelectedBookIds] = useState<number[]>([]);
  const [formOpen, setFormOpen] = useState(false);
  const [editingBook, setEditingBook] = useState<BookResponse | null>(null);
  const [copiesBook, setCopiesBook] = useState<BookResponse | null>(null);

  const [printOpen, setPrintOpen] = useState(false);
  const [printCopies, setPrintCopies] = useState<BookCopyResponse[]>([]);
  const [loadingPrint, setLoadingPrint] = useState(false);

  useEffect(() => {
    const t = window.setTimeout(() => {
      setDebouncedKeyword(searchInput.trim());
      setPage(0);
    }, 300);
    return () => window.clearTimeout(t);
  }, [searchInput]);

  const statsQuery = useQuery({
    queryKey: queryKeys.booksStats,
    queryFn: () => catalogApi.getCatalogStats(),
  });

  const categoriesQuery = useQuery({
    queryKey: queryKeys.categories,
    queryFn: () => catalogApi.listCategories(),
    staleTime: 5 * 60_000,
  });

  const searchParams = {
    keyword: debouncedKeyword,
    categoryId,
    availableOnly,
    page,
    size,
    sortBy: 'id',
    sortDir: 'asc' as const,
  };

  const booksQuery = useQuery({
    queryKey: queryKeys.booksSearch(searchParams),
    queryFn: () => catalogApi.searchBooks(searchParams),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: number) => catalogApi.deleteBook(id),
    onSuccess: () => {
      toast.success('Đã xóa đầu sách khỏi danh mục.');
      void queryClient.invalidateQueries({ queryKey: ['books'] });
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  function toggleSelect(id: number) {
    setSelectedBookIds((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id],
    );
  }

  function handleExportCsv() {
    const items = booksQuery.data?.items ?? [];
    if (items.length === 0) {
      toast.info('Không có dữ liệu để xuất CSV.');
      return;
    }
    exportCsvFile(
      'pandora-catalog-holdings.csv',
      ['ID', 'ISBN', 'Tên sách', 'Tác giả', 'DDC', 'Danh mục', 'Vị trí kệ', 'Tổng bản', 'Sẵn có', 'Đang mượn'],
      items.map((b) => [
        b.id,
        b.isbn,
        b.title,
        b.authorName,
        b.ddcCode,
        b.categoryName,
        b.shelfLocation,
        b.totalCopies,
        b.availableCopies,
        b.borrowedCopies,
      ]),
    );
    toast.success(`Đã xuất ${items.length} đầu sách ra CSV.`);
  }

  async function handleBatchPrint() {
    const targetIds =
      selectedBookIds.length > 0
        ? selectedBookIds
        : (booksQuery.data?.items ?? []).slice(0, 5).map((b) => b.id);

    if (targetIds.length === 0) {
      toast.info('Chưa có đầu sách nào để in tem mã vạch.');
      return;
    }

    setLoadingPrint(true);
    setPrintOpen(true);
    try {
      const results = await Promise.all(targetIds.map((id) => catalogApi.getBookCopies(id)));
      setPrintCopies(results.flat());
    } catch (err) {
      toast.error(extractApiError(err).message);
      setPrintOpen(false);
    } finally {
      setLoadingPrint(false);
    }
  }

  const stats = statsQuery.data;
  const books = booksQuery.data?.items ?? [];

  return (
    <div className="space-y-5">
      {/* Header giống Ảnh 5 */}
      <div className="flex flex-wrap items-start justify-between gap-4">
        <div>
          <p className="text-[11px] font-bold tracking-wider text-blue-700 uppercase">
            ILS Core / Kho Tài Nguyên / Danh Mục
          </p>
          <div className="mt-0.5 flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-extrabold tracking-tight text-slate-900">
              Quản lý Danh mục & Tồn kho Sách
            </h1>
            {stats && (
              <Badge variant="blue" className="tabular-nums">
                {stats.totalTitles} đầu sách · {stats.totalCopies} bản sao
              </Badge>
            )}
          </div>
          <p className="mt-1 text-sm text-slate-500">
            Quản lý đầu sách thư mục, điều phối kho bản sao vật lý và in tem mã vạch định danh.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={handleExportCsv}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3.5 py-2.5 text-xs font-bold text-slate-700 shadow-2xs transition hover:bg-slate-50"
          >
            <Download className="h-3.5 w-3.5" />
            Xuất CSV
          </button>
          <button
            type="button"
            onClick={() => void handleBatchPrint()}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3.5 py-2.5 text-xs font-bold text-slate-700 shadow-2xs transition hover:bg-slate-50"
          >
            <Printer className="h-3.5 w-3.5" />
            In tem mã vạch {selectedBookIds.length > 0 ? `(${selectedBookIds.length})` : ''}
          </button>
          <button
            type="button"
            onClick={() => {
              setEditingBook(null);
              setFormOpen(true);
            }}
            className="inline-flex items-center gap-1.5 rounded-xl bg-blue-700 px-4 py-2.5 text-xs font-bold text-white shadow-sm transition hover:bg-blue-800"
          >
            <Plus className="h-4 w-4" />
            Thêm đầu sách mới
          </button>
        </div>
      </div>

      {/* Thanh thống kê tồn kho thực từ S2 (thay cho thanh trạng thái RFID giả) */}
      {stats && (
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
          {[
            { label: 'Tổng đầu sách', value: stats.totalTitles, tone: 'text-slate-900' },
            { label: 'Tổng bản sao', value: stats.totalCopies, tone: 'text-blue-700' },
            { label: 'Sẵn trên kệ', value: stats.availableCopies, tone: 'text-emerald-700' },
            { label: 'Đang được mượn', value: stats.borrowedCopies, tone: 'text-amber-700' },
            { label: 'Tạm giữ / Bảo trì', value: stats.heldCopies + stats.maintenanceCopies, tone: 'text-slate-700' },
            { label: 'Hết sách trên kệ', value: stats.outOfStockTitles, tone: 'text-rose-700' },
          ].map((kpi) => (
            <div
              key={kpi.label}
              className="rounded-2xl border border-slate-200/80 bg-white px-4 py-3 shadow-2xs"
            >
              <p className="text-[11px] font-semibold text-slate-500">{kpi.label}</p>
              <p className={`mt-1 text-xl font-extrabold tabular-nums ${kpi.tone}`}>{kpi.value}</p>
            </div>
          ))}
        </div>
      )}

      {/* Thanh tìm kiếm & bộ lọc giống Ảnh 5 */}
      <div className="space-y-3 rounded-2xl border border-slate-200/80 bg-white p-4 shadow-sm">
        <div className="flex flex-col gap-2.5 sm:flex-row">
          <div className="relative flex-1">
            <Search className="pointer-events-none absolute top-1/2 left-3.5 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="text"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder="Tìm theo Tên sách, Tác giả, ISBN, mã DDC hoặc vị trí kệ..."
              className="w-full rounded-xl border border-slate-200 bg-slate-50/70 py-2.5 pr-4 pl-10 text-sm focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-600/15 focus:outline-none"
            />
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <select
              value={categoryId ?? ''}
              onChange={(e) => {
                setCategoryId(e.target.value ? Number(e.target.value) : null);
                setPage(0);
              }}
              className="rounded-xl border border-slate-200 bg-white px-3 py-2.5 text-xs font-semibold text-slate-700"
            >
              <option value="">Tất cả danh mục</option>
              {(categoriesQuery.data ?? []).map((cat) => (
                <option key={cat.id} value={cat.id}>
                  {cat.name}
                </option>
              ))}
            </select>

            <select
              value={availableOnly ? 'AVAILABLE' : 'ALL'}
              onChange={(e) => {
                setAvailableOnly(e.target.value === 'AVAILABLE');
                setPage(0);
              }}
              className="rounded-xl border border-slate-200 bg-white px-3 py-2.5 text-xs font-semibold text-slate-700"
            >
              <option value="ALL">Mọi trạng thái kho</option>
              <option value="AVAILABLE">Chỉ đầu sách còn bản rảnh</option>
            </select>

            <button
              type="button"
              onClick={() => {
                setSearchInput('');
                setCategoryId(null);
                setAvailableOnly(false);
                setPage(0);
              }}
              className="inline-flex items-center gap-1 rounded-xl border border-slate-200 px-3 py-2.5 text-xs font-semibold text-slate-600 hover:bg-slate-50"
            >
              <RotateCcw className="h-3.5 w-3.5" />
              Đặt lại
            </button>
          </div>
        </div>
      </div>

      {/* Bảng Holdings Master List giống Ảnh 5 */}
      <div className="overflow-hidden rounded-2xl border border-slate-200/80 bg-white shadow-sm">
        <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 px-5 py-3.5">
          <div className="flex items-center gap-2">
            <h2 className="text-sm font-extrabold text-slate-900">Danh sách đầu sách trong kho</h2>
            {booksQuery.data && (
              <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-600 tabular-nums">
                {booksQuery.data.totalElements} đầu sách
              </span>
            )}
          </div>
          <div className="flex items-center gap-2 text-xs text-slate-500">
            <span>Hiển thị:</span>
            <select
              value={size}
              onChange={(e) => {
                setSize(Number(e.target.value));
                setPage(0);
              }}
              className="rounded-lg border border-slate-200 bg-white px-2 py-1 text-xs font-semibold"
            >
              <option value={5}>5 dòng</option>
              <option value={10}>10 dòng</option>
              <option value={20}>20 dòng</option>
            </select>
          </div>
        </div>

        {booksQuery.isLoading ? (
          <LoadingRows rows={5} />
        ) : booksQuery.isError ? (
          <div className="p-4">
            <ErrorAlert error={booksQuery.error} onRetry={() => void booksQuery.refetch()} />
          </div>
        ) : books.length === 0 ? (
          <div className="p-4">
            <EmptyState title="Không tìm thấy đầu sách nào trong kho" />
          </div>
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="w-full min-w-[960px] text-left text-sm">
                <thead>
                  <tr className="border-b border-slate-100 bg-slate-50/60 text-[11px] font-bold tracking-wider text-slate-400 uppercase">
                    <th className="w-10 px-4 py-3">
                      <input
                        type="checkbox"
                        aria-label="Chọn tất cả trang này"
                        checked={books.length > 0 && books.every((b) => selectedBookIds.includes(b.id))}
                        onChange={(e) => {
                          if (e.target.checked) {
                            setSelectedBookIds(books.map((b) => b.id));
                          } else {
                            setSelectedBookIds([]);
                          }
                        }}
                        className="h-4 w-4 rounded border-slate-300"
                      />
                    </th>
                    <th className="px-3 py-3">ISBN</th>
                    <th className="px-3 py-3">Đầu sách</th>
                    <th className="px-3 py-3">Tác giả</th>
                    <th className="px-3 py-3">DDC / Danh mục</th>
                    <th className="px-3 py-3">Vị trí kệ</th>
                    <th className="px-3 py-3 text-center">Tổng bản</th>
                    <th className="px-3 py-3 text-center">Sẵn có</th>
                    <th className="px-3 py-3">Trạng thái</th>
                    <th className="px-4 py-3 text-right">Thao tác</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {books.map((book) => {
                    const statusBadge =
                      book.availableCopies === 0
                        ? { label: 'Hết trên kệ', variant: 'rose' as const }
                        : book.availableCopies === 1
                          ? { label: 'Nhu cầu cao', variant: 'amber' as const }
                          : { label: 'Sẵn sàng', variant: 'emerald' as const };
                    return (
                      <tr key={book.id} className="hover:bg-slate-50/70">
                        <td className="px-4 py-3.5">
                          <input
                            type="checkbox"
                            checked={selectedBookIds.includes(book.id)}
                            onChange={() => toggleSelect(book.id)}
                            className="h-4 w-4 rounded border-slate-300"
                          />
                        </td>
                        <td className="px-3 py-3.5 font-mono text-xs font-semibold text-blue-700">
                          {book.isbn}
                        </td>
                        <td className="px-3 py-3.5">
                          <div className="flex items-center gap-3">
                            <BookCover
                              title={book.title}
                              author={book.authorName}
                              coverImageUrl={book.coverImageUrl}
                              size="sm"
                            />
                            <div className="min-w-0 max-w-[240px]">
                              <p className="truncate font-bold text-slate-900">{book.title}</p>
                              {book.subtitle && (
                                <p className="truncate text-xs text-slate-500">{book.subtitle}</p>
                              )}
                            </div>
                          </div>
                        </td>
                        <td className="px-3 py-3.5 text-xs font-medium text-slate-700">
                          {book.authorName}
                        </td>
                        <td className="px-3 py-3.5">
                          <span className="inline-block rounded-md bg-blue-50 px-2 py-0.5 font-mono text-[11px] font-bold text-blue-800">
                            {book.ddcCode}
                          </span>
                          <p className="mt-0.5 text-[11px] text-slate-500">{book.categoryName}</p>
                        </td>
                        <td className="px-3 py-3.5 text-xs text-slate-600">
                          <span className="inline-flex items-center gap-1">
                            <MapPin className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                            {book.shelfLocation}
                          </span>
                        </td>
                        <td className="px-3 py-3.5 text-center font-bold text-slate-900 tabular-nums">
                          {book.totalCopies}
                        </td>
                        <td className="px-3 py-3.5 text-center font-extrabold text-emerald-700 tabular-nums">
                          {book.availableCopies}
                        </td>
                        <td className="px-3 py-3.5">
                          <Badge variant={statusBadge.variant} dot>
                            {statusBadge.label}
                          </Badge>
                        </td>
                        <td className="px-4 py-3.5 text-right">
                          <div className="inline-flex items-center gap-1.5">
                            <button
                              type="button"
                              onClick={() => setCopiesBook(book)}
                              className="inline-flex items-center gap-1 rounded-lg border border-blue-200 bg-blue-50 px-2.5 py-1.5 text-xs font-bold text-blue-700 transition hover:bg-blue-700 hover:text-white"
                            >
                              <Layers className="h-3.5 w-3.5" />
                              Bản sao ({book.totalCopies})
                            </button>
                            <button
                              type="button"
                              onClick={() => {
                                setEditingBook(book);
                                setFormOpen(true);
                              }}
                              title="Chỉnh sửa đầu sách"
                              className="rounded-lg p-1.5 text-slate-500 transition hover:bg-slate-100 hover:text-blue-700"
                            >
                              <Edit3 className="h-4 w-4" />
                            </button>
                            <button
                              type="button"
                              disabled={deleteMutation.isPending}
                              onClick={() => {
                                if (window.confirm(`Xác nhận xóa đầu sách "${book.title}"?`)) {
                                  deleteMutation.mutate(book.id);
                                }
                              }}
                              title="Xóa đầu sách"
                              className="rounded-lg p-1.5 text-slate-500 transition hover:bg-rose-50 hover:text-rose-600"
                            >
                              <Trash2 className="h-4 w-4" />
                            </button>
                          </div>
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
            {booksQuery.data && (
              <Pagination
                page={booksQuery.data.page}
                totalPages={booksQuery.data.totalPages}
                totalElements={booksQuery.data.totalElements}
                size={booksQuery.data.size}
                onPageChange={setPage}
              />
            )}
          </>
        )}
      </div>

      {/* Modal Thêm / Sửa đầu sách */}
      <BookFormModal open={formOpen} editingBook={editingBook} onClose={() => setFormOpen(false)} />

      {/* Drawer Quản lý bản sao */}
      <CopiesDrawer book={copiesBook} onClose={() => setCopiesBook(null)} />

      {/* Modal In tem mã vạch hàng loạt */}
      <Modal
        open={printOpen}
        onClose={() => setPrintOpen(false)}
        title="In tem mã vạch bản sao sách"
        subtitle={`Tổng cộng ${printCopies.length} tem bản sao sẵn sàng in`}
        size="xl"
      >
        {loadingPrint ? (
          <LoadingRows rows={3} />
        ) : (
          <div className="space-y-4">
            <div className="no-print flex justify-end">
              <button
                type="button"
                onClick={() => window.print()}
                className="inline-flex items-center gap-1.5 rounded-xl bg-blue-700 px-4 py-2 text-xs font-bold text-white hover:bg-blue-800"
              >
                <Printer className="h-4 w-4" />
                In ngay
              </button>
            </div>
            <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
              {printCopies.map((copy) => (
                <div
                  key={copy.copyId}
                  className="flex flex-col items-center rounded-xl border border-slate-200 bg-white p-3 text-center"
                >
                  <p className="line-clamp-1 text-xs font-bold text-slate-900">{copy.title}</p>
                  <BarcodeDisplay value={copy.barcode} height={38} width={1.3} fontSize={11} />
                  <p className="text-[10px] text-slate-500">{copy.shelfLocation}</p>
                </div>
              ))}
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
}
