import type { ReactNode } from 'react';
import { createBrowserRouter, Navigate, useLocation } from 'react-router-dom';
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
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />;
  }
  return <>{children}</>;
}

function RequireStaff({ children }: { children: ReactNode }) {
  const { isAuthenticated, isStaff } = useAuth();
  const location = useLocation();
  if (!isAuthenticated) {
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />;
  }
  if (!isStaff) {
    return <Navigate to="/reader/account" replace />;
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
    element: <ReaderShell />,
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
