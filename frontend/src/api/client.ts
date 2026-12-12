import axios, { AxiosError } from 'axios';
import { notifications } from '@mantine/notifications';

/** Shared axios instance: same-origin session cookie + Spring Security cookie CSRF (XSRF-TOKEN -> X-XSRF-TOKEN). */
export const api = axios.create({
  baseURL: '/api',
  withCredentials: true,
  xsrfCookieName: 'XSRF-TOKEN',
  xsrfHeaderName: 'X-XSRF-TOKEN',
  withXSRFToken: true,
  headers: { 'X-Requested-With': 'XMLHttpRequest' },
});

export interface ApiError {
  status: number;
  code: string;
  message: string;
  fieldErrors?: Record<string, string> | { field: string; message: string }[] | null;
}

/** Ensures the XSRF-TOKEN cookie exists (and is fresh after login/logout). */
export async function refreshCsrf(): Promise<void> {
  try {
    await api.get('/auth/csrf');
  } catch {
    /* backend down: the next call will surface the error */
  }
}

export function toApiError(err: unknown): ApiError {
  if (axios.isAxiosError(err)) {
    const e = err as AxiosError<Partial<ApiError>>;
    const d = e.response?.data;
    if (d && typeof d === 'object' && 'message' in d) {
      return {
        status: e.response?.status ?? 0,
        code: d.code ?? 'ERROR',
        message: d.message ?? 'Request failed',
        fieldErrors: d.fieldErrors ?? null,
      };
    }
    if (!e.response) return { status: 0, code: 'NETWORK', message: 'Cannot reach the server. Check your connection.' };
    return { status: e.response.status, code: 'HTTP_' + e.response.status, message: `Request failed (${e.response.status})` };
  }
  return { status: 0, code: 'ERROR', message: err instanceof Error ? err.message : 'Unexpected error' };
}

/** Field errors as a flat {field: message} map, whatever shape the backend used. */
export function fieldErrorsOf(err: ApiError): Record<string, string> {
  const f = err.fieldErrors;
  if (!f) return {};
  if (Array.isArray(f)) return Object.fromEntries(f.map((x) => [x.field, x.message]));
  return f;
}

export function notifyError(err: unknown, title = 'Something went wrong'): ApiError {
  const e = toApiError(err);
  notifications.show({ color: 'red', title, message: e.message, autoClose: 6000 });
  return e;
}

export function notifySuccess(message: string, title = 'Done') {
  notifications.show({ color: 'teal', title, message, autoClose: 4000 });
}

/** Removes empty values so they are not sent as query parameters. */
export function clean<T extends Record<string, unknown>>(params: T): Partial<T> {
  const out: Record<string, unknown> = {};
  for (const [k, v] of Object.entries(params)) {
    if (v === undefined || v === null || v === '') continue;
    out[k] = v;
  }
  return out as Partial<T>;
}

/** Downloads a binary attachment (report exports) honouring the Content-Disposition filename. */
export async function download(url: string, params: Record<string, unknown>, fallbackName: string) {
  const res = await api.get(url, { params: clean(params), responseType: 'blob' });
  const cd = (res.headers['content-disposition'] as string | undefined) ?? '';
  const m = /filename\*?=(?:UTF-8'')?"?([^";]+)"?/i.exec(cd);
  const name = m ? decodeURIComponent(m[1]) : fallbackName;
  const href = URL.createObjectURL(res.data as Blob);
  const a = document.createElement('a');
  a.href = href;
  a.download = name;
  document.body.appendChild(a);
  a.click();
  a.remove();
  setTimeout(() => URL.revokeObjectURL(href), 1000);
  return name;
}
