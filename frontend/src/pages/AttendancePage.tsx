import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { ActionIcon, Badge, Card, Group, ScrollArea, Select, Table, Text, TextInput, Tooltip, Button } from '@mantine/core';
import { useDebouncedValue } from '@mantine/hooks';
import { IconEye, IconSearch, IconX } from '@tabler/icons-react';
import { useFetch } from '../hooks/useFetch';
import type { AttendanceRecord, Page } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { isHr } from '../auth/roles';
import { EmptyState, ErrorAlert, PageHeader, Pager, SortTh, TableSkeleton, type SortDir } from '../components/ui';
import { DateRangeFilter, DepartmentSelect, STATUS_OPTIONS } from '../components/Filters';
import { RecordBadges } from '../components/StatusBadge';
import { RecordDrawer } from '../components/RecordDrawer';
import { fmtDate, fmtMinutes, fmtTime } from '../lib/format';

export default function AttendancePage() {
  const { me } = useAuth();
  const [params, setParams] = useSearchParams();
  const get = (k: string) => params.get(k);
  const [q, setQ] = useState(get('q') ?? '');
  const [dq] = useDebouncedValue(q, 350);
  const [selected, setSelected] = useState<number | null>(null);

  const sort = get('sort') ?? 'workDate';
  const dir = (get('direction') as SortDir) ?? 'desc';
  const page = Number(get('page') ?? 0);
  const size = Number(get('size') ?? 20);

  const update = (patch: Record<string, string | null>, resetPage = true) => {
    const next = new URLSearchParams(params);
    for (const [k, v] of Object.entries(patch)) {
      if (v === null || v === '') next.delete(k);
      else next.set(k, v);
    }
    if (resetPage && !('page' in patch)) next.delete('page');
    setParams(next, { replace: true });
  };

  useEffect(() => {
    if ((get('q') ?? '') !== dq) update({ q: dq || null });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [dq]);

  const { data, error, loading, reload } = useFetch<Page<AttendanceRecord>>('/attendance', {
    from: get('from'),
    to: get('to'),
    departmentId: get('departmentId'),
    employeeId: get('employeeId'),
    status: get('status'),
    q: get('q'),
    sort,
    direction: dir,
    page,
    size,
  });

  const onSort = (f: string) =>
    update({ sort: f, direction: f === sort ? (dir === 'asc' ? 'desc' : 'asc') : f === 'employee' || f === 'department' ? 'asc' : 'desc' });

  const hasFilters = ['from', 'to', 'departmentId', 'employeeId', 'status', 'q'].some((k) => params.get(k));

  return (
    <>
      <PageHeader
        title="Attendance records"
        subtitle={me?.role === 'DEPT_MANAGER' ? 'Records of your department' : 'All check-ins and check-outs, imported and live'}
      />
      <Card withBorder radius="md">
        <Group mb="md" align="flex-end" wrap="wrap" gap="sm">
          <TextInput
            label="Search"
            placeholder="Name or employee ID"
            leftSection={<IconSearch size={16} />}
            value={q}
            onChange={(e) => setQ(e.currentTarget.value)}
            w={220}
          />
          <DateRangeFilter from={get('from')} to={get('to')} onChange={(a, b) => update({ from: a, to: b })} />
          {me?.role !== 'DEPT_MANAGER' && (
            <DepartmentSelect value={get('departmentId')} onChange={(v) => update({ departmentId: v })} />
          )}
          <Select
            label="Status"
            placeholder="All statuses"
            data={STATUS_OPTIONS}
            value={get('status')}
            onChange={(v) => update({ status: v })}
            clearable
            w={210}
          />
          {get('employeeId') && (
            <Badge
              size="lg"
              variant="light"
              rightSection={
                <ActionIcon size="xs" variant="transparent" aria-label="Clear employee filter" onClick={() => update({ employeeId: null })}>
                  <IconX size={12} />
                </ActionIcon>
              }
            >
              Employee {get('employeeId')}
            </Badge>
          )}
          {hasFilters && (
            <Button
              variant="subtle"
              color="gray"
              onClick={() => {
                setQ('');
                setParams({}, { replace: true });
              }}
            >
              Clear filters
            </Button>
          )}
        </Group>
        <ErrorAlert error={error} />
        {loading && !data ? (
          <TableSkeleton cols={8} />
        ) : !data || data.items.length === 0 ? (
          <EmptyState title="No records" message="No attendance record matches these filters." />
        ) : (
          <ScrollArea>
            <Table miw={980} style={{ opacity: loading ? 0.6 : 1 }}>
              <Table.Thead>
                <Table.Tr>
                  <SortTh field="workDate" sort={sort} dir={dir} onSort={onSort}>
                    Date
                  </SortTh>
                  <SortTh field="employee" sort={sort} dir={dir} onSort={onSort}>
                    Employee
                  </SortTh>
                  <SortTh field="department" sort={sort} dir={dir} onSort={onSort}>
                    Department
                  </SortTh>
                  <Table.Th>Shift</Table.Th>
                  <SortTh field="arrival" sort={sort} dir={dir} onSort={onSort}>
                    Arrival
                  </SortTh>
                  <Table.Th>Departure</Table.Th>
                  <SortTh field="late" sort={sort} dir={dir} onSort={onSort}>
                    Late
                  </SortTh>
                  <Table.Th>Worked</Table.Th>
                  <SortTh field="status" sort={sort} dir={dir} onSort={onSort}>
                    Status
                  </SortTh>
                  <Table.Th />
                </Table.Tr>
              </Table.Thead>
              <Table.Tbody>
                {data.items.map((r) => (
                  <Table.Tr key={r.recordId} className="clickable-row" onClick={() => setSelected(r.recordId)}>
                    <Table.Td>
                      <Text size="sm" fw={500} style={{ whiteSpace: 'nowrap' }}>
                        {fmtDate(r.workDate)}
                      </Text>
                    </Table.Td>
                    <Table.Td>
                      <Text size="sm">{r.fullName}</Text>
                      <Text size="xs" c="dimmed">
                        {r.employeeId}
                      </Text>
                    </Table.Td>
                    <Table.Td>
                      <Text size="sm">{r.departmentName}</Text>
                    </Table.Td>
                    <Table.Td>
                      <Text size="sm" c="dimmed">
                        {fmtTime(r.scheduledStart)}–{fmtTime(r.scheduledEnd)}
                      </Text>
                    </Table.Td>
                    <Table.Td>{fmtTime(r.arrivalTime)}</Table.Td>
                    <Table.Td>{fmtTime(r.departureTime)}</Table.Td>
                    <Table.Td>
                      {(r.lateMinutes ?? 0) > 0 ? (
                        <Text size="sm" c="orange.7" fw={500}>
                          {fmtMinutes(r.lateMinutes)}
                        </Text>
                      ) : (
                        '—'
                      )}
                    </Table.Td>
                    <Table.Td>{fmtMinutes(r.workedMinutes)}</Table.Td>
                    <Table.Td>
                      <RecordBadges r={r} />
                    </Table.Td>
                    <Table.Td>
                      <Tooltip label="Details and history">
                        <ActionIcon variant="subtle" aria-label={`Open record ${r.recordId}`}>
                          <IconEye size={18} />
                        </ActionIcon>
                      </Tooltip>
                    </Table.Td>
                  </Table.Tr>
                ))}
              </Table.Tbody>
            </Table>
          </ScrollArea>
        )}
        {data && data.total > 0 && (
          <Pager
            page={page}
            size={size}
            total={data.total}
            onPage={(p) => update({ page: String(p) }, false)}
            onSize={(s) => update({ size: String(s) })}
          />
        )}
      </Card>
      <RecordDrawer recordId={selected} onClose={() => setSelected(null)} canCorrect={isHr(me)} onChanged={() => reload(true)} />
    </>
  );
}
