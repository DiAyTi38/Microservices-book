import { useEffect, useId, useState, type FormEvent } from 'react';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Save } from 'lucide-react';
import { toast } from 'sonner';
import { identityApi } from '@/api/identity.api';
import { Modal } from '@/components/ui/Modal';
import { useAuth } from '@/features/auth/AuthContext';
import { extractApiError } from '@/lib/error-mapper';
import { queryKeys } from '@/lib/query-keys';
import type { PatronSummaryResponse } from '@/types/identity';

interface EditProfileModalProps {
  open: boolean;
  onClose: () => void;
  profile: PatronSummaryResponse | undefined;
}

export function EditProfileModal({ open, onClose, profile }: EditProfileModalProps) {
  const { updateSessionProfile } = useAuth();
  const queryClient = useQueryClient();

  const fullNameId = useId();
  const emailId = useId();
  const phoneId = useId();

  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  useEffect(() => {
    if (!open || !profile) return;
    setFullName(profile.fullName ?? '');
    setEmail(profile.email ?? '');
    setPhone(profile.phone ?? '');
    setErrorMsg(null);
  }, [open, profile]);

  const updateMutation = useMutation({
    mutationFn: () =>
      identityApi.updateMyProfile({
        fullName: fullName.trim(),
        email: email.trim(),
        phone: phone.trim() || null,
      }),
    onSuccess: (updated) => {
      updateSessionProfile({ fullName: updated.fullName, email: updated.email });
      queryClient.setQueryData(queryKeys.patronsMe, updated);
      void queryClient.invalidateQueries({ queryKey: ['patrons'] });
      toast.success('Đã cập nhật thông tin tài khoản thành công!');
      onClose();
    },
    onError: (err) => {
      const parsed = extractApiError(err);
      setErrorMsg(parsed.message);
      toast.error(parsed.message);
    },
  });

  const normalizedOriginal = {
    fullName: (profile?.fullName ?? '').trim(),
    email: (profile?.email ?? '').trim().toLowerCase(),
    phone: (profile?.phone ?? '').trim(),
  };

  const hasChanges =
    fullName.trim() !== normalizedOriginal.fullName ||
    email.trim().toLowerCase() !== normalizedOriginal.email ||
    phone.trim() !== normalizedOriginal.phone;

  function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setErrorMsg(null);

    if (!fullName.trim()) {
      setErrorMsg('Vui lòng nhập họ và tên.');
      return;
    }
    if (!email.trim()) {
      setErrorMsg('Vui lòng nhập địa chỉ email hợp lệ.');
      return;
    }

    updateMutation.mutate();
  }

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="Chỉnh sửa thông tin cá nhân"
      subtitle="Cập nhật họ tên, email nhận thông báo và số điện thoại liên hệ của bạn"
      size="md"
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        {profile && (
          <div className="grid grid-cols-2 gap-3 rounded-xl border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-xs">
            <div>
              <p className="font-semibold text-slate-400">Tên đăng nhập</p>
              <p className="mt-0.5 font-mono font-bold text-slate-700">{profile.username}</p>
            </div>
            <div>
              <p className="font-semibold text-slate-400">Mã thẻ thư viện</p>
              <p className="mt-0.5 font-mono font-bold text-slate-700">
                {profile.cardNumber || 'Chưa cấp thẻ'}
              </p>
            </div>
          </div>
        )}

        {errorMsg && (
          <div
            role="alert"
            className="rounded-xl border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-xs font-medium text-rose-700"
          >
            {errorMsg}
          </div>
        )}

        <div>
          <label htmlFor={fullNameId} className="mb-1 block text-xs font-semibold text-slate-700">
            Họ và tên *
          </label>
          <input
            id={fullNameId}
            name="fullName"
            type="text"
            required
            maxLength={100}
            autoComplete="name"
            value={fullName}
            onChange={(e) => setFullName(e.target.value)}
            placeholder="Nguyễn Minh Anh"
            className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2.5 text-sm text-slate-900 focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-600/15 focus:outline-none"
          />
        </div>

        <div>
          <label htmlFor={emailId} className="mb-1 block text-xs font-semibold text-slate-700">
            Email nhận thông báo *
          </label>
          <input
            id={emailId}
            name="email"
            type="email"
            required
            maxLength={100}
            autoComplete="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder="tenban@gmail.com"
            className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2.5 text-sm text-slate-900 focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-600/15 focus:outline-none"
          />
          <p className="mt-1 text-[11px] text-slate-500">
            Email mới sẽ tự động đồng bộ sang các phiếu mượn đang hoạt động và khoản phạt chưa thanh toán.
          </p>
        </div>

        <div>
          <label htmlFor={phoneId} className="mb-1 block text-xs font-semibold text-slate-700">
            Số điện thoại
          </label>
          <input
            id={phoneId}
            name="phone"
            type="tel"
            maxLength={20}
            autoComplete="tel"
            value={phone}
            onChange={(e) => setPhone(e.target.value)}
            placeholder="0901000001"
            className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2.5 text-sm text-slate-900 focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-600/15 focus:outline-none"
          />
        </div>

        <div className="flex justify-end gap-2 border-t border-slate-100 pt-4">
          <button
            type="button"
            onClick={onClose}
            className="rounded-xl border border-slate-200 px-4 py-2 text-xs font-bold text-slate-700 transition hover:bg-slate-50"
          >
            Hủy
          </button>
          <button
            type="submit"
            disabled={!hasChanges || updateMutation.isPending}
            className="inline-flex items-center gap-1.5 rounded-xl bg-blue-700 px-5 py-2 text-xs font-bold text-white shadow-sm transition hover:bg-blue-800 disabled:cursor-not-allowed disabled:opacity-50"
          >
            <Save className="h-3.5 w-3.5" />
            {updateMutation.isPending ? 'Đang lưu...' : 'Lưu thay đổi'}
          </button>
        </div>
      </form>
    </Modal>
  );
}
