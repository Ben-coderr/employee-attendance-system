import { useEffect, useState } from 'react';
import { Alert, Badge, Button, Card, Checkbox, Divider, Group, Modal, ScrollArea, SimpleGrid, Stack, Table, Tabs, Text, Textarea, TextInput } from '@mantine/core';
import { TimeInput } from '@mantine/dates';
import { useDebouncedValue } from '@mantine/hooks';
import { IconCheck, IconSearch, IconX } from '@tabler/icons-react';
import { useFetch } from '../hooks/useFetch';
import { useStream } from '../hooks/useStream';
import { api, notifySuccess, toApiError } from '../api/client';
import type { CorrectionRequest, Page } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { isHr } from '../auth/roles';
import { EmptyState, ErrorAlert, PageHeader, Pager, TableSkeleton } from '../components/ui';
import { DepartmentSelect } from '../components/Filters';
import { RequestBadge, StatusBadge } from '../components/StatusBadge';
import { toDateTimes } from '../components/CorrectionForm';
import { fmtDate, fmtDateTime, fmtTime } from '../lib/format';

function ReviewModal({ req, onClose, onDone, canDecide }: { req: CorrectionRequest | null; onClose: () => void; onDone: () => void; canDecide: boolean }) {
  const [arrival, setArrival] = useState('');
  const [departure, setDeparture] = useState('');
  const [markAbsent, setMarkAbsent] = useState(false);
  const [comment, setComment] = useState('');
  const [busy, setBusy] = useState<'approve' | 'reject' | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!req) return;
    setArrival(req.requestedArrival ? fmtTime(req.requestedArrival) : '');
    setDeparture(req.requestedDeparture ? fmtTime(req.requestedDeparture) : '');
    setMarkAbsent(false);
    setComment('');
    setError(null);
  }, [req]);

  if (!req) return null;
  const pending = req.status === 'PENDING';

  const decide = async (approve: boolean) => {
    if (!approve && comment.trim().length < 5) {
      setError('Explain why the request is rejected (at least 5 characters).');
      return;
    }
    setBusy(approve ? 'approve' : 'reject');
    setError(null);
    const t = toDateTimes(req.workDate, arrival, departure);
    try {
      await api.post(`/corrections/${req.requestId}/decision`, {
        approve,
        comment: comment.trim() || null,
        arrival: approve && !markAbsent ? t.arrival : null,
        departure: approve && !markAbsent ? t.departure : null,
        markAbsent: approve && markAbsent,
        version: req.version,
      });
      notifySuccess(approve ? 'Request approved and the record was corrected.' : 'Request rejected. The employee was notified.', approve ? 'Approved' : 'Rejected');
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
    <Modal opened onClose={onClose} title={<Text fw={700}>Correction request #{req.requestId}</Text>} size="lg">
      <Stack>
        <Group justify="space-between">
          <div>
            <Text fw={600}>{req.employeeName}</Text>
            <Text size="sm" c="dimmed">
              {req.employeeId} · {req.departmentName}
            </Text>
          </div>
          <RequestBadge status={req.status} />
        </Group>
        <SimpleGrid cols={2}>
          <Card withBorder p="sm" shadow="none">
            <Text size="xs" c="dimmed">Recorded on {fmtDate(req.workDate)}</Text>
            <Group gap="xs" mt={4}>
              <Text fw={600}>{fmtTime(req.currentArrival)} → {fmtTime(req.currentDeparture)}</Text>
              {req.currentStatus ? <StatusBadge status={req.currentStatus} /> : <Badge variant="light" color="gray" size="sm">No record</Badge>}
            </Group>
          </Card>
          <Card withBorder p="sm" shadow="none" bg="var(--mantine-color-blue-0)">
            <Text size="xs" c="dimmed">Requested</Text>
            <Text fw={700} mt={4}>{fmtTime(req.requestedArrival)} → {fmtTime(req.requestedDeparture)}</Text>
          </Card>
        </SimpleGrid>
        <div>
          <Text size="xs" c="dimmed">Reason given by the employee</Text>
          <Text size="sm">{req.reason}</Text>
          <Text size="xs" c="dimmed" mt={4}>Submitted by {req.submittedBy} · {fmtDateTime(req.submittedAt)}</Text>
        </div>
        {!pending && (
          <Alert variant="light" color="gray">
            Reviewed by {req.reviewedBy} on {fmtDateTime(req.reviewedAt)}
            {req.reviewComment ? ` — “${req.reviewComment}”` : ''}
          </Alert>
        )}
        {pending && canDecide && (
          <>
            <Divider label="Decision" labelPosition="left" />
            {error && <Alert color="red" role="alert">{error}</Alert>}
            <Group grow>
              <TimeInput label="Approved arrival" value={arrival} onChange={(e) => setArrival(e.currentTarget.value)} disabled={markAbsent} />
              <TimeInput label="Approved departure" value={departure} onChange={(e) => setDeparture(e.currentTarget.value)} disabled={markAbsent} />
            </Group>
            <Checkbox label="Mark the employee absent for this day instead" checked={markAbsent} onChange={(e) => setMarkAbsent(e.currentTarget.checked)} />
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
        {pending && !canDecide && <Alert variant="light">Only HR can approve or reject requests. You can follow them here.</Alert>}
      </Stack>
    </Modal>
  );
}

export default function CorrectionsPage() {
  const { me } = useAuth();
  const { onNotification } = useStream();
  const [status, setStatus] = useState<string>('PENDING');
  const [q, setQ] = useState('');
  const [dq] = useDebouncedValue(q, 350);
  const [dept, setDept] = useState<string | null>(null);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [selected, setSelected] = useState<CorrectionRequest | null>(null);
  const hr = isHr(me);
  const { data, error, loading, reload } = useFetch<Page<CorrectionRequest>>('/corrections', {
    status: status === 'ALL' ? undefined : status,
    q: dq,
    departmentId: dept,
    page,
    size,
  });
  const counts = useFetch<Record<string, number>>(hr ? '/corrections/counts' : null);

  useEffect(() => onNotification(() => { reload(true); counts.reload(true); }), [onNotification, reload, counts]);

  const tab = (value: string, label: string) => (
    <Tabs.Tab value={value} rightSection={counts.data?.[value] ? <Badge size="xs" variant="light" color={value === 'PENDING' ? 'blue' : 'gray'}>{counts.data[value]}</Badge> : undefined}>
      {label}
    </Tabs.Tab>
  );

  return (
    <>
      <PageHeader
        title="Correction requests"
        subtitle={hr ? 'Review employee requests: approving corrects the record and keeps its history' : 'Requests from your department (read only)'}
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
        </Group>
        <ErrorAlert error={error} />
        {loading && !data ? (
          <TableSkeleton cols={7} />
        ) : !data || data.items.length === 0 ? (
          <EmptyState title="No requests" message={status === 'PENDING' ? 'There is nothing waiting for review.' : 'No request matches these filters.'} />
        ) : (
          <ScrollArea>
            <Table miw={960}>
              <Table.Thead>
                <Table.Tr>
                  <Table.Th>Submitted</Table.Th>
                  <Table.Th>Employee</Table.Th>
                  <Table.Th>Day</Table.Th>
                  <Table.Th>Recorded</Table.Th>
                  <Table.Th>Requested</Table.Th>
                  <Table.Th>Reason</Table.Th>
                  <Table.Th>Status</Table.Th>
                  <Table.Th />
                </Table.Tr>
              </Table.Thead>
              <Table.Tbody>
                {data.items.map((r) => (
                  <Table.Tr key={r.requestId} className="clickable-row" onClick={() => setSelected(r)}>
                    <Table.Td><Text size="sm">{fmtDateTime(r.submittedAt)}</Text></Table.Td>
                    <Table.Td>
                      <Text size="sm" fw={500}>{r.employeeName}</Text>
                      <Text size="xs" c="dimmed">{r.employeeId} · {r.departmentName}</Text>
                    </Table.Td>
                    <Table.Td><Text size="sm">{fmtDate(r.workDate)}</Text></Table.Td>
                    <Table.Td>
                      <Group gap={4} wrap="nowrap">
                        <Text size="sm">{fmtTime(r.currentArrival)}–{fmtTime(r.currentDeparture)}</Text>
                        {r.currentStatus && <StatusBadge status={r.currentStatus} />}
                      </Group>
                    </Table.Td>
                    <Table.Td><Text size="sm" fw={600}>{fmtTime(r.requestedArrival)}–{fmtTime(r.requestedDeparture)}</Text></Table.Td>
                    <Table.Td maw={240}><Text size="sm" lineClamp={2}>{r.reason}</Text></Table.Td>
                    <Table.Td><RequestBadge status={r.status} /></Table.Td>
                    <Table.Td>
                      <Button size="xs" variant={r.status === 'PENDING' && hr ? 'filled' : 'default'}>
                        {r.status === 'PENDING' && hr ? 'Review' : 'View'}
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
        req={selected}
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
