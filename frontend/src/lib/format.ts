import dayjs from 'dayjs';

/** "Mon 14 Oct 2026" */
export function fmtDate(v: string | null | undefined): string {
  if (!v) return '—';
  const d = dayjs(v);
  return d.isValid() ? d.format('ddd D MMM YYYY') : v;
}

/** HH:mm from "2026-10-14T08:04:00", "08:04:00" or "08:04". */
export function fmtTime(v: string | null | undefined): string {
  if (!v) return '—';
  const m = /(\d{2}):(\d{2})/.exec(v.includes('T') ? v.split('T')[1] : v);
  return m ? `${m[1]}:${m[2]}` : v;
}

/** "Mon 14 Oct 2026, 08:04" */
export function fmtDateTime(v: string | null | undefined): string {
  if (!v) return '—';
  const d = dayjs(v);
  return d.isValid() ? d.format('ddd D MMM YYYY, HH:mm') : v;
}

export function fmtRelative(v: string | null | undefined): string {
  if (!v) return '';
  const d = dayjs(v);
  const s = dayjs().diff(d, 'second');
  if (s < 60) return 'just now';
  if (s < 3600) return `${Math.floor(s / 60)} min ago`;
  if (s < 86400) return `${Math.floor(s / 3600)} h ago`;
  return d.format('D MMM, HH:mm');
}

export function fmtMinutes(m: number | null | undefined): string {
  if (m === null || m === undefined) return '—';
  const h = Math.floor(m / 60);
  const r = m % 60;
  return h ? `${h}h ${String(r).padStart(2, '0')}m` : `${r} min`;
}

export function fmtPct(v: number | null | undefined, digits = 1): string {
  if (v === null || v === undefined || Number.isNaN(v)) return '—';
  return `${Number(v).toFixed(digits)}%`;
}

export function fmtNum(v: number | null | undefined): string {
  if (v === null || v === undefined) return '—';
  return Number(v).toLocaleString('en-US');
}

/** "2026-10" -> "Oct 2026", "2026-10-14" -> "14 Oct" */
export function fmtPeriod(p: string): string {
  if (/^\d{4}-\d{2}$/.test(p)) return dayjs(p + '-01').format('MMM YYYY');
  if (/^\d{4}-\d{2}-\d{2}$/.test(p)) return dayjs(p).format('D MMM');
  return p;
}

export const ymd = (d: dayjs.Dayjs | Date | string) => dayjs(d).format('YYYY-MM-DD');

/** Combines a date (YYYY-MM-DD) with HH:mm into an ISO local date-time string. */
export function combine(date: string, time: string | null | undefined): string | null {
  if (!time) return null;
  const t = time.length === 5 ? time + ':00' : time;
  return `${date}T${t}`;
}

export function initials(name: string | null | undefined): string {
  if (!name) return '?';
  return name
    .split(/[\s_]+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((s) => s[0]!.toUpperCase())
    .join('');
}
