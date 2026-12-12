import { useEffect, useState } from 'react';
import { Alert, Badge, Button, Card, Divider, Group, Modal, ScrollArea, SimpleGrid, Stack, Switch, Table, Tabs, Text, Textarea, TextInput } from '@mantine/core';
import { useDebouncedValue } from '@mantine/hooks';
import { IconCheck, IconSearch, IconX } from '@tabler/icons-react';
import dayjs from 'dayjs';
import { useFetch } from '../hooks/useFetch';
import { useStream } from '../hooks/useStream';
import { api, notifySuccess, toApiError } from '../api/client';
import type { LeaveRequest, Page } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { isHr } from '../auth/roles';
import { EmptyState, ErrorAlert, PageHeader, Pager, TableSkeleton } from '../components/ui';
import { DepartmentSelect } from '../components/Filters';
import { LeaveTypeBadge, RequestBadge } from '../components/StatusBadge';
import { fmtDateTime } from '../lib/format';
import { leavePeriod } from './MyLeavePage';

function ReviewModal({ leave, onClose, onDone, canDecide }: { leave: LeaveRequest | null; onClose: () => void; onDone: () => void; canDecide: boolean }) {
  const [comment, setComment] = useState('');
  const [busy, setBusy] = useState<'approve' | 'reject' | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setComment('');
    setError(null);
  }, [leave]);

  if (!leave) return null;
  const pending = leave.status === 'PENDING';

  const decide = async (approve: boolean) => {
    if (!approve && comment.trim().length < 5) {
      setError('Explain why the leave is rejected (at least 5 characters).');
      return;
    }
    setBusy(approve ? 'approve' : 'reject');
    setError(null);
    try {
      await api.post(`/leave/${leave.leaveId}/decision`, { approve, comment: comment.trim() || null, version: leave.version });
      notifySuccess(approve ? 'Leave approved. The employee and their manager were notified.' : 'Leave rejected. The employee was notified.', approve ? 'Approved' : 'Rejected');
      onDone();
    } catch (e) {
      const err = toApiError(e);
      setError(err.message);
      if (err.status === 409) onDone();
    } finally {
      setBusy(null);
    }
  };

  return (
    <Modal opened onClose={onClose} title={<Text fw={700}>Leave request #{leave.leaveId}</Text>} size="lg">
      <Stack>
        <Group justify="space-between">
          <div>
            <Text fw={600}>{leave.employeeName}</Text>
            <Text size="sm" c="dimmed">
              {leave.employeeId} · {leave.departmentName}
            </Text>
          </div>
          <RequestBadge status={leave.status} />
        </Group>
        <SimpleGrid cols={2}>
          <Card withBorder p="sm" shadow="none">
            <Text size="xs" c="dimmed">Period</Text>
            <Text fw={700} mt={4}>{leavePeriod(leave)}</Text>
            <Text size="xs" c="dimmed">{leave.workingDays} working day{leave.workingDays === 1 ? '' : 's'}</Text>
          </Card>
          <Card withBorder p="sm" shadow="none">
            <Text size="xs" c="dimmed">Type</Text>
            <div style={{ marginTop: 6 }}>
              <LeaveTypeBadge type={leave.leaveType} />
            </div>
          </Card>
        </SimpleGrid>
        <div>
          <Text size="xs" c="dimmed">Reason given by the employee</Text>
          <Text size="sm">{leave.reason ?? '—'}</Text>
          <Text size="xs" c="dimmed" mt={4}>Submitted by {leave.submittedBy} · {fmtDateTime(leave.submittedAt)}</Text>
        </div>
        {!pending && leave.reviewedBy && (
          <Alert variant="light" color="gray">
            Reviewed by {leave.reviewedBy} on {fmtDateTime(leave.reviewedAt)}
            {leave.reviewComment ? ` — “${leave.reviewComment}”` : ''}
          </Alert>
        )}
        {pending && canDecide && (
          <>
            <Divider label="Decision" labelPosition="left" />
            {error && <Alert color="red" role="alert">{error}</Alert>}
            <Textarea label="Comment" description="Required when rejecting" autosize minRows={2} value={comment} onChange={(e) => setComment(e.currentTarget.value)} />
            <Group justify="flex-end">
              <Button color="red" variant="light" leftSection={<IconX size={16} />} loading={busy === 'reject'} disabled={!!busy} onClick={() => decide(false)}>
                Reject
              </Button>
              <Button color="teal" leftSection={<IconCheck size={16} />} loading={busy === 'approve'} disabled={!!busy} onClick={() => decide(true)}>
                Approve
              </Button>
            </Group>
          </>
        )}
        {pending && !canDecide && <Alert variant="light">Only HR can approve or reject leave. You can follow requests here.</Alert>}
      </Stack>
    </Modal>
  );
}

export default function LeavePage() {
  const { me } = useAuth();
  const { onNotification } = useStream();
  const hr = isHr(me);
  const [status, setStatus] = useState<string>(hr ? 'PENDING' : 'APPROVED');
  const [q, setQ] = useState('');
  const [dq] = useDebouncedValue(q, 350);
  const [dept, setDept] = useState<string | null>(null);
  const [awayToday, setAwayToday] = useState(false);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [selected, setSelected] = useState<LeaveRequest | null>(null);
  const { data, error, loading, reload } = useFetch<Page<LeaveRequest>>('/leave', {
    status: status === 'ALL' ? undefined : status,
    q: dq,
    departmentId: dept,
    on: awayToday ? dayjs().format('YYYY-MM-DD') : undefined,
    page,
    size,
  });
  const counts = useFetch<Record<string, number>>('/leave/counts');

  useEffect(() => onNotification(() => { reload(true); counts.reload(true); }), [onNotification, reload, counts]);

  const tab = (value: string, label: string) => (
    <Tabs.Tab value={value} rightSection={counts.data?.[value] ? <Badge size="xs" variant="light" color={value === 'PENDING' ? 'blue' : 'gray'}>{counts.data[value]}</Badge> : undefined}>
      {label}
    </Tabs.Tab>
  );

  return (
    <>
      <PageHeader
        title="Leave"
        subtitle={hr ? 'Review leave requests: approved days are not counted as absences' : me?.role === 'DEPT_MANAGER' ? 'Leave in your department (read only)' : 'Leave across the company (read only)'}
      />
      <Card withBorder radius="md">
        <Tabs value={status} onChange={(v) => { setStatus(v ?? 'PENDING'); setPage(0); }} mb="md">
          <Tabs.List>
            {tab('PENDING', 'Pending')}
            {tab('APPROVED', 'Approved')}
            {tab('REJECTED', 'Rejected')}
            {tab('CANCELLED', 'Cancelled')}
            <Tabs.Tab value="ALL">All</Tabs.Tab>
          </Tabs.List>
        </Tabs>
        <Group mb="md" align="flex-end" gap="sm">
          <TextInput label="Search" placeholder="Employee name or ID" leftSection={<IconSearch size={16} />} value={q} onChange={(e) => { setQ(e.currentTarget.value); setPage(0); }} w={240} />
          {me?.role !== 'DEPT_MANAGER' && <DepartmentSelect value={dept} onChange={(v) => { setDept(v); setPage(0); }} />}
          <Switch label="Away today only" checked={awayToday} onChange={(e) => { setAwayToday(e.currentTarget.checked); setPage(0); }} mb={8} />
        </Group>
        <ErrorAlert error={error} />
        {loading && !data ? (
          <TableSkeleton cols={7} />
        ) : !data || data.items.length === 0 ? (
          <EmptyState title="No leave" message={status === 'PENDING' ? 'There is nothing waiting for review.' : 'No leave matches these filters.'} />
        ) : (
          <ScrollArea>
            <Table miw={900}>
              <Table.Thead>
                <Table.Tr>
                  <Table.Th>Employee</Table.Th>
                  <Table.Th>Period</Table.Th>
                  <Table.Th>Days</Table.Th>
                  <Table.Th>Type</Table.Th>
                  <Table.Th>Reason</Table.Th>
                  <Table.Th>Status</Table.Th>
                  <Table.Th />
                </Table.Tr>
              </Table.Thead>
              <Table.Tbody>
                {data.items.map((l) => (
                  <Table.Tr key={l.leaveId} className="clickable-row" onClick={() => setSelected(l)}>
                    <Table.Td>
                      <Text size="sm" fw={500}>{l.employeeName}</Text>
                      <Text size="xs" c="dimmed">{l.employeeId} · {l.departmentName}</Text>
                    </Table.Td>
                    <Table.Td>
                      <Text size="sm">{leavePeriod(l)}</Text>
                      <Text size="xs" c="dimmed">sent {fmtDateTime(l.submittedAt)}</Text>
                    </Table.Td>
                    <Table.Td><Text size="sm">{l.workingDays}</Text></Table.Td>
                    <Table.Td><LeaveTypeBadge type={l.leaveType} /></Table.Td>
                    <Table.Td maw={220}><Text size="sm" lineClamp={2} c={l.reason ? undefined : 'dimmed'}>{l.reason ?? '—'}</Text></Table.Td>
                    <Table.Td><RequestBadge status={l.status} /></Table.Td>
                    <Table.Td>
                      <Button size="xs" variant={l.status === 'PENDING' && hr ? 'filled' : 'default'}>
                        {l.status === 'PENDING' && hr ? 'Review' : 'View'}
                      </Button>
                    </Table.Td>
                  </Table.Tr>
                ))}
              </Table.Tbody>
            </Table>
          </ScrollArea>
        )}
        {data && data.total > 0 && <Pager page={page} size={size} total={data.total} onPage={setPage} onSize={(s) => { setSize(s); setPage(0); }} />}
      </Card>
      <ReviewModal
        leave={selected}
        canDecide={hr}
        onClose={() => setSelected(null)}
        onDone={() => {
          setSelected(null);
          reload(true);
          counts.reload(true);
        }}
      />
    </>
  );
}
