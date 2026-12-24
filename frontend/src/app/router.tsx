import { useEffect, type ReactNode } from 'react';
import { createBrowserRouter, Navigate, useLocation, useNavigate } from 'react-router-dom';
import { LibrarianShell } from '@/app/layouts/LibrarianShell';
import { ReaderShell } from '@/app/layouts/ReaderShell';
import { useAuth } from '@/features/auth/AuthContext';
import { LoginPage } from '@/features/auth/LoginPage';
import { RegisterPage } from '@/features/auth/RegisterPage';
import { BackgroundJobsPage } from '@/features/background-jobs/BackgroundJobsPage';
import { CatalogManagementPage } from '@/features/catalog-admin/CatalogManagementPage';
import { CirculationDeskPage } from '@/features/circulation/CirculationDeskPage';
import { PatronAccountsPage } from '@/features/patrons-cashier/PatronAccountsPage';
import { ReaderAccountPage } from '@/features/reader-account/ReaderAccountPage';
import { ReaderHistoryPage } from '@/features/reader-account/ReaderHistoryPage';
import { ReaderCatalogPage } from '@/features/reader-catalog/ReaderCatalogPage';

function RequireAuth({ children }: { children: ReactNode }) {
  const { isAuthenticated } = useAuth();
  const location = useLocation();
  if (!isAuthenticated) {
    return (
      <Navigate
        to="/login"
        replace
        state={{ from: location.pathname + location.search, portal: 'reader' }}
      />
    );
  }
  return <>{children}</>;
}

function ReaderPortalGuard({ children }: { children: ReactNode }) {
  const { session, isAuthenticated, isStaff, logout } = useAuth();

  useEffect(() => {
    if (isAuthenticated && isStaff && session) {
      logout({
        reason: `Đã tự động đăng xuất tài khoản ${session.username} khi chuyển sang Cổng Bạn Đọc.`,
      });
    }
  }, [isAuthenticated, isStaff, session, logout]);

  if (isAuthenticated && isStaff) {
    return null;
  }

  return <>{children}</>;
}

function RequireStaff({ children }: { children: ReactNode }) {
  const { session, isAuthenticated, isStaff, logout } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();

  useEffect(() => {
    if (isAuthenticated && !isStaff && session) {
      logout({
        reason: `Đã tự động đăng xuất tài khoản ${session.username} để chuyển sang Quầy Thủ Thư.`,
      });
      navigate('/login', {
        replace: true,
        state: { from: location.pathname + location.search, portal: 'admin' },
      });
    }
  }, [isAuthenticated, isStaff, session, logout, navigate, location.pathname, location.search]);

  if (!isAuthenticated) {
    return (
      <Navigate
        to="/login"
        replace
        state={{ from: location.pathname + location.search, portal: 'admin' }}
      />
    );
  }
  if (!isStaff) {
    return null;
  }
  return <>{children}</>;
}

export const router = createBrowserRouter([
  {
    path: '/login',
    element: <LoginPage />,
  },
  {
    path: '/register',
    element: <RegisterPage />,
  },
  {
    path: '/',
    element: (
      <ReaderPortalGuard>
        <ReaderShell />
      </ReaderPortalGuard>
    ),
    children: [
      {
        index: true,
        element: <ReaderCatalogPage />,
      },
      {
        path: 'reader/catalog',
        element: <Navigate to="/" replace />,
      },
      {
        path: 'reader/account',
        element: (
          <RequireAuth>
            <ReaderAccountPage />
          </RequireAuth>
        ),
      },
      {
        path: 'reader/history',
        element: (
          <RequireAuth>
            <ReaderHistoryPage />
          </RequireAuth>
        ),
      },
    ],
  },
  {
    path: '/admin',
    element: (
      <RequireStaff>
        <LibrarianShell />
      </RequireStaff>
    ),
    children: [
      {
        index: true,
        element: <Navigate to="/admin/circulation" replace />,
      },
      {
        path: 'circulation',
        element: <CirculationDeskPage />,
      },
      {
        path: 'catalog',
        element: <CatalogManagementPage />,
      },
      {
        path: 'patrons',
        element: <PatronAccountsPage />,
      },
      {
        path: 'jobs',
        element: <BackgroundJobsPage />,
      },
    ],
  },
  {
    path: '*',
    element: <Navigate to="/" replace />,
  },
]);
