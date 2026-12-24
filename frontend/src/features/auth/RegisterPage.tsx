import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { BookOpen, UserPlus } from 'lucide-react';
import { toast } from 'sonner';
import { identityApi } from '@/api/identity.api';
import { extractApiError } from '@/lib/error-mapper';
import { useAuth } from './AuthContext';

export function RegisterPage() {
  const [form, setForm] = useState({
    username: '',
    password: '',
    fullName: '',
    email: '',
    phone: '',
  });
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const { session, loginSuccess, logout } = useAuth();
  const navigate = useNavigate();
  const justRegisteredRef = useRef(false);

  // Tự động đăng xuất phiên cũ nếu mở trang đăng ký tài khoản mới khi đang đăng nhập
  useEffect(() => {
    if (!justRegisteredRef.current && session) {
      logout({
        reason: `Đã tự động đăng xuất tài khoản ${session.username} để đăng ký tài khoản mới.`,
      });
    }
  }, [session, logout]);

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setErrorMsg(null);
    if (form.username.trim().length < 3 || form.password.length < 6) {
      setErrorMsg('Tên đăng nhập tối thiểu 3 ký tự và mật khẩu tối thiểu 6 ký tự.');
      return;
    }

    setSubmitting(true);
    try {
      const auth = await identityApi.register({
        username: form.username.trim(),
        password: form.password,
        fullName: form.fullName.trim(),
        email: form.email.trim(),
        phone: form.phone.trim() || undefined,
      });
      justRegisteredRef.current = true;
      loginSuccess(auth);
      toast.success('Đăng ký thành công! Vui lòng liên hệ thủ thư để được cấp thẻ mượn sách.');
      navigate('/reader/account', { replace: true });
    } catch (err) {
      justRegisteredRef.current = false;
      const parsed = extractApiError(err);
      setErrorMsg(parsed.message);
      toast.error(parsed.message);
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-gradient-to-br from-slate-50 via-blue-50/40 to-slate-100 px-4 py-8">
      <div className="w-full max-w-md rounded-3xl bg-white p-7 shadow-xl shadow-blue-950/5 ring-1 ring-slate-200 sm:p-8">
        <Link to="/" className="mb-5 inline-flex items-center gap-2.5">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-blue-900 text-white">
            <BookOpen className="h-4 w-4" />
          </div>
          <span className="text-sm font-bold text-blue-900">Pandora Library</span>
        </Link>

        <h1 className="text-2xl font-extrabold text-slate-900">Đăng ký tài khoản Bạn đọc</h1>
        <p className="mt-1 text-sm text-slate-500">
          Sau khi đăng ký, thủ thư sẽ cấp mã thẻ mượn (`PDR-2026-xxxx`) cho tài khoản của bạn.
        </p>

        {errorMsg && (
          <div className="mt-4 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm font-medium text-rose-700">
            {errorMsg}
          </div>
        )}

        <form onSubmit={handleSubmit} className="mt-5 space-y-3.5">
          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">Họ và tên *</label>
            <input
              type="text"
              required
              value={form.fullName}
              onChange={(e) => setForm({ ...form, fullName: e.target.value })}
              placeholder="Nguyễn Văn An"
              className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-600/15 focus:outline-none"
            />
          </div>

          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">Tên đăng nhập *</label>
            <input
              type="text"
              required
              minLength={3}
              value={form.username}
              onChange={(e) => setForm({ ...form, username: e.target.value })}
              placeholder="nguyenvanan"
              className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-600/15 focus:outline-none"
            />
          </div>

          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">Email *</label>
            <input
              type="email"
              required
              value={form.email}
              onChange={(e) => setForm({ ...form, email: e.target.value })}
              placeholder="an.nguyen@pandora.edu.vn"
              className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-600/15 focus:outline-none"
            />
          </div>

          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">Số điện thoại</label>
            <input
              type="tel"
              value={form.phone}
              onChange={(e) => setForm({ ...form, phone: e.target.value })}
              placeholder="0901234567"
              className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-600/15 focus:outline-none"
            />
          </div>

          <div>
            <label className="mb-1 block text-xs font-semibold text-slate-700">Mật khẩu *</label>
            <input
              type="password"
              required
              minLength={6}
              value={form.password}
              onChange={(e) => setForm({ ...form, password: e.target.value })}
              placeholder="Tối thiểu 6 ký tự"
              className="w-full rounded-xl border border-slate-200 bg-slate-50/70 px-3.5 py-2.5 text-sm focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-600/15 focus:outline-none"
            />
          </div>

          <button
            type="submit"
            disabled={submitting}
            className="mt-2 inline-flex w-full items-center justify-center gap-2 rounded-xl bg-emerald-600 px-4 py-3 text-sm font-bold text-white shadow-md shadow-emerald-600/20 transition hover:bg-emerald-700 disabled:opacity-60"
          >
            <UserPlus className="h-4 w-4" />
            {submitting ? 'Đang tạo tài khoản...' : 'Tạo tài khoản bạn đọc'}
          </button>
        </form>

        <p className="mt-5 text-center text-sm text-slate-500">
          Đã có tài khoản?{' '}
          <Link to="/login" className="font-semibold text-blue-700 hover:underline">
            Đăng nhập ngay
          </Link>
        </p>
      </div>
    </div>
  );
}
