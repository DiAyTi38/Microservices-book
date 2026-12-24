import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { BookOpen, Eye, EyeOff, KeyRound, LogIn, ShieldCheck, User } from 'lucide-react';
import { toast } from 'sonner';
import { identityApi } from '@/api/identity.api';
import { extractApiError } from '@/lib/error-mapper';
import { useAuth } from './AuthContext';

const DEMO_ACCOUNTS = [
  {
    label: 'Thủ thư (POS & Thu ngân)',
    username: 'librarian',
    password: 'Librarian@2026',
    note: 'Quản lý Quầy Lưu Hành, Kho Sách, Bạn đọc, Tác vụ ngầm',
    role: 'LIBRARIAN',
  },
  {
    label: 'Bạn đọc 1 — Bình thường',
    username: 'reader1',
    password: 'Reader@2026',
    note: 'Thẻ PDR-2026-0001 · Đang mượn BC-0001 (còn 9 ngày)',
    role: 'READER',
  },
  {
    label: 'Bạn đọc 2 — Sắp đến hạn',
    username: 'reader2',
    password: 'Reader@2026',
    note: 'Thẻ PDR-2026-0002 · BC-0003 còn 2 ngày (test nhắc hạn)',
    role: 'READER',
  },
  {
    label: 'Bạn đọc 3 — Ân hạn 3 ngày',
    username: 'reader3',
    password: 'Reader@2026',
    note: 'Thẻ PDR-2026-0003 · BC-0007 trễ 2 ngày (chưa phạt)',
    role: 'READER',
  },
  {
    label: 'Bạn đọc 4 — Đang khóa thẻ',
    username: 'reader4',
    password: 'Reader@2026',
    note: 'Thẻ PDR-2026-0004 · BC-0005 trễ 9 ngày, phạt 45.000đ',
    role: 'READER',
  },
];

export function LoginPage() {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const { session, loginSuccess, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const navState = location.state as { from?: string; portal?: 'admin' | 'reader' } | null;
  const fromPath = navState?.from;
  const targetPortal = navState?.portal;
  const justAuthenticatedRef = useRef(false);

  // Tự động đăng xuất phiên cũ nếu người dùng mở trang /login để chuyển đổi tài khoản
  useEffect(() => {
    if (!justAuthenticatedRef.current && session) {
      logout({
        reason: `Đã tự động đăng xuất tài khoản ${session.username} để chuyển đổi tài khoản.`,
      });
    }
  }, [session, logout]);

  async function submitCredentials(u: string, p: string) {
    setErrorMsg(null);
    setSubmitting(true);
    try {
      const auth = await identityApi.login({ username: u.trim(), password: p });
      justAuthenticatedRef.current = true;
      loginSuccess(auth);
      toast.success(`Chào mừng ${auth.fullName}!`);

      const isStaffRole = auth.role === 'LIBRARIAN' || auth.role === 'ADMIN';
      if (isStaffRole) {
        const safeAdminPath = fromPath && fromPath.startsWith('/admin') ? fromPath : '/admin/circulation';
        navigate(safeAdminPath, { replace: true });
      } else {
        const safeReaderPath =
          fromPath && !fromPath.startsWith('/admin') ? fromPath : '/reader/account';
        navigate(safeReaderPath, { replace: true });
      }
    } catch (err) {
      justAuthenticatedRef.current = false;
      const parsed = extractApiError(err);
      setErrorMsg(parsed.message);
      toast.error(parsed.message);
    } finally {
      setSubmitting(false);
    }
  }

  function handleSubmit(e: FormEvent) {
    e.preventDefault();
    if (!username.trim() || !password) {
      setErrorMsg('Vui lòng nhập đầy đủ tên đăng nhập và mật khẩu.');
      return;
    }
    void submitCredentials(username, password);
  }

  return (
    <div className="min-h-screen bg-gradient-to-br from-slate-50 via-blue-50/40 to-slate-100 px-4 py-8">
      <div className="mx-auto grid max-w-5xl gap-6 lg:grid-cols-12 lg:items-center">
        {/* Cột trái: Form đăng nhập */}
        <div className="rounded-3xl bg-white p-7 shadow-xl shadow-blue-950/5 ring-1 ring-slate-200/80 sm:p-9 lg:col-span-7">
          <div className="mb-6 flex items-center justify-between">
            <Link to="/" className="inline-flex items-center gap-2.5">
              <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-blue-900 text-white shadow-sm">
                <BookOpen className="h-5 w-5" />
              </div>
              <div>
                <p className="text-xs font-bold tracking-wider text-blue-700 uppercase">
                  Pandora Library
                </p>
                <p className="text-sm font-semibold text-slate-600">
                  Thư viện Thông minh
                </p>
              </div>
            </Link>
            <Link
              to="/"
              className="text-xs font-semibold text-blue-700 hover:text-blue-800 hover:underline"
            >
              Xem Kho Sách →
            </Link>
          </div>

          <h1 className="text-2xl font-extrabold tracking-tight text-slate-900">
            Đăng nhập hệ thống
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Sử dụng tài khoản Bạn đọc hoặc Thủ thư để truy cập cổng tương ứng.
          </p>

          {targetPortal === 'admin' && (
            <div className="mt-4 rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-xs font-semibold text-blue-800">
              Bạn đang chuyển sang <strong>Quầy Thủ Thư</strong> — vui lòng đăng nhập bằng tài khoản
              Thủ thư (<span className="font-mono">librarian</span>).
            </div>
          )}

          {targetPortal === 'reader' && (
            <div className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-xs font-semibold text-emerald-800">
              Bạn đang chuyển sang <strong>Cổng Bạn Đọc</strong> — vui lòng đăng nhập bằng tài khoản
              Bạn đọc.
            </div>
          )}

          {errorMsg && (
            <div className="mt-4 rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm font-medium text-rose-700">
              {errorMsg}
            </div>
          )}

          <form onSubmit={handleSubmit} className="mt-6 space-y-4">
            <div>
              <label htmlFor="login-username" className="mb-1.5 block text-sm font-semibold text-slate-700">
                Tên đăng nhập
              </label>
              <div className="relative">
                <User className="pointer-events-none absolute top-1/2 left-3.5 h-4 w-4 -translate-y-1/2 text-slate-400" />
                <input
                  id="login-username"
                  type="text"
                  autoComplete="username"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  placeholder="Ví dụ: librarian hoặc reader1"
                  className="w-full rounded-xl border border-slate-200 bg-slate-50/70 py-2.5 pr-4 pl-10 text-sm text-slate-900 transition focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-600/15 focus:outline-none"
                />
              </div>
            </div>

            <div>
              <label htmlFor="login-password" className="mb-1.5 block text-sm font-semibold text-slate-700">
                Mật khẩu
              </label>
              <div className="relative">
                <KeyRound className="pointer-events-none absolute top-1/2 left-3.5 h-4 w-4 -translate-y-1/2 text-slate-400" />
                <input
                  id="login-password"
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="Nhập mật khẩu"
                  className="w-full rounded-xl border border-slate-200 bg-slate-50/70 py-2.5 pr-11 pl-10 text-sm text-slate-900 transition focus:border-blue-600 focus:bg-white focus:ring-2 focus:ring-blue-600/15 focus:outline-none"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  className="absolute top-1/2 right-3 -translate-y-1/2 rounded-md p-1 text-slate-400 hover:text-slate-700"
                  aria-label={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
            </div>

            <button
              type="submit"
              disabled={submitting}
              className="mt-2 inline-flex w-full items-center justify-center gap-2 rounded-xl bg-blue-700 px-4 py-3 text-sm font-bold text-white shadow-md shadow-blue-700/20 transition hover:bg-blue-800 disabled:cursor-not-allowed disabled:opacity-60"
            >
              <LogIn className="h-4 w-4" />
              {submitting ? 'Đang xác thực...' : 'Đăng nhập'}
            </button>
          </form>

          <p className="mt-6 text-center text-sm text-slate-500">
            Bạn là độc giả mới?{' '}
            <Link to="/register" className="font-semibold text-blue-700 hover:underline">
              Đăng ký tài khoản bạn đọc
            </Link>
          </p>
        </div>

        {/* Cột phải: Tài khoản Demo nhanh đồng bộ seed data */}
        <div className="rounded-3xl bg-gradient-to-br from-blue-950 via-blue-900 to-indigo-900 p-6 text-white shadow-xl lg:col-span-5">
          <div className="flex items-center gap-2 text-blue-200">
            <ShieldCheck className="h-4 w-4" />
            <span className="text-xs font-bold tracking-wider uppercase">
              Tài khoản Demo (Seed Data)
            </span>
          </div>
          <h2 className="mt-1 text-lg font-bold">Chọn nhanh để kiểm thử luồng</h2>
          <p className="mt-1 text-xs text-blue-100/80">
            Nhấn trực tiếp vào một tài khoản dưới đây để điền thông tin và đăng nhập thử.
          </p>

          <div className="mt-4 space-y-2.5">
            {DEMO_ACCOUNTS.map((acc) => (
              <button
                key={acc.username}
                type="button"
                disabled={submitting}
                onClick={() => {
                  setUsername(acc.username);
                  setPassword(acc.password);
                  void submitCredentials(acc.username, acc.password);
                }}
                className="w-full rounded-2xl border border-white/15 bg-white/10 p-3.5 text-left transition hover:bg-white/20 disabled:opacity-50"
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="text-sm font-bold text-white">{acc.label}</span>
                  <span className="rounded-full bg-white/15 px-2 py-0.5 font-mono text-[11px] font-semibold text-blue-100">
                    {acc.username}
                  </span>
                </div>
                <p className="mt-1 text-xs text-blue-100/80">{acc.note}</p>
              </button>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}
