import { useState } from 'react';
import { Alert, Badge, Button, Card, Group, Modal, NumberInput, SimpleGrid, Stack, Switch, Text, TextInput, ThemeIcon } from '@mantine/core';
import { TimeInput } from '@mantine/dates';
import { useForm } from '@mantine/form';
import { useNavigate } from 'react-router-dom';
import { IconClock, IconEdit, IconMoon, IconPlus, IconUsersPlus } from '@tabler/icons-react';
import { useFetch } from '../hooks/useFetch';
import { api, fieldErrorsOf, notifySuccess, toApiError } from '../api/client';
import type { Schedule } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { isHrManager } from '../auth/roles';
import { EmptyState, ErrorAlert, PageHeader } from '../components/ui';
import { EmployeeMultiPicker } from '../components/EmployeePicker';
import { fmtTime } from '../lib/format';
import { Skeleton } from '@mantine/core';

function ScheduleForm({ schedule, onDone, onCancel }: { schedule?: Schedule; onDone: () => void; onCancel: () => void }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const form = useForm({
    initialValues: {
      scheduleId: schedule?.scheduleId ?? '',
      name: schedule?.name ?? '',
      startTime: schedule ? fmtTime(schedule.startTime) : '08:00',
      endTime: schedule ? fmtTime(schedule.endTime) : '16:00',
      plannedHours: schedule?.plannedHours ?? 8,
      graceMinutes: schedule?.graceMinutes ?? 0,
      active: schedule?.active ?? true,
    },
    validate: {
      scheduleId: (v) => (schedule || /^[A-Z0-9-]{3,20}$/.test(v.trim().toUpperCase()) ? null : 'Use 3–20 letters, digits or dashes (e.g. DAY-0900)'),
      name: (v) => (v.trim() ? null : 'Enter a name'),
      startTime: (v) => (/^\d{2}:\d{2}$/.test(v) ? null : 'HH:mm'),
      endTime: (v, all) => (!/^\d{2}:\d{2}$/.test(v) ? 'HH:mm' : v === all.startTime ? 'End must differ from start' : null),
      plannedHours: (v) => (v > 0 && v <= 24 ? null : 'Between 0 and 24'),
      graceMinutes: (v) => (v >= 0 && v <= 120 ? null : 'Between 0 and 120'),
    },
  });
  const submit = form.onSubmit(async (v) => {
    setBusy(true);
    setError(null);
    try {
      const body = { ...v, scheduleId: v.scheduleId.trim().toUpperCase(), startTime: v.startTime + ':00', endTime: v.endTime + ':00' };
      if (schedule) await api.put(`/schedules/${schedule.scheduleId}`, body);
      else await api.post('/schedules', body);
      notifySuccess(schedule ? 'Schedule updated.' : 'Schedule created.');
      onDone();
    } catch (e) {
      const err = toApiError(e);
      form.setErrors(fieldErrorsOf(err));
      setError(err.message);
    } finally {
      setBusy(false);
    }
  });
  return (
    <form onSubmit={submit} noValidate>
      <Stack>
        {error && <Alert color="red">{error}</Alert>}
        <SimpleGrid cols={2}>
          <TextInput label="Schedule ID" placeholder="DAY-0900" withAsterisk disabled={!!schedule} {...form.getInputProps('scheduleId')} />
          <TextInput label="Name" withAsterisk {...form.getInputProps('name')} />
          <TimeInput label="Start" withAsterisk {...form.getInputProps('startTime')} />
          <TimeInput label="End" withAsterisk {...form.getInputProps('endTime')} />
          <NumberInput label="Planned hours" min={0.5} max={24} step={0.5} decimalScale={2} {...form.getInputProps('plannedHours')} />
          <NumberInput label="Grace period (minutes)" min={0} max={120} {...form.getInputProps('graceMinutes')} />
        </SimpleGrid>
        <Switch label="Active" {...form.getInputProps('active', { type: 'checkbox' })} />
        <Text size="xs" c="dimmed">
          An end time earlier than the start time means the shift crosses midnight. Changes apply to future days only.
        </Text>
        <Group justify="flex-end">
          <Button variant="default" onClick={onCancel}>Cancel</Button>
          <Button type="submit" loading={busy}>Save</Button>
        </Group>
      </Stack>
    </form>
  );
}

function AssignForm({ schedule, onDone, onCancel }: { schedule: Schedule; onDone: () => void; onCancel: () => void }) {
  const [ids, setIds] = useState<string[]>([]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const submit = async () => {
    setBusy(true);
    setError(null);
    try {
      const res = await api.post<{ message?: string; updated?: number }>(`/schedules/${schedule.scheduleId}/assign`, { employeeIds: ids });
      notifySuccess(res.data?.message ?? `${ids.length} employee(s) moved to ${schedule.name}.`);
      onDone();
    } catch (e) {
      setError(toApiError(e).message);
    } finally {
      setBusy(false);
    }
  };
  return (
    <Stack>
      {error && <Alert color="red">{error}</Alert>}
      <EmployeeMultiPicker value={ids} onChange={setIds} label={`Employees to move to ${schedule.name}`} />
      <Group justify="flex-end">
        <Button variant="default" onClick={onCancel}>Cancel</Button>
        <Button onClick={submit} loading={busy} disabled={ids.length === 0}>
          Assign {ids.length || ''}
        </Button>
      </Group>
    </Stack>
  );
}

export default function SchedulesPage() {
  const { me } = useAuth();
  const navigate = useNavigate();
  const { data, error, loading, reload } = useFetch<Schedule[]>('/schedules');
  const [editing, setEditing] = useState<Schedule | 'new' | null>(null);
  const [assigning, setAssigning] = useState<Schedule | null>(null);
  const hrm = isHrManager(me);

  return (
    <>
      <PageHeader
        title="Work schedules"
        subtitle="Shifts, grace periods and employee assignment"
        actions={hrm && <Button leftSection={<IconPlus size={16} />} onClick={() => setEditing('new')}>New schedule</Button>}
      />
      <ErrorAlert error={error} />
      {loading && !data ? (
        <SimpleGrid cols={{ base: 1, sm: 2, lg: 4 }}>{[1, 2, 3, 4].map((i) => <Skeleton key={i} h={190} />)}</SimpleGrid>
      ) : !data?.length ? (
        <EmptyState title="No schedules" />
      ) : (
        <SimpleGrid cols={{ base: 1, sm: 2, lg: 4 }}>
          {data.map((s) => (
            <Card key={s.scheduleId} withBorder radius="md" p="lg">
              <Group justify="space-between" align="flex-start" mb="xs">
                <ThemeIcon variant="light" size={40} radius="md" color={s.crossesMidnight ? 'indigo' : 'blue'}>
                  {s.crossesMidnight ? <IconMoon size={22} /> : <IconClock size={22} />}
                </ThemeIcon>
                <Badge color={s.active ? 'green' : 'gray'} variant="light">{s.active ? 'Active' : 'Inactive'}</Badge>
              </Group>
              <Text fw={700}>{s.name}</Text>
              <Text size="xs" c="dimmed" mb="sm">{s.scheduleId}</Text>
              <Text fz={26} fw={700} className="clock">
                {fmtTime(s.startTime)} – {fmtTime(s.endTime)}
              </Text>
              <Text size="sm" c="dimmed">
                {s.plannedHours} h planned · {s.graceMinutes ? `${s.graceMinutes} min grace` : 'no grace period'}
              </Text>
              <Button variant="subtle" px={0} mt="xs" onClick={() => navigate(`/employees?scheduleId=${s.scheduleId}`)}>
                {s.employees} employees
              </Button>
              {hrm && (
                <Group gap="xs" mt="sm">
                  <Button size="xs" variant="light" leftSection={<IconEdit size={14} />} onClick={() => setEditing(s)}>Edit</Button>
                  <Button size="xs" variant="default" leftSection={<IconUsersPlus size={14} />} onClick={() => setAssigning(s)}>Assign</Button>
                </Group>
              )}
            </Card>
          ))}
        </SimpleGrid>
      )}
      <Modal opened={editing !== null} onClose={() => setEditing(null)} title={editing === 'new' ? 'New schedule' : 'Edit schedule'} size="lg">
        {editing !== null && (
          <ScheduleForm schedule={editing === 'new' ? undefined : editing} onCancel={() => setEditing(null)} onDone={() => { setEditing(null); reload(true); }} />
        )}
      </Modal>
      <Modal opened={assigning !== null} onClose={() => setAssigning(null)} title="Assign employees" size="lg">
        {assigning && <AssignForm schedule={assigning} onCancel={() => setAssigning(null)} onDone={() => { setAssigning(null); reload(true); }} />}
      </Modal>
    </>
  );
}
