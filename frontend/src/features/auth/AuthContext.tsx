import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import { AUTH_STORAGE_KEY, registerUnauthorizedHandler } from '@/lib/api-client';
import type { AuthResponse, RoleName } from '@/types/identity';

export interface AuthSession {
  accessToken: string;
  userId: number;
  username: string;
  fullName: string;
  email: string;
  role: RoleName;
  cardNumber: string | null;
}

export interface LogoutOptions {
  silent?: boolean;
  reason?: string;
}

interface AuthContextValue {
  session: AuthSession | null;
  isAuthenticated: boolean;
  isStaff: boolean;
  loginSuccess: (data: AuthResponse) => void;
  updateSessionProfile: (patch: { fullName: string; email: string }) => void;
  logout: (options?: boolean | LogoutOptions) => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function parseSession(raw: string | null): AuthSession | null {
  try {
    if (!raw) return null;
    const parsed = JSON.parse(raw) as AuthSession;
    if (!parsed?.accessToken || !parsed?.userId) return null;
    return parsed;
  } catch {
    return null;
  }
}

function loadInitialSession(): AuthSession | null {
  return parseSession(localStorage.getItem(AUTH_STORAGE_KEY));
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [session, setSession] = useState<AuthSession | null>(loadInitialSession);

  const loginSuccess = useCallback(
    (data: AuthResponse) => {
      const next: AuthSession = {
        accessToken: data.accessToken,
        userId: data.userId,
        username: data.username,
        fullName: data.fullName,
        email: data.email,
        role: data.role,
        cardNumber: data.cardNumber,
      };
      queryClient.clear();
      localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(next));
      setSession(next);
    },
    [queryClient],
  );

  const updateSessionProfile = useCallback((patch: { fullName: string; email: string }) => {
    setSession((prev) => {
      if (!prev) return prev;
      const next: AuthSession = {
        ...prev,
        fullName: patch.fullName,
        email: patch.email,
      };
      localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(next));
      return next;
    });
  }, []);

  const logout = useCallback(
    (options?: boolean | LogoutOptions) => {
      const silent = typeof options === 'boolean' ? options : Boolean(options?.silent);
      const reason = typeof options === 'object' ? options?.reason : undefined;

      localStorage.removeItem(AUTH_STORAGE_KEY);
      queryClient.clear();
      setSession(null);

      if (!silent) {
        toast.info(reason || 'Đã đăng xuất khỏi hệ thống.');
      }
    },
    [queryClient],
  );

  useEffect(() => {
    registerUnauthorizedHandler(() => {
      localStorage.removeItem(AUTH_STORAGE_KEY);
      queryClient.clear();
      setSession((prev) => {
        if (prev) {
          toast.error('Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.');
        }
        return null;
      });
    });
  }, [queryClient]);

  // Đồng bộ phiên giữa các tab cùng trình duyệt để tránh lẫn token/dữ liệu khi đổi tài khoản ở tab khác
  useEffect(() => {
    function handleStorage(event: StorageEvent) {
      if (event.key !== AUTH_STORAGE_KEY) return;
      const nextSession = parseSession(event.newValue);
      queryClient.clear();
      setSession((prev) => {
        if (!nextSession && prev) {
          toast.info(`Tài khoản ${prev.username} đã được đăng xuất ở tab khác.`);
        } else if (nextSession && prev && nextSession.userId !== prev.userId) {
          toast.info(
            `Đã chuyển phiên sang tài khoản ${nextSession.username} từ tab khác.`,
          );
        }
        return nextSession;
      });
    }

    window.addEventListener('storage', handleStorage);
    return () => window.removeEventListener('storage', handleStorage);
  }, [queryClient]);

  const value = useMemo<AuthContextValue>(
    () => ({
      session,
      isAuthenticated: Boolean(session),
      isStaff: session?.role === 'LIBRARIAN' || session?.role === 'ADMIN',
      loginSuccess,
      updateSessionProfile,
      logout,
    }),
    [session, loginSuccess, updateSessionProfile, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth phải được sử dụng bên trong AuthProvider');
  return ctx;
}
