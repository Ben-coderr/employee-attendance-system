import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ActionIcon, Card, Group, Select, SimpleGrid, Tooltip } from '@mantine/core';
import { IconFilePencil } from '@tabler/icons-react';
import { useFetch } from '../hooks/useFetch';
import type { AttendanceRecord, Page } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { ErrorAlert, PageHeader, Pager, StatCard, TableSkeleton } from '../components/ui';
import { RecordTable } from '../components/RecordTable';
import { DateRangeFilter, STATUS_OPTIONS } from '../components/Filters';
import { fmtTime } from '../lib/format';

export default function MyAttendancePage() {
  const { me } = useAuth();
  const navigate = useNavigate();
  const [from, setFrom] = useState<string | null>(null);
  const [to, setTo] = useState<string | null>(null);
  const [status, setStatus] = useState<string | null>(null);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const { data, error, loading } = useFetch<Page<AttendanceRecord>>('/attendance', {
    employeeId: me?.employeeId,
    from,
    to,
    status,
    page,
    size,
    sort: 'workDate',
    direction: 'desc',
  });
  const stats = useFetch<Record<string, number | null>>(me?.employeeId ? `/reports/employees/${me.employeeId}` : null, { from, to });
  const s = (stats.data as { summary?: Record<string, number | null> } | null)?.summary ?? (stats.data as Record<string, number | null> | null);

  return (
    <>
      <PageHeader title="My attendance" subtitle="Your complete check-in and check-out history" />
      <SimpleGrid cols={{ base: 2, md: 4 }} mb="md">
        <StatCard loading={stats.loading} label="Days recorded" value={s?.records ?? '—'} />
        <StatCard loading={stats.loading} label="Attendance rate" value={s?.attendanceRate != null ? `${s.attendanceRate}%` : '—'} color="teal" />
        <StatCard loading={stats.loading} label="Late arrivals" value={s?.late ?? '—'} hint={s?.totalLateMinutes != null ? `${s.totalLateMinutes} min in total` : undefined} />
        <StatCard loading={stats.loading} label="Absences" value={s?.absent ?? '—'} />
      </SimpleGrid>
      <Card withBorder radius="md">
        <Group mb="md" align="flex-end" wrap="wrap">
          <DateRangeFilter
            from={from}
            to={to}
            onChange={(a, b) => {
              setFrom(a);
              setTo(b);
              setPage(0);
            }}
          />
          <Select
            label="Status"
            placeholder="All statuses"
            data={STATUS_OPTIONS}
            value={status}
            onChange={(v) => {
              setStatus(v);
              setPage(0);
            }}
            clearable
            w={220}
          />
        </Group>
        <ErrorAlert error={error} />
        {loading && !data ? (
          <TableSkeleton />
        ) : (
          <RecordTable
            rows={data?.items ?? []}
            empty="No records match these filters."
            action={(r) => (
              <Tooltip label="Request a correction for this day">
                <ActionIcon
                  variant="subtle"
                  aria-label={`Request a correction for ${r.workDate}`}
                  onClick={() =>
                    navigate(
                      `/my/requests?new=1&date=${r.workDate}&arrival=${r.arrivalTime ? fmtTime(r.arrivalTime) : ''}&departure=${r.departureTime ? fmtTime(r.departureTime) : ''}`,
                    )
                  }
                >
                  <IconFilePencil size={18} />
                </ActionIcon>
              </Tooltip>
            )}
          />
        )}
        {data && data.total > 0 && <Pager page={page} size={size} total={data.total} onPage={setPage} onSize={(n) => { setSize(n); setPage(0); }} />}
      </Card>
    </>
  );
}
