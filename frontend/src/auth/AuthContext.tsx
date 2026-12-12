import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { api, refreshCsrf } from '../api/client';
import type { Me } from '../api/types';

interface AuthState {
  me: Me | null;
  loading: boolean;
  login: (username: string, password: string, rememberMe: boolean) => Promise<Me>;
  logout: () => Promise<void>;
  reload: () => Promise<Me | null>;
  setMe: (me: Me | null) => void;
}

const AuthContext = createContext<AuthState | null>(null);

/** Session events raised by the axios interceptor (401 SESSION_REVOKED / 403 PASSWORD_CHANGE_REQUIRED). */
export const authEvents = new EventTarget();

export function AuthProvider({ children }: { children: ReactNode }) {
  const [me, setMe] = useState<Me | null>(null);
  const [loading, setLoading] = useState(true);

  const reload = useCallback(async () => {
    try {
      const res = await api.get<Me>('/auth/me');
      setMe(res.data);
      return res.data;
    } catch {
      setMe(null);
      return null;
    }
  }, []);

  useEffect(() => {
    (async () => {
      await refreshCsrf();
      await reload();
      setLoading(false);
    })();
  }, [reload]);

  useEffect(() => {
    const id = api.interceptors.response.use(
      (r) => r,
      (error) => {
        const status = error?.response?.status;
        const code = error?.response?.data?.code;
        const url: string = error?.config?.url ?? '';
        if (status === 401 && !url.startsWith('/auth/')) {
          setMe(null);
          authEvents.dispatchEvent(new CustomEvent('expired', { detail: code }));
        } else if (status === 403 && code === 'PASSWORD_CHANGE_REQUIRED') {
          setMe((m) => (m ? { ...m, mustChangePassword: true } : m));
        }
        return Promise.reject(error);
      },
    );
    return () => api.interceptors.response.eject(id);
  }, []);

  const login = useCallback(async (username: string, password: string, rememberMe: boolean) => {
    await refreshCsrf();
    const res = await api.post<Me>('/auth/login', { username, password, rememberMe });
    await refreshCsrf(); // token is rotated on authentication
    setMe(res.data);
    return res.data;
  }, []);

  const logout = useCallback(async () => {
    try {
      await api.post('/auth/logout');
    } catch {
      /* already logged out */
    }
    setMe(null);
    await refreshCsrf();
  }, []);

  const value = useMemo(() => ({ me, loading, login, logout, reload, setMe }), [me, loading, login, logout, reload]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth outside AuthProvider');
  return ctx;
}
