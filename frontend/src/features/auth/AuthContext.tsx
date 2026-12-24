import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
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

interface AuthContextValue {
  session: AuthSession | null;
  isAuthenticated: boolean;
  isStaff: boolean;
  loginSuccess: (data: AuthResponse) => void;
  updateSessionProfile: (patch: { fullName: string; email: string }) => void;
  logout: (silent?: boolean) => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function loadInitialSession(): AuthSession | null {
  try {
    const raw = localStorage.getItem(AUTH_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as AuthSession;
    if (!parsed?.accessToken || !parsed?.userId) return null;
    return parsed;
  } catch {
    return null;
  }
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<AuthSession | null>(loadInitialSession);

  const loginSuccess = useCallback((data: AuthResponse) => {
    const next: AuthSession = {
      accessToken: data.accessToken,
      userId: data.userId,
      username: data.username,
      fullName: data.fullName,
      email: data.email,
      role: data.role,
      cardNumber: data.cardNumber,
    };
    localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(next));
    setSession(next);
  }, []);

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

  const logout = useCallback((silent = false) => {
    localStorage.removeItem(AUTH_STORAGE_KEY);
    setSession(null);
    if (!silent) {
      toast.info('Đã đăng xuất khỏi hệ thống.');
    }
  }, []);

  useEffect(() => {
    registerUnauthorizedHandler(() => {
      localStorage.removeItem(AUTH_STORAGE_KEY);
      setSession((prev) => {
        if (prev) {
          toast.error('Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.');
        }
        return null;
      });
    });
  }, []);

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
