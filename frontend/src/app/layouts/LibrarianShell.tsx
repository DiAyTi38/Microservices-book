import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import {
  Activity,
  ArrowLeftRight,
  BookMarked,
  BookOpen,
  ExternalLink,
  LogOut,
  Users,
} from 'lucide-react';
import { useAuth } from '@/features/auth/AuthContext';
import { MAILPIT_URL } from '@/lib/api-client';
import { cn, getInitials } from '@/lib/formatters';

const NAV_ITEMS = [
  { to: '/admin/circulation', label: 'Quầy Lưu Hành', icon: ArrowLeftRight },
  { to: '/admin/catalog', label: 'Kho Sách', icon: BookMarked },
  { to: '/admin/patrons', label: 'Bạn Đọc & Thu Phạt', icon: Users },
  { to: '/admin/jobs', label: 'Tác Vụ Ngầm', icon: Activity },
];

export function LibrarianShell() {
  const { session, logout } = useAuth();
  const navigate = useNavigate();

  return (
    <div className="flex min-h-screen flex-col bg-slate-50">
      {/* Top Navy Navbar khớp Ảnh 3, 4, 5, 6 */}
      <header className="no-print sticky top-0 z-30 bg-gradient-to-r from-[#1e3a8a] via-[#1d4ed8] to-[#1e40af] text-white shadow-md">
        <div className="mx-auto flex h-16 max-w-[1440px] items-center justify-between gap-4 px-4 lg:px-6">
          <div className="flex min-w-0 items-center gap-4 lg:gap-6">
            <Link
              to="/admin/circulation"
              className="flex shrink-0 items-center gap-2.5 whitespace-nowrap"
            >
              <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-white text-blue-800 shadow-sm">
                <BookOpen className="h-5 w-5" />
              </div>
              <span className="text-base font-extrabold tracking-tight whitespace-nowrap">
                Pandora Library
              </span>
            </Link>

            <nav className="hidden min-w-0 items-center gap-1 lg:flex">
              {NAV_ITEMS.map(({ to, label, icon: Icon }) => (
                <NavLink
                  key={to}
                  to={to}
                  className={({ isActive }) =>
                    cn(
                      'inline-flex shrink-0 items-center gap-2 rounded-xl px-3.5 py-2 text-sm font-semibold whitespace-nowrap transition',
                      isActive
                        ? 'bg-white/20 text-white shadow-inner ring-1 ring-white/25'
                        : 'text-blue-100 hover:bg-white/10 hover:text-white',
                    )
                  }
                >
                  <Icon className="h-4 w-4 shrink-0" />
                  <span>{label}</span>
                </NavLink>
              ))}
            </nav>
          </div>

          <div className="flex shrink-0 items-center gap-2.5">
            <a
              href={MAILPIT_URL}
              target="_blank"
              rel="noreferrer"
              className="hidden shrink-0 items-center gap-1.5 rounded-xl bg-white/10 px-3 py-1.5 text-xs font-semibold whitespace-nowrap text-blue-100 transition hover:bg-white/20 hover:text-white sm:inline-flex"
              title="Mở Mailpit Web UI để kiểm tra email thông báo thực tế"
            >
              <span>Mailpit</span>
              <ExternalLink className="h-3 w-3 shrink-0" />
            </a>

            <div className="flex shrink-0 items-center gap-2.5 border-l border-white/20 pl-3">
              <div className="hidden text-right whitespace-nowrap sm:block">
                <p className="text-xs leading-tight font-bold text-white">
                  {session?.fullName || 'Thủ thư trực quầy'}
                </p>
                <p className="text-[11px] leading-tight text-blue-200">
                  {session?.role} · ID: {session?.userId}
                </p>
              </div>
              <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-white/20 text-xs font-bold text-white ring-1 ring-white/30">
                {getInitials(session?.fullName)}
              </div>
              <button
                type="button"
                onClick={() => {
                  logout();
                  navigate('/login');
                }}
                title="Đăng xuất"
                aria-label="Đăng xuất"
                className="inline-flex shrink-0 items-center gap-1.5 rounded-xl border border-white/20 bg-white/10 px-3 py-2 text-xs font-semibold whitespace-nowrap text-white transition hover:bg-white/20"
              >
                <LogOut className="h-3.5 w-3.5 shrink-0" />
                <span className="hidden md:inline">Đăng xuất</span>
              </button>
            </div>
          </div>
        </div>

        {/* Mobile/Tablet sub-nav */}
        <nav className="no-scrollbar flex gap-1.5 overflow-x-auto border-t border-white/15 px-3 py-2 lg:hidden">
          {NAV_ITEMS.map(({ to, label, icon: Icon }) => (
            <NavLink
              key={to}
              to={to}
              className={({ isActive }) =>
                cn(
                  'inline-flex shrink-0 items-center gap-1.5 rounded-lg px-3 py-1.5 text-xs font-semibold whitespace-nowrap transition',
                  isActive ? 'bg-white/20 text-white' : 'text-blue-100 hover:bg-white/10',
                )
              }
            >
              <Icon className="h-3.5 w-3.5 shrink-0" />
              <span>{label}</span>
            </NavLink>
          ))}
        </nav>
      </header>

      <main className="mx-auto w-full max-w-[1440px] flex-1 px-4 py-6 lg:px-6">
        <Outlet />
      </main>

      <footer className="no-print border-t border-slate-200 bg-white">
        <div className="mx-auto flex max-w-[1440px] flex-wrap items-center justify-between gap-2 px-4 py-3 text-xs text-slate-500 lg:px-6">
          <span>
            <strong className="text-slate-700">Pandora Library ILS</strong> · Kiến trúc 5 Microservices (Spec v1.1)
          </span>
          <span className="inline-flex items-center gap-1.5 text-emerald-700 font-medium">
            <span className="h-2 w-2 rounded-full bg-emerald-500" />
            S1–S5 REST API Connected
          </span>
        </div>
      </footer>
    </div>
  );
}
