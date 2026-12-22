import { useState, type FormEvent } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { UserPlus } from 'lucide-react';
import { toast } from 'sonner';
import { identityApi } from '@/api/identity.api';
import { Modal } from '@/components/ui/Modal';
import { extractApiError } from '@/lib/error-mapper';

export function RegisterPatronModal({
  open,
  onClose,
}: {
  open: boolean;
  onClose: () => void;
}) {
  const queryClient = useQueryClient();
  const [form, setForm] = useState({
    username: '',
    password: 'Reader@2026',
    fullName: '',
    email: '',
    phone: '',
    issueCardNow: true,
    validityMonths: 12,
  });

  const registerMutation = useMutation({
    mutationFn: async () => {
      const created = await identityApi.register({
        username: form.username.trim(),
        password: form.password,
        fullName: form.fullName.trim(),
        email: form.email.trim(),
        phone: form.phone.trim() || undefined,
      });
      if (form.issueCardNow) {
        const card = await identityApi.issueCard({
          userId: created.userId,
          validityMonths: form.validityMonths,
        });
        return { fullName: created.fullName, cardNumber: card.cardNumber };
      }
      return { fullName: created.fullName, cardNumber: null };
    },
    onSuccess: (res) => {
      toast.success(
        res.cardNumber
          ? `Đã tạo bạn đọc ${res.fullName} và cấp thẻ ${res.cardNumber}!`
          : `Đã tạo tài khoản bạn đọc ${res.fullName} (chưa cấp thẻ).`,
      );
      void queryClient.invalidateQueries({ queryKey: ['patrons'] });
      setForm({
        username: '',
        password: 'Reader@2026',
        fullName: '',
        email: '',
        phone: '',
        issueCardNow: true,
        validityMonths: 12,
      });
      onClose();
    },
    onError: (err) => toast.error(extractApiError(err).message),
  });

  function handleSubmit(e: FormEvent) {
    e.preventDefault();
    registerMutation.mutate();
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="Đăng ký bạn đọc mới"
      subtitle="Tạo tài khoản READER trên Identity Service và tùy chọn cấp thẻ thư viện ngay"
      size="md"
    >
      <form onSubmit={handleSubmit} className="space-y-3.5">
        <div>
          <label className="mb-1 block text-xs font-semibold text-slate-700">Họ và tên *</label>
          <input
            type="text"
            required
            value={form.fullName}
            onChange={(e) => setForm({ ...form, fullName: e.target.value })}
            placeholder="Trần Minh Khoa"
            className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none"
          />
        </div>

        <div className="grid gap-3 sm:grid-cols-2">
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">Tên đăng nhập *</label>
            <input
              type="text"
              required
              minLength={3}
              value={form.username}
              onChange={(e) => setForm({ ...form, username: e.target.value })}
              placeholder="reader5"
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none"
            />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">Mật khẩu mặc định *</label>
            <input
              type="text"
              required
              minLength={6}
              value={form.password}
              onChange={(e) => setForm({ ...form, password: e.target.value })}
              className="w-full rounded-xl border border-slate-200 px-3 py-2 font-mono text-sm focus:border-blue-600 focus:outline-none"
            />
          </div>
        </div>

        <div className="grid gap-3 sm:grid-cols-2">
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">Email *</label>
            <input
              type="email"
              required
              value={form.email}
              onChange={(e) => setForm({ ...form, email: e.target.value })}
              placeholder="reader5@pandora.local"
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none"
            />
          </div>
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">Số điện thoại</label>
            <input
              type="tel"
              value={form.phone}
              onChange={(e) => setForm({ ...form, phone: e.target.value })}
              placeholder="0909123456"
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm focus:border-blue-600 focus:outline-none"
            />
          </div>
        </div>

        <div className="rounded-xl border border-blue-100 bg-blue-50/60 p-3.5">
          <label className="flex cursor-pointer items-center gap-2 text-xs font-bold text-blue-950">
            <input
              type="checkbox"
              checked={form.issueCardNow}
              onChange={(e) => setForm({ ...form, issueCardNow: e.target.checked })}
              className="h-4 w-4 rounded border-slate-300 text-blue-600"
            />
            Cấp thẻ bạn đọc (PDR-2026-xxxx) ngay sau khi tạo tài khoản
          </label>
          {form.issueCardNow && (
            <div className="mt-2.5 flex items-center gap-2 pl-6 text-xs text-slate-700">
              <span>Thời hạn thẻ:</span>
              <select
                value={form.validityMonths}
                onChange={(e) => setForm({ ...form, validityMonths: Number(e.target.value) })}
                className="rounded-lg border border-slate-200 bg-white px-2.5 py-1 text-xs font-bold"
              >
                <option value={6}>6 tháng</option>
                <option value={12}>12 tháng</option>
                <option value={24}>24 tháng</option>
                <option value={36}>36 tháng</option>
              </select>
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
            disabled={registerMutation.isPending}
            className="inline-flex items-center gap-1.5 rounded-xl bg-blue-700 px-5 py-2 text-xs font-bold text-white hover:bg-blue-800 disabled:opacity-60"
          >
            <UserPlus className="h-3.5 w-3.5" />
            {registerMutation.isPending ? 'Đang xử lý...' : 'Tạo bạn đọc'}
          </button>
        </div>
      </form>
    </Modal>
  );
}
