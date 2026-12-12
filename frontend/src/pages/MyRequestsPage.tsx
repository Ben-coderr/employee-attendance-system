import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { Button, Card, Group, Modal, ScrollArea, SegmentedControl, Table, Text, Tooltip } from '@mantine/core';
import { modals } from '@mantine/modals';
import { IconPlus } from '@tabler/icons-react';
import { useFetch } from '../hooks/useFetch';
import { api, notifyError, notifySuccess } from '../api/client';
import type { CorrectionRequest } from '../api/types';
import { EmptyState, ErrorAlert, PageHeader, TableSkeleton } from '../components/ui';
import { RequestBadge, StatusBadge } from '../components/StatusBadge';
import { CorrectionForm } from '../components/CorrectionForm';
import { fmtDate, fmtDateTime, fmtTime } from '../lib/format';

export default function MyRequestsPage() {
  const [params, setParams] = useSearchParams();
  const [status, setStatus] = useState('ALL');
  const { data, error, loading, reload } = useFetch<CorrectionRequest[] | { items: CorrectionRequest[] }>('/corrections/mine', {
    status: status === 'ALL' ? undefined : status,
  });
  const rows = Array.isArray(data) ? data : (data?.items ?? []);
  const open = params.get('new') === '1';
  const closeForm = () => setParams({}, { replace: true });

  const cancel = (r: CorrectionRequest) =>
    modals.openConfirmModal({
      title: 'Cancel this request?',
      children: <Text size="sm">Your request for {fmtDate(r.workDate)} will be withdrawn. You can submit a new one later.</Text>,
      labels: { confirm: 'Cancel request', cancel: 'Keep it' },
      confirmProps: { color: 'red' },
      onConfirm: async () => {
        try {
          await api.post(`/corrections/${r.requestId}/cancel`);
          notifySuccess('Request cancelled.');
          reload(true);
        } catch (e) {
          notifyError(e, 'Could not cancel');
        }
      },
    });

  return (
    <>
      <PageHeader
        title="My correction requests"
        subtitle="Ask HR to correct a missed or wrong check-in / check-out"
        actions={
          <Button leftSection={<IconPlus size={16} />} onClick={() => setParams({ new: '1' })}>
            New request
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
          aria-label="Filter by request status"
        />
        <ErrorAlert error={error} />
        {loading && !data ? (
          <TableSkeleton cols={6} />
        ) : rows.length === 0 ? (
          <EmptyState title="No requests" message="When you forget to check in or out, submit a correction request and HR will review it." />
        ) : (
          <ScrollArea>
            <Table miw={860}>
              <Table.Thead>
                <Table.Tr>
                  <Table.Th>Day</Table.Th>
                  <Table.Th>Recorded</Table.Th>
                  <Table.Th>Requested</Table.Th>
                  <Table.Th>Reason</Table.Th>
                  <Table.Th>Status</Table.Th>
                  <Table.Th>Review</Table.Th>
                  <Table.Th />
                </Table.Tr>
              </Table.Thead>
              <Table.Tbody>
                {rows.map((r) => (
                  <Table.Tr key={r.requestId}>
                    <Table.Td>
                      <Text size="sm" fw={500}>
                        {fmtDate(r.workDate)}
                      </Text>
                      <Text size="xs" c="dimmed">
                        sent {fmtDateTime(r.submittedAt)}
                      </Text>
                    </Table.Td>
                    <Table.Td>
                      <Group gap={6} wrap="nowrap">
                        <Text size="sm">
                          {fmtTime(r.currentArrival)} → {fmtTime(r.currentDeparture)}
                        </Text>
                        {r.currentStatus && <StatusBadge status={r.currentStatus} />}
                      </Group>
                    </Table.Td>
                    <Table.Td>
                      <Text size="sm" fw={600}>
                        {fmtTime(r.requestedArrival)} → {fmtTime(r.requestedDeparture)}
                      </Text>
                    </Table.Td>
                    <Table.Td maw={260}>
                      <Tooltip label={r.reason} multiline w={300} openDelay={300}>
                        <Text size="sm" lineClamp={2}>
                          {r.reason}
                        </Text>
                      </Tooltip>
                    </Table.Td>
                    <Table.Td>
                      <RequestBadge status={r.status} />
                    </Table.Td>
                    <Table.Td maw={220}>
                      {r.reviewedBy ? (
                        <>
                          <Text size="xs" c="dimmed">
                            {r.reviewedBy} · {fmtDateTime(r.reviewedAt)}
                          </Text>
                          {r.reviewComment && (
                            <Text size="sm" lineClamp={2}>
                              “{r.reviewComment}”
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
                      {r.status === 'PENDING' && (
                        <Button size="xs" variant="subtle" color="red" onClick={() => cancel(r)}>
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

      <Modal opened={open} onClose={closeForm} title="New correction request" size="lg">
        {open && (
          <CorrectionForm
            initialDate={params.get('date')}
            initialArrival={params.get('arrival') ?? ''}
            initialDeparture={params.get('departure') ?? ''}
            onCancel={closeForm}
            onDone={() => {
              closeForm();
              reload(true);
            }}
          />
        )}
      </Modal>
    </>
  );
}
