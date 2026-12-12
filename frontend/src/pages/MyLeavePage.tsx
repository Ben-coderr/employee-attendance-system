import { useState } from 'react';
import { Alert, Button, Card, Group, Modal, ScrollArea, SegmentedControl, Select, Stack, Table, Text, Textarea } from '@mantine/core';
import { DatePickerInput } from '@mantine/dates';
import { modals } from '@mantine/modals';
import { IconCalendar, IconPlus } from '@tabler/icons-react';
import dayjs from 'dayjs';
import { useFetch } from '../hooks/useFetch';
import { api, notifyError, notifySuccess, toApiError } from '../api/client';
import type { LeaveRequest, Page } from '../api/types';
import { EmptyState, ErrorAlert, PageHeader, TableSkeleton } from '../components/ui';
import { LEAVE_TYPES, LeaveTypeBadge, RequestBadge } from '../components/StatusBadge';
import { fmtDate, fmtDateTime } from '../lib/format';

export function leavePeriod(l: Pick<LeaveRequest, 'startDate' | 'endDate'>) {
  return l.startDate === l.endDate ? fmtDate(l.startDate) : `${fmtDate(l.startDate)} → ${fmtDate(l.endDate)}`;
}

function LeaveForm({ onCancel, onDone }: { onCancel: () => void; onDone: () => void }) {
  const [type, setType] = useState<string | null>('ANNUAL');
  const [range, setRange] = useState<[string | null, string | null]>([null, null]);
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const needsReason = type === 'UNPAID' || type === 'OTHER';

  const submit = async () => {
    const [from, to] = range;
    if (!type || !from) {
      setError('Choose the type and the days of your leave.');
      return;
    }
    if (needsReason && reason.trim().length < 5) {
      setError('Give a short reason for this type of leave.');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await api.post('/leave', {
        leaveType: type,
        startDate: dayjs(from).format('YYYY-MM-DD'),
        endDate: dayjs(to ?? from).format('YYYY-MM-DD'),
        reason: reason.trim() || null,
      });
      notifySuccess('Your request was sent to HR. You will be notified of the decision.', 'Leave requested');
      onDone();
    } catch (e) {
      setError(toApiError(e).message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <Stack>
      <Text size="sm" c="dimmed">
        Request planned leave in advance. On approved leave days you are not counted absent. For a day that is already over, use a
        correction request instead.
      </Text>
      {error && (
        <Alert color="red" role="alert">
          {error}
        </Alert>
      )}
      <Select
        label="Type of leave"
        data={Object.entries(LEAVE_TYPES).map(([value, m]) => ({ value, label: m.label }))}
        value={type}
        onChange={setType}
        allowDeselect={false}
        required
      />
      <DatePickerInput
        type="range"
        label="Days"
        description="Pick the first and the last day (a single click twice for one day)"
        placeholder="Choose the period"
        value={range}
        onChange={(v) => setRange(v as [string | null, string | null])}
        minDate={dayjs().format('YYYY-MM-DD')}
        maxDate={dayjs().add(1, 'year').format('YYYY-MM-DD')}
        allowSingleDateInRange
        valueFormat="D MMM YYYY"
        leftSection={<IconCalendar size={16} />}
        required
      />
      <Textarea
        label="Reason"
        description={needsReason ? 'Required for this type of leave' : 'Optional'}
        autosize
        minRows={2}
        maxLength={1000}
        value={reason}
        onChange={(e) => setReason(e.currentTarget.value)}
      />
      <Group justify="flex-end">
        <Button variant="default" onClick={onCancel}>
          Cancel
        </Button>
        <Button loading={busy} onClick={submit}>
          Send request
        </Button>
      </Group>
    </Stack>
  );
}

export default function MyLeavePage() {
  const [status, setStatus] = useState('ALL');
  const [open, setOpen] = useState(false);
  const { data, error, loading, reload } = useFetch<Page<LeaveRequest>>('/leave/mine', {
    status: status === 'ALL' ? undefined : status,
    size: 100,
  });
  const rows = data?.items ?? [];
  const today = dayjs().format('YYYY-MM-DD');

  const cancel = (l: LeaveRequest) =>
    modals.openConfirmModal({
      title: 'Cancel this leave?',
      children: <Text size="sm">Your leave {leavePeriod(l)} will be withdrawn.</Text>,
      labels: { confirm: 'Cancel leave', cancel: 'Keep it' },
      confirmProps: { color: 'red' },
      onConfirm: async () => {
        try {
          await api.post(`/leave/${l.leaveId}/cancel`);
          notifySuccess('Leave cancelled.');
          reload(true);
        } catch (e) {
          notifyError(e, 'Could not cancel');
        }
      },
    });

  return (
    <>
      <PageHeader
        title="My leave"
        subtitle="Request planned leave; HR approves it and the days are not counted as absences"
        actions={
          <Button leftSection={<IconPlus size={16} />} onClick={() => setOpen(true)}>
            Request leave
          </Button>
        }
      />
      <Card withBorder radius="md">
        <SegmentedControl
          mb="md"
          value={status}
          onChange={setStatus}
          data={[
            { value: 'ALL', label: 'All' },
            { value: 'PENDING', label: 'Pending' },
            { value: 'APPROVED', label: 'Approved' },
            { value: 'REJECTED', label: 'Rejected' },
            { value: 'CANCELLED', label: 'Cancelled' },
          ]}
          aria-label="Filter by leave status"
        />
        <ErrorAlert error={error} />
        {loading && !data ? (
          <TableSkeleton cols={6} />
        ) : rows.length === 0 ? (
          <EmptyState title="No leave requests" message="Plan a day off, a training or a medical appointment: request it here and HR will review it." />
        ) : (
          <ScrollArea>
            <Table miw={820}>
              <Table.Thead>
                <Table.Tr>
                  <Table.Th>Period</Table.Th>
                  <Table.Th>Type</Table.Th>
                  <Table.Th>Working days</Table.Th>
                  <Table.Th>Reason</Table.Th>
                  <Table.Th>Status</Table.Th>
                  <Table.Th>Review</Table.Th>
                  <Table.Th />
                </Table.Tr>
              </Table.Thead>
              <Table.Tbody>
                {rows.map((l) => (
                  <Table.Tr key={l.leaveId}>
                    <Table.Td>
                      <Text size="sm" fw={500}>
                        {leavePeriod(l)}
                      </Text>
                      <Text size="xs" c="dimmed">
                        sent {fmtDateTime(l.submittedAt)}
                      </Text>
                    </Table.Td>
                    <Table.Td>
                      <LeaveTypeBadge type={l.leaveType} />
                    </Table.Td>
                    <Table.Td>
                      <Text size="sm">{l.workingDays}</Text>
                    </Table.Td>
                    <Table.Td maw={240}>
                      <Text size="sm" lineClamp={2} c={l.reason ? undefined : 'dimmed'}>
                        {l.reason ?? '—'}
                      </Text>
                    </Table.Td>
                    <Table.Td>
                      <RequestBadge status={l.status} />
                    </Table.Td>
                    <Table.Td maw={220}>
                      {l.reviewedBy ? (
                        <>
                          <Text size="xs" c="dimmed">
                            {l.reviewedBy} · {fmtDateTime(l.reviewedAt)}
                          </Text>
                          {l.reviewComment && (
                            <Text size="sm" lineClamp={2}>
                              “{l.reviewComment}”
                            </Text>
                          )}
                        </>
                      ) : (
                        <Text size="sm" c="dimmed">
                          —
                        </Text>
                      )}
                    </Table.Td>
                    <Table.Td>
                      {(l.status === 'PENDING' || (l.status === 'APPROVED' && l.startDate > today)) && (
                        <Button size="xs" variant="subtle" color="red" onClick={() => cancel(l)}>
                          Cancel
                        </Button>
                      )}
                    </Table.Td>
                  </Table.Tr>
                ))}
              </Table.Tbody>
            </Table>
          </ScrollArea>
        )}
      </Card>
      <Modal opened={open} onClose={() => setOpen(false)} title="Request leave" size="md">
        {open && (
          <LeaveForm
            onCancel={() => setOpen(false)}
            onDone={() => {
              setOpen(false);
              reload(true);
            }}
          />
        )}
      </Modal>
    </>
  );
}
