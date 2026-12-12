import { useCallback, useEffect, useRef, useState } from 'react';
import { api, clean, toApiError, type ApiError } from '../api/client';

/** Minimal GET hook: refetches whenever url/params change; `reload()` for manual refresh. */
export function useFetch<T>(url: string | null, params?: Record<string, unknown>) {
  const [data, setData] = useState<T | null>(null);
  const [error, setError] = useState<ApiError | null>(null);
  const [loading, setLoading] = useState<boolean>(!!url);
  const key = url + JSON.stringify(params ?? {});
  const seq = useRef(0);

  const load = useCallback(
    async (silent = false) => {
      if (!url) return;
      const n = ++seq.current;
      if (!silent) setLoading(true);
      try {
        const res = await api.get<T>(url, { params: clean(params ?? {}) });
        if (n === seq.current) {
          setData(res.data);
          setError(null);
        }
      } catch (e) {
        if (n === seq.current) setError(toApiError(e));
      } finally {
        if (n === seq.current) setLoading(false);
      }
    },
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [key],
  );

  useEffect(() => {
    load();
  }, [load]);

  return { data, error, loading, reload: load, setData };
}
