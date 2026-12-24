import { useState } from 'react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  ArrowLeftRight,
  Bell,
  BookOpen,
  CreditCard,
  FileClock,
  LayoutDashboard,
  LogIn,
  LogOut,
  Search,
  User,
} from 'lucide-react';
import { borrowingApi } from '@/api/borrowing.api';
import { notificationApi } from '@/api/notification.api';
import { useAuth } from '@/features/auth/AuthContext';
import { NotificationDrawer } from '@/features/reader-account/NotificationDrawer';
import { cn } from '@/lib/formatters';
import { queryKeys } from '@/lib/query-keys';

export function ReaderShell() {
  const { session, isAuthenticated, logout } = useAuth();
  const [notifOpen, setNotifOpen] = useState(false);
  const navigate = useNavigate();

  function handleSwitchToLibrarian() {
    if (isAuthenticated && session) {
      logout({
        reason: `Đã tự động đăng xuất tài khoản ${session.username} để chuyển sang Quầy Thủ Thư.`,
      });
    }
    navigate('/login', { state: { from: '/admin/circulation', portal: 'admin' } });
  }

  function handleSwitchAccount() {
    if (session) {
      logout({
        reason: `Đã đăng xuất tài khoản ${session.username}. Chọn tài khoản khác để đăng nhập.`,
      });
    }
    navigate('/login');
  }

  const patronId = session?.userId ?? 0;

  const loanSummaryQuery = useQuery({
    queryKey: queryKeys.patronLoanSummary(patronId),
    queryFn: () => borrowingApi.getPatronLoanSummary(patronId),
    enabled: isAuthenticated && Boolean(patronId),
    staleTime: 30_000,
  });

  const inboxQuery = useQuery({
    queryKey: queryKeys.notificationInbox(patronId, 0),
    queryFn: () => notificationApi.getInbox(patronId, 0, 5),
    enabled: isAuthenticated && Boolean(patronId),
    staleTime: 30_000,
  });

  const activeLoansCount = loanSummaryQuery.data?.activeLoansCount ?? 0;
  const unreadCount = inboxQuery.data?.unreadCount ?? 0;

  return (
    <div className="min-h-screen bg-slate-50 pb-20 md:pb-8">
      {/* Thanh điều hướng trên cùng (hiển thị đẹp cả mobile lẫn desktop) */}
      <header className="no-print sticky top-0 z-30 border-b border-slate-200/80 bg-white/95 backdrop-blur">
        <div className="mx-auto flex h-16 max-w-5xl items-center justify-between px-4">
          <Link to="/" className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-blue-800 text-white shadow-sm">
              <BookOpen className="h-5 w-5" />
            </div>
            <div>
              <p className="text-[10px] font-bold tracking-wider text-blue-700 uppercase">
                Pandora Library
              </p>
              <p className="text-sm font-extrabold text-slate-900">Cổng Bạn Đọc</p>
            </div>
          </Link>

          {/* Nav trung tâm trên Desktop */}
          <nav className="hidden items-center gap-1 md:flex">
            <NavLink
              to="/"
              end
              className={({ isActive }) =>
                cn(
                  'inline-flex items-center gap-1.5 rounded-xl px-3.5 py-2 text-sm font-semibold transition',
                  isActive
                    ? 'bg-blue-50 text-blue-800'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900',
                )
              }
            >
              <Search className="h-4 w-4" />
              Kho sách
            </NavLink>
            <NavLink
              to="/reader/account"
              className={({ isActive }) =>
                cn(
                  'inline-flex items-center gap-1.5 rounded-xl px-3.5 py-2 text-sm font-semibold transition',
                  isActive
                    ? 'bg-blue-50 text-blue-800'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900',
                )
              }
            >
              <CreditCard className="h-4 w-4" />
              Thẻ & Phiếu mượn
              {activeLoansCount > 0 && (
                <span className="rounded-full bg-amber-500 px-1.5 py-0.2 text-[11px] font-bold text-white tabular-nums">
                  {activeLoansCount}
                </span>
              )}
            </NavLink>
            <NavLink
              to="/reader/history"
              className={({ isActive }) =>
                cn(
                  'inline-flex items-center gap-1.5 rounded-xl px-3.5 py-2 text-sm font-semibold transition',
                  isActive
                    ? 'bg-blue-50 text-blue-800'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900',
                )
              }
            >
              <FileClock className="h-4 w-4" />
              Lịch sử trả
            </NavLink>
          </nav>

          {/* Góc phải */}
          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={handleSwitchToLibrarian}
              title="Chuyển sang Quầy Thủ Thư (tự động đăng xuất tài khoản hiện tại nếu đang đăng nhập)"
              className="inline-flex items-center gap-1.5 rounded-xl bg-blue-900 px-3 py-2 text-xs font-bold text-white transition hover:bg-blue-950"
            >
              <LayoutDashboard className="h-3.5 w-3.5" />
              <span className="hidden sm:inline">Quầy Thủ Thư</span>
            </button>

            {isAuthenticated ? (
              <>
                <button
                  type="button"
                  onClick={() => setNotifOpen(true)}
                  aria-label="Mở hộp thư thông báo"
                  className="relative flex h-10 w-10 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-700 transition hover:bg-slate-50"
                >
                  <Bell className="h-4 w-4" />
                  {unreadCount > 0 && (
                    <span className="absolute -top-0.5 -right-0.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-rose-500 px-1 text-[10px] font-bold text-white tabular-nums">
                      {unreadCount > 9 ? '9+' : unreadCount}
                    </span>
                  )}
                </button>
                <button
                  type="button"
                  onClick={handleSwitchAccount}
                  title="Đăng xuất và chuyển sang tài khoản khác"
                  className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-100"
                >
                  <ArrowLeftRight className="h-3.5 w-3.5" />
                  <span className="hidden md:inline">Đổi tài khoản</span>
                </button>
                <button
                  type="button"
                  onClick={() => {
                    logout();
                    navigate('/login');
                  }}
                  title="Đăng xuất"
                  className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-100"
                >
                  <LogOut className="h-3.5 w-3.5" />
                  <span className="hidden sm:inline">Đăng xuất</span>
                </button>
              </>
            ) : (
              <Link
                to="/login"
                className="inline-flex items-center gap-1.5 rounded-xl bg-blue-700 px-3.5 py-2 text-xs font-bold text-white transition hover:bg-blue-800"
              >
                <LogIn className="h-3.5 w-3.5" />
                Đăng nhập
              </Link>
            )}
          </div>
        </div>
      </header>

      {/* Nội dung chính */}
      <main className="mx-auto max-w-5xl px-4 py-5">
        <Outlet context={{ openNotifications: () => setNotifOpen(true), unreadCount }} />
      </main>

      {/* Thanh điều hướng đáy Mobile (4 tab khớp Ảnh 1 & Ảnh 2) */}
      <nav className="no-print fixed right-0 bottom-0 left-0 z-30 border-t border-slate-200 bg-white/95 px-2 py-1.5 backdrop-blur md:hidden">
        <div className="mx-auto grid max-w-md grid-cols-4 gap-1">
          <NavLink
            to="/reader/account"
            className={({ isActive }) =>
              cn(
                'flex flex-col items-center gap-0.5 rounded-xl py-1.5 text-[11px] font-semibold transition',
                isActive ? 'text-blue-700' : 'text-slate-500',
              )
            }
          >
            <CreditCard className="h-5 w-5" />
            <span>Thẻ thư viện</span>
          </NavLink>

          <NavLink
            to="/"
            end
            className={({ isActive }) =>
              cn(
                'flex flex-col items-center gap-0.5 rounded-xl py-1.5 text-[11px] font-semibold transition',
                isActive ? 'text-blue-700' : 'text-slate-500',
              )
            }
          >
            <Search className="h-5 w-5" />
            <span>Kho sách</span>
          </NavLink>

          <NavLink
            to="/reader/history"
            className={({ isActive }) =>
              cn(
                'relative flex flex-col items-center gap-0.5 rounded-xl py-1.5 text-[11px] font-semibold transition',
                isActive ? 'text-blue-700' : 'text-slate-500',
              )
            }
          >
            <div className="relative">
              <FileClock className="h-5 w-5" />
              {activeLoansCount > 0 && (
                <span className="absolute -top-1.5 -right-2.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-amber-500 px-1 text-[10px] font-bold text-white tabular-nums">
                  {activeLoansCount}
                </span>
              )}
            </div>
            <span>Phiếu mượn</span>
          </NavLink>

          <button
            type="button"
            onClick={() => {
              if (isAuthenticated) {
                navigate('/reader/account');
              } else {
                navigate('/login');
              }
            }}
            className="relative flex flex-col items-center gap-0.5 rounded-xl py-1.5 text-[11px] font-semibold text-slate-500 transition hover:text-emerald-700"
          >
            <div className="relative">
              <User className="h-5 w-5" />
              {isAuthenticated && (
                <span className="absolute -top-0.5 -right-1 h-2 w-2 rounded-full bg-emerald-500 ring-2 ring-white" />
              )}
            </div>
            <span>{isAuthenticated ? 'Cá nhân' : 'Đăng nhập'}</span>
          </button>
        </div>
      </nav>

      {isAuthenticated && (
        <NotificationDrawer open={notifOpen} onClose={() => setNotifOpen(false)} patronId={patronId} />
      )}
    </div>
  );
}
