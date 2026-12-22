import { useEffect, useState, type FormEvent } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Plus } from 'lucide-react';
import { toast } from 'sonner';
import { catalogApi } from '@/api/catalog.api';
import { Modal } from '@/components/ui/Modal';
import { extractApiError } from '@/lib/error-mapper';
import { queryKeys } from '@/lib/query-keys';
import type { BookResponse } from '@/types/catalog';

interface BookFormModalProps {
  open: boolean;
  editingBook: BookResponse | null;
  onClose: () => void;
}

export function BookFormModal({ open, editingBook, onClose }: BookFormModalProps) {
  const queryClient = useQueryClient();

  const [form, setForm] = useState({
    isbn: '',
    title: '',
    subtitle: '',
    authorId: '',
    categoryId: '',
    publisher: '',
    publishedYear: '',
    ddcCode: '',
    shelfLocation: '',
    description: '',
    coverImageUrl: '',
    featured: false,
    initialCopies: '1',
  });

  const [showQuickAuthor, setShowQuickAuthor] = useState(false);
  const [newAuthorName, setNewAuthorName] = useState('');
  const [showQuickCat, setShowQuickCat] = useState(false);
  const [newCatName, setNewCatName] = useState('');
  const [newCatDdc, setNewCatDdc] = useState('');

  const authorsQuery = useQuery({
    queryKey: queryKeys.authors(),
    queryFn: () => catalogApi.listAuthors('', 0, 100),
    enabled: open,
  });

  const categoriesQuery = useQuery({
    queryKey: queryKeys.categories,
    queryFn: () => catalogApi.listCategories(),
    enabled: open,
  });

  useEffect(() => {
    if (!open) return;
    if (editingBook) {
      setForm({
        isbn: editingBook.isbn,
        title: editingBook.title,
        subtitle: editingBook.subtitle || '',
        authorId: String(editingBook.authorId),
        categoryId: String(editingBook.categoryId),
        publisher: editingBook.publisher || '',
        publishedYear: editingBook.publishedYear ? String(editingBook.publishedYear) : '',
        ddcCode: editingBook.ddcCode,
        shelfLocation: editingBook.shelfLocation,
        description: editingBook.description || '',
        coverImageUrl: editingBook.coverImageUrl || '',
        featured: editingBook.featured,
        initialCopies: '0',
      });
    } else {
      setForm({
        isbn: '',
        title: '',
        subtitle: '',
        authorId: authorsQuery.data?.items?.[0] ? String(authorsQuery.data.items[0].id) : '',
        categoryId: categoriesQuery.data?.[0] ? String(categoriesQuery.data[0].id) : '',
        publisher: '',
        publishedYear: String(new Date().getFullYear()),
        ddcCode: '005.1',
        shelfLocation: 'Tầng 2 / Khu CNTT / Kệ 01',
        description: '',
        coverImageUrl: '',
        featured: false,
        initialCopies: '2',
      });
    }
    setShowQuickAuthor(false);
    setShowQuickCat(false);
  }, [open, editingBook, authorsQuery.data, categoriesQuery.data]);

  const createAuthorMutation = useMutation({
    mutationFn: () => catalogApi.createAuthor({ name: newAuthorName.trim() }),
    onSuccess: (author) => {
      toast.success(`Đã thêm tác giả "${author.name}"`);
      setForm((prev) => ({ ...prev, authorId: String(author.id) }));
      setNewAuthorName('');
      setShowQuickAuthor(false);
      void queryClient.invalidateQueries({ queryKey: queryKeys.authors() });
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  const createCatMutation = useMutation({
    mutationFn: () =>
      catalogApi.createCategory({
        name: newCatName.trim(),
        ddcPrefix: newCatDdc.trim() || undefined,
      }),
    onSuccess: (cat) => {
      toast.success(`Đã thêm danh mục "${cat.name}"`);
      setForm((prev) => ({ ...prev, categoryId: String(cat.id) }));
      setNewCatName('');
      setNewCatDdc('');
      setShowQuickCat(false);
      void queryClient.invalidateQueries({ queryKey: queryKeys.categories });
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  const saveMutation = useMutation({
    mutationFn: async () => {
      const payload = {
        isbn: form.isbn.trim(),
        title: form.title.trim(),
        subtitle: form.subtitle.trim() || undefined,
        authorId: Number(form.authorId),
        categoryId: Number(form.categoryId),
        publisher: form.publisher.trim() || undefined,
        publishedYear: form.publishedYear ? Number(form.publishedYear) : undefined,
        ddcCode: form.ddcCode.trim(),
        shelfLocation: form.shelfLocation.trim(),
        description: form.description.trim() || undefined,
        coverImageUrl: form.coverImageUrl.trim() || undefined,
        featured: form.featured,
      };
      if (editingBook) {
        return catalogApi.updateBook(editingBook.id, payload);
      }
      return catalogApi.createBook({
        ...payload,
        initialCopies: Math.max(0, Number(form.initialCopies) || 0),
      });
    },
    onSuccess: (saved) => {
      toast.success(
        editingBook ? `Đã cập nhật "${saved.title}"` : `Đã thêm đầu sách "${saved.title}"`,
      );
      void queryClient.invalidateQueries({ queryKey: ['books'] });
      onClose();
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  function handleSubmit(e: FormEvent) {
    e.preventDefault();
    if (!form.authorId || !form.categoryId) {
      toast.error('Vui lòng chọn Tác giả và Danh mục.');
      return;
    }
    saveMutation.mutate();
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={editingBook ? 'Chỉnh sửa đầu sách' : 'Thêm đầu sách mới vào kho'}
      subtitle={
        editingBook
          ? `Đang cập nhật thông tin thư mục cho ISBN ${editingBook.isbn}`
          : 'Tự động sinh bản sao vật lý (`BC-xxxx`) khi nhập số lượng bản sao ban đầu'
      }
      size="lg"
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        <div className="grid gap-3.5 sm:grid-cols-2">
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">Mã ISBN *</label>
            <input
              type="text"
              required
              value={form.isbn}
              onChange={(e) => setForm({ ...form, isbn: e.target.value })}
              placeholder="978-0134494166"
              className="w-full rounded-xl border border-slate-200 px-3 py-2 font-mono text-sm focus:border-blue-600 focus:outline-none"
            />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">Mã phân loại DDC *</label>
            <input
              type="text"
              required
              value={form.ddcCode}
              onChange={(e) => setForm({ ...form, ddcCode: e.target.value })}
              placeholder="005.1 MAR"
              className="w-full rounded-xl border border-slate-200 px-3 py-2 font-mono text-sm focus:border-blue-600 focus:outline-none"
            />
          </div>
        </div>

        <div>
          <label className="mb-1 block text-xs font-semibold text-slate-700">Tên đầu sách *</label>
          <input
            type="text"
            required
            value={form.title}
            onChange={(e) => setForm({ ...form, title: e.target.value })}
            placeholder="Clean Architecture"
            className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none"
          />
        </div>

        <div>
          <label className="mb-1 block text-xs font-semibold text-slate-700">Phụ đề</label>
          <input
            type="text"
            value={form.subtitle}
            onChange={(e) => setForm({ ...form, subtitle: e.target.value })}
            placeholder="A Craftsman's Guide to Software Structure and Design"
            className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none"
          />
        </div>

        {/* Tác giả + tạo nhanh */}
        <div className="grid gap-3.5 sm:grid-cols-2">
          <div>
            <div className="mb-1 flex items-center justify-between">
              <label className="text-xs font-semibold text-slate-700">Tác giả *</label>
              <button
                type="button"
                onClick={() => setShowQuickAuthor((p) => !p)}
                className="inline-flex items-center gap-0.5 text-[11px] font-bold text-blue-700 hover:underline"
              >
                <Plus className="h-3 w-3" /> Thêm tác giả
              </button>
            </div>
            <select
              required
              value={form.authorId}
              onChange={(e) => setForm({ ...form, authorId: e.target.value })}
              className="w-full rounded-xl border border-slate-200 bg-white px-3 py-2 text-sm focus:border-blue-600 focus:outline-none"
            >
              <option value="">-- Chọn tác giả --</option>
              {(authorsQuery.data?.items ?? []).map((a) => (
                <option key={a.id} value={a.id}>
                  {a.name}
                </option>
              ))}
            </select>
            {showQuickAuthor && (
              <div className="mt-2 flex gap-1.5">
                <input
                  type="text"
                  value={newAuthorName}
                  onChange={(e) => setNewAuthorName(e.target.value)}
                  placeholder="Tên tác giả mới..."
                  className="min-w-0 flex-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs"
                />
                <button
                  type="button"
                  disabled={!newAuthorName.trim() || createAuthorMutation.isPending}
                  onClick={() => createAuthorMutation.mutate()}
                  className="rounded-lg bg-blue-700 px-3 py-1.5 text-xs font-bold text-white"
                >
                  Lưu
                </button>
              </div>
            )}
          </div>

          {/* Danh mục + tạo nhanh */}
          <div>
            <div className="mb-1 flex items-center justify-between">
              <label className="text-xs font-semibold text-slate-700">Danh mục *</label>
              <button
                type="button"
                onClick={() => setShowQuickCat((p) => !p)}
                className="inline-flex items-center gap-0.5 text-[11px] font-bold text-blue-700 hover:underline"
              >
                <Plus className="h-3 w-3" /> Thêm danh mục
              </button>
            </div>
            <select
              required
              value={form.categoryId}
              onChange={(e) => setForm({ ...form, categoryId: e.target.value })}
              className="w-full rounded-xl border border-slate-200 bg-white px-3 py-2 text-sm focus:border-blue-600 focus:outline-none"
            >
              <option value="">-- Chọn danh mục --</option>
              {(categoriesQuery.data ?? []).map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>
            {showQuickCat && (
              <div className="mt-2 flex gap-1.5">
                <input
                  type="text"
                  value={newCatName}
                  onChange={(e) => setNewCatName(e.target.value)}
                  placeholder="Tên danh mục..."
                  className="min-w-0 flex-1 rounded-lg border border-slate-200 px-2.5 py-1.5 text-xs"
                />
                <input
                  type="text"
                  value={newCatDdc}
                  onChange={(e) => setNewCatDdc(e.target.value)}
                  placeholder="DDC"
                  className="w-16 rounded-lg border border-slate-200 px-2 py-1.5 font-mono text-xs"
                />
                <button
                  type="button"
                  disabled={!newCatName.trim() || createCatMutation.isPending}
                  onClick={() => createCatMutation.mutate()}
                  className="rounded-lg bg-blue-700 px-3 py-1.5 text-xs font-bold text-white"
                >
                  Lưu
                </button>
              </div>
            )}
          </div>
        </div>

        <div className="grid gap-3.5 sm:grid-cols-3">
          <div className="sm:col-span-2">
            <label className="mb-1 block text-xs font-semibold text-slate-700">Vị trí kệ *</label>
            <input
              type="text"
              required
              value={form.shelfLocation}
              onChange={(e) => setForm({ ...form, shelfLocation: e.target.value })}
              placeholder="Tầng 2 / Khu CNTT / Kệ 02"
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none"
            />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">Năm xuất bản</label>
            <input
              type="number"
              min={1000}
              max={2100}
              value={form.publishedYear}
              onChange={(e) => setForm({ ...form, publishedYear: e.target.value })}
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm tabular-nums focus:border-blue-600 focus:outline-none"
            />
          </div>
        </div>

        <div className="grid gap-3.5 sm:grid-cols-2">
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">Nhà xuất bản</label>
            <input
              type="text"
              value={form.publisher}
              onChange={(e) => setForm({ ...form, publisher: e.target.value })}
              placeholder="Prentice Hall / O'Reilly"
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none"
            />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">URL Ảnh bìa (tùy chọn)</label>
            <input
              type="url"
              value={form.coverImageUrl}
              onChange={(e) => setForm({ ...form, coverImageUrl: e.target.value })}
              placeholder="https://..."
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none"
            />
          </div>
        </div>

        <div>
          <label className="mb-1 block text-xs font-semibold text-slate-700">Mô tả tóm tắt</label>
          <textarea
            rows={2}
            value={form.description}
            onChange={(e) => setForm({ ...form, description: e.target.value })}
            className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none"
          />
        </div>

        <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl bg-slate-50 p-3">
          <label className="inline-flex cursor-pointer items-center gap-2 text-xs font-semibold text-slate-700">
            <input
              type="checkbox"
              checked={form.featured}
              onChange={(e) => setForm({ ...form, featured: e.target.checked })}
              className="h-4 w-4 rounded border-slate-300 text-blue-600"
            />
            Hiển thị ở mục Sách nổi bật (Cổng Bạn Đọc)
          </label>

          {!editingBook && (
            <div className="flex items-center gap-2">
              <label className="text-xs font-semibold text-slate-700">Số bản sao ban đầu:</label>
              <input
                type="number"
                min={0}
                max={50}
                value={form.initialCopies}
                onChange={(e) => setForm({ ...form, initialCopies: e.target.value })}
                className="w-20 rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-center text-sm font-bold tabular-nums"
              />
            </div>
          )}
        </div>

        <div className="flex justify-end gap-2 border-t border-slate-100 pt-4">
          <button
            type="button"
            onClick={onClose}
            className="rounded-xl border border-slate-200 px-4 py-2 text-xs font-bold text-slate-700 hover:bg-slate-50"
          >
            Hủy
          </button>
          <button
            type="submit"
            disabled={saveMutation.isPending}
            className="rounded-xl bg-blue-700 px-5 py-2 text-xs font-bold text-white shadow-sm hover:bg-blue-800 disabled:opacity-60"
          >
            {saveMutation.isPending
              ? 'Đang lưu...'
              : editingBook
                ? 'Cập nhật đầu sách'
                : 'Tạo đầu sách'}
          </button>
        </div>
      </form>
    </Modal>
  );
}
