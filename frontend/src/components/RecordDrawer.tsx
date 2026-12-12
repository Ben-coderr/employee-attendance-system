import { useEffect, useState } from 'react';
import { Alert, Anchor, Badge, Button, Divider, Drawer, Group, SimpleGrid, Skeleton, Stack, Text, Textarea, Timeline } from '@mantine/core';
import { TimeInput } from '@mantine/dates';
import { useForm } from '@mantine/form';
import { IconHistory, IconPencil } from '@tabler/icons-react';
import { Link } from 'react-router-dom';
import { api, toApiError, notifySuccess } from '../api/client';
import type { AttendanceRecord, CorrectionHistory } from '../api/types';
import { fmtDate, fmtDateTime, fmtMinutes, fmtTime } from '../lib/format';
import { RecordBadges, StatusBadge } from './StatusBadge';
import { toDateTimes } from './CorrectionForm';

interface Detail {
  record: AttendanceRecord;
  corrections: CorrectionHistory[];
}

function Field({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div>
      <Text size="xs" c="dimmed">
        {label}
      </Text>
      <Text size="sm" fw={500} component="div">
        {children}
      </Text>
    </div>
  );
}

/** Record detail with its correction history; HR can correct it directly (reason required, optimistic version check). */
export function RecordDrawer({
  recordId,
  onClose,
  canCorrect,
  onChanged,
}: {
  recordId: number | null;
  onClose: () => void;
  canCorrect: boolean;
  onChanged?: () => void;
}) {
  const [detail, setDetail] = useState<Detail | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [editing, setEditing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const form = useForm({
    initialValues: { arrival: '', departure: '', reason: '' },
    validate: {
      reason: (v) => (v.trim().length < 10 ? 'Give a reason of at least 10 characters' : null),
    },
  });

  const load = async (id: number) => {
    setDetail(null);
    setLoadError(null);
    try {
      const r = await api.get<Detail>(`/attendance/${id}`);
      setDetail(r.data);
      form.setValues({
        arrival: r.data.record.arrivalTime ? fmtTime(r.data.record.arrivalTime) : '',
        departure: r.data.record.departureTime ? fmtTime(r.data.record.departureTime) : '',
        reason: '',
      });
    } catch (e) {
      setLoadError(toApiError(e).message);
    }
  };

  useEffect(() => {
    setEditing(false);
    setError(null);
    if (recordId) load(recordId);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [recordId]);

  const r = detail?.record;

  const save = form.onSubmit(async (v) => {
    if (!r) return;
    setBusy(true);
    setError(null);
    const t = toDateTimes(r.workDate, v.arrival, v.departure);
    try {
      await api.put(`/attendance/${r.recordId}/correction`, {
        arrival: t.arrival,
        departure: t.departure,
        reason: v.reason.trim(),
        version: r.version,
      });
      notifySuccess('The record was corrected and the change was logged.', 'Record corrected');
      setEditing(false);
      await load(r.recordId);
      onChanged?.();
    } catch (e) {
      setError(toApiError(e).message);
    } finally {
      setBusy(false);
    }
  });

  return (
    <Drawer opened={recordId !== null} onClose={onClose} position="right" size="lg" title={<Text fw={700}>Attendance record</Text>}>
      {loadError && <Alert color="red">{loadError}</Alert>}
      {!r && !loadError && <Skeleton h={300} />}
      {r && (
        <Stack>
          <Group justify="space-between" align="flex-start">
            <div>
              <Anchor component={Link} to={`/employees/${r.employeeId}`} fw={700} fz="lg">
                {r.fullName}
              </Anchor>
              <Text size="sm" c="dimmed">
                {r.employeeId} · {r.departmentName}
              </Text>
            </div>
            <RecordBadges r={r} />
          </Group>
          <SimpleGrid cols={{ base: 2, sm: 3 }} spacing="sm">
            <Field label="Date">{fmtDate(r.workDate)}</Field>
            <Field label="Shift">
              {fmtTime(r.scheduledStart)}–{fmtTime(r.scheduledEnd)} ({r.scheduleId})
            </Field>
            <Field label="Source">
              <Badge variant="light" color="gray" size="sm">
                {r.source.replace(/_/g, ' ')}
              </Badge>
            </Field>
            <Field label="Arrival">{fmtTime(r.arrivalTime)}</Field>
            <Field label="Departure">{fmtTime(r.departureTime)}</Field>
            <Field label="Worked">{fmtMinutes(r.workedMinutes)}</Field>
            <Field label="Late">{(r.lateMinutes ?? 0) > 0 ? fmtMinutes(r.lateMinutes) : '—'}</Field>
            <Field label="Early leave">{(r.earlyLeaveMinutes ?? 0) > 0 ? fmtMinutes(r.earlyLeaveMinutes) : '—'}</Field>
            <Field label="Original status">{r.legacyStatus ?? '—'}</Field>
            {(r.checkinWorkstation || r.checkoutWorkstation) && (
              <Field label="Workstation">
                {r.checkinWorkstation ?? '—'} / {r.checkoutWorkstation ?? '—'}
              </Field>
            )}
          </SimpleGrid>

          {canCorrect && !editing && (
            <Button leftSection={<IconPencil size={16} />} variant="light" onClick={() => setEditing(true)}>
              Correct this record
            </Button>
          )}
          {editing && (
            <form onSubmit={save} noValidate>
              <Stack gap="sm" p="md" bg="var(--mantine-color-gray-0)" style={{ borderRadius: 8 }}>
                <Text fw={600}>Manual correction</Text>
                {error && (
                  <Alert color="red" variant="light" role="alert">
                    {error}
                  </Alert>
                )}
                <Group grow>
                  <TimeInput label="Arrival" {...form.getInputProps('arrival')} />
                  <TimeInput label="Departure" {...form.getInputProps('departure')} />
                </Group>
                <Text size="xs" c="dimmed">
                  Leave both times empty to mark the employee absent. Status and late minutes are recalculated.
                </Text>
                <Textarea label="Reason" withAsterisk autosize minRows={2} {...form.getInputProps('reason')} />
                <Group justify="flex-end">
                  <Button variant="default" onClick={() => setEditing(false)}>
                    Cancel
                  </Button>
                  <Button type="submit" loading={busy}>
                    Save correction
                  </Button>
                </Group>
              </Stack>
            </form>
          )}

          <Divider label="Correction history" labelPosition="left" />
          {detail!.corrections.length === 0 ? (
            <Text size="sm" c="dimmed">
              This record has never been corrected.
            </Text>
          ) : (
            <Timeline bulletSize={22}>
              {detail!.corrections.map((c) => (
                <Timeline.Item key={c.correctionId} bullet={<IconHistory size={12} />} title={<Text size="sm" fw={600}>{fmtDateTime(c.correctedAt)} · {c.correctedBy}</Text>}>
                  <Group gap={6} mt={4}>
                    <Text size="sm">
                      {fmtTime(c.oldArrival)}–{fmtTime(c.oldDeparture)}
                    </Text>
                    <StatusBadge status={c.oldStatus} />
                    <Text size="sm">→</Text>
                    <Text size="sm" fw={600}>
                      {fmtTime(c.newArrival)}–{fmtTime(c.newDeparture)}
                    </Text>
                    <StatusBadge status={c.newStatus} />
                  </Group>
                  <Text size="xs" c="dimmed" mt={4}>
                    {c.reason.startsWith('Request #') ? '' : c.requestId ? `Request #${c.requestId} · ` : 'Direct correction · '}
                    {c.reason}
                  </Text>
                </Timeline.Item>
              ))}
            </Timeline>
          )}
        </Stack>
      )}
    </Drawer>
  );
}
