import { createContext, useCallback, useContext, useEffect, useRef, useState, type ReactNode } from 'react';
import { notifications } from '@mantine/notifications';
import { api } from '../api/client';
import type { ActivityEvent, AppNotification } from '../api/types';
import { useAuth } from '../auth/AuthContext';

type Listener<T> = (e: T) => void;

interface StreamState {
  connected: boolean;
  unread: number;
  refreshUnread: () => void;
  onActivity: (l: Listener<ActivityEvent>) => () => void;
  onNotification: (l: Listener<AppNotification>) => () => void;
}

const StreamContext = createContext<StreamState | null>(null);

const SEVERITY_COLOR: Record<string, string> = { INFO: 'blue', SUCCESS: 'teal', WARNING: 'orange', DANGER: 'red' };

/** One EventSource per signed-in session: live notifications (bell) and attendance activity (dashboards). */
export function StreamProvider({ children }: { children: ReactNode }) {
  const { me } = useAuth();
  const [connected, setConnected] = useState(false);
  const [unread, setUnread] = useState(0);
  const activity = useRef(new Set<Listener<ActivityEvent>>());
  const notifs = useRef(new Set<Listener<AppNotification>>());

  const refreshUnread = useCallback(() => {
    api
      .get<{ count: number }>('/notifications/unread-count')
      .then((r) => setUnread(r.data.count))
      .catch(() => undefined);
  }, []);

  const active = !!me && !me.mustChangePassword;

  useEffect(() => {
    if (!active) {
      setConnected(false);
      setUnread(0);
      return;
    }
    refreshUnread();
    let es: EventSource | null = null;
    let retry: ReturnType<typeof setTimeout> | undefined;
    let closed = false;
    const open = () => {
      es = new EventSource('/api/stream', { withCredentials: true });
      es.addEventListener('connected', () => setConnected(true));
      es.addEventListener('notification', (ev) => {
        try {
          const n = JSON.parse((ev as MessageEvent).data) as AppNotification;
          setUnread((u) => u + 1);
          notifications.show({ color: SEVERITY_COLOR[n.severity] ?? 'blue', title: n.title, message: n.message, autoClose: 7000 });
          notifs.current.forEach((l) => l(n));
        } catch {
          /* ignore malformed */
        }
      });
      es.addEventListener('activity', (ev) => {
        try {
          const a = JSON.parse((ev as MessageEvent).data) as ActivityEvent;
          activity.current.forEach((l) => l(a));
        } catch {
          /* ignore malformed */
        }
      });
      es.onerror = () => {
        setConnected(false);
        es?.close();
        if (!closed) retry = setTimeout(open, 5000);
      };
    };
    open();
    // Close the stream before the page unloads so the connection is not left half-open (proxies, bfcache).
    const onHide = () => {
      closed = true;
      clearTimeout(retry);
      es?.close();
    };
    window.addEventListener('pagehide', onHide);
    return () => {
      window.removeEventListener('pagehide', onHide);
      onHide();
    };
  }, [active, refreshUnread]);

  const onActivity = useCallback((l: Listener<ActivityEvent>) => {
    activity.current.add(l);
    return () => void activity.current.delete(l);
  }, []);
  const onNotification = useCallback((l: Listener<AppNotification>) => {
    notifs.current.add(l);
    return () => void notifs.current.delete(l);
  }, []);

  return (
    <StreamContext.Provider value={{ connected, unread, refreshUnread, onActivity, onNotification }}>
      {children}
    </StreamContext.Provider>
  );
}

export function useStream() {
  const ctx = useContext(StreamContext);
  if (!ctx) throw new Error('useStream outside StreamProvider');
  return ctx;
}
