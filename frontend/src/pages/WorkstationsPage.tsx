import { useState } from 'react';
import { ActionIcon, Alert, Badge, Button, Card, Checkbox, Group, Menu, Modal, ScrollArea, Stack, Switch, Table, Text, TextInput } from '@mantine/core';
import { useForm } from '@mantine/form';
import { modals } from '@mantine/modals';
import { IconDeviceDesktop, IconDots, IconEdit, IconLink, IconPlus } from '@tabler/icons-react';
import { useFetch } from '../hooks/useFetch';
import { api, notifyError, notifySuccess, toApiError } from '../api/client';
import type { BrowserStatus, Workstation } from '../api/types';
import { EmptyState, ErrorAlert, PageHeader, TableSkeleton } from '../components/ui';
import { EmployeePicker } from '../components/EmployeePicker';
import { fmtDateTime, fmtRelative } from '../lib/format';

function WsForm({ ws, onDone, onCancel }: { ws?: Workstation; onDone: () => void; onCancel: () => void }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const form = useForm({
    initialValues: { name: ws?.name ?? '', location: ws?.location ?? '', assignedEmployeeId: ws?.assignedEmployeeId ?? (null as string | null), active: ws?.active ?? true, bindThisBrowser: !ws },
    validate: { name: (v) => (v.trim().length >= 2 && v.length <= 60 ? null : 'Name of 2–60 characters') },
  });
  const submit = form.onSubmit(async (v) => {
    setBusy(true);
    setError(null);
    try {
      if (ws) await api.put(`/workstations/${ws.id}`, { name: v.name.trim(), location: v.location, assignedEmployeeId: v.assignedEmployeeId ?? '', active: v.active });
      else await api.post('/workstations', { name: v.name.trim(), location: v.location, assignedEmployeeId: v.assignedEmployeeId, bindThisBrowser: v.bindThisBrowser });
      notifySuccess(ws ? 'Workstation updated.' : v.bindThisBrowser ? 'Workstation registered and bound to this browser.' : 'Workstation registered.');
      onDone();
    } catch (e) {
      setError(toApiError(e).message);
    } finally {
      setBusy(false);
    }
  });
  return (
    <form onSubmit={submit} noValidate>
      <Stack>
        {error && <Alert color="red" role="alert">{error}</Alert>}
        <TextInput label="Name" placeholder="PC-ACCUEIL-01" withAsterisk {...form.getInputProps('name')} />
        <TextInput label="Location" placeholder="Building A, reception" {...form.getInputProps('location')} />
        <EmployeePicker label="Assigned employee (optional)" placeholder="Shared workstation" value={form.values.assignedEmployeeId} onChange={(v) => form.setFieldValue('assignedEmployeeId', v)} />
        {ws ? (
          <Switch label="Active" {...form.getInputProps('active', { type: 'checkbox' })} />
        ) : (
          <Checkbox label="Bind this browser now (run this on the company PC itself)" {...form.getInputProps('bindThisBrowser', { type: 'checkbox' })} />
        )}
        <Group justify="flex-end">
          <Button variant="default" onClick={onCancel}>Cancel</Button>
          <Button type="submit" loading={busy}>Save</Button>
        </Group>
      </Stack>
    </form>
  );
}

export default function WorkstationsPage() {
  const { data, error, loading, reload } = useFetch<Workstation[]>('/workstations');
  const status = useFetch<BrowserStatus>('/attendance/workstation-status');
  const [editing, setEditing] = useState<Workstation | 'new' | null>(null);
  const b = status.data;

  const bind = (w: Workstation) =>
    modals.openConfirmModal({
      title: `Bind this browser to ${w.name}?`,
      children: <Text size="sm">This browser will be recognised as the workstation “{w.name}”. Only do this on the company computer itself.</Text>,
      labels: { confirm: 'Bind this browser', cancel: 'Cancel' },
      onConfirm: async () => {
        try {
          await api.post(`/workstations/${w.id}/bind-this-browser`);
          notifySuccess(`This browser is now ${w.name}.`);
          reload(true);
          status.reload(true);
        } catch (e) {
          notifyError(e);
        }
      },
    });

  return (
    <>
      <PageHeader title="Workstations" subtitle="Company computers allowed for check-in (hybrid check-in)" actions={<Button leftSection={<IconPlus size={16} />} onClick={() => setEditing('new')}>Register workstation</Button>} />
      {b && (
        <Alert mb="md" variant="light" color={b.registered ? 'teal' : 'gray'} icon={<IconDeviceDesktop size={18} />} title="This browser">
          {b.registered ? `Registered as ${b.name}${b.location ? ` (${b.location})` : ''}.` : 'Not registered as a workstation.'} Network: {b.networkAllowed ? 'company network' : 'outside the allowed networks'} · IP {b.clientIp}
          {b.workstationRequired ? ' · Check-in requires a registered workstation.' : ' · Workstation not required by the current settings.'}
        </Alert>
      )}
      <Card withBorder radius="md">
        <ErrorAlert error={error} />
        {loading && !data ? <TableSkeleton cols={6} /> : !data?.length ? <EmptyState title="No workstations" message="Register the company PCs employees use to check in." /> : (
          <ScrollArea>
            <Table miw={900}>
              <Table.Thead>
                <Table.Tr>
                  <Table.Th>Workstation</Table.Th>
                  <Table.Th>Assigned to</Table.Th>
                  <Table.Th>State</Table.Th>
                  <Table.Th>Registered</Table.Th>
                  <Table.Th>Last seen</Table.Th>
                  <Table.Th />
                </Table.Tr>
              </Table.Thead>
              <Table.Tbody>
                {data.map((w) => (
                  <Table.Tr key={w.id}>
                    <Table.Td>
                      <Group gap={6}>
                        <Text size="sm" fw={600}>{w.name}</Text>
                        {b?.workstationId === w.id && <Badge size="xs" color="teal">this browser</Badge>}
                      </Group>
                      <Text size="xs" c="dimmed">{w.location ?? '—'}</Text>
                    </Table.Td>
                    <Table.Td>{w.assignedEmployeeId ? <><Text size="sm">{w.assignedEmployeeName}</Text><Text size="xs" c="dimmed">{w.assignedEmployeeId}</Text></> : <Text size="sm" c="dimmed">Shared</Text>}</Table.Td>
                    <Table.Td><Badge variant="light" color={w.active ? 'green' : 'gray'}>{w.active ? 'Active' : 'Disabled'}</Badge></Table.Td>
                    <Table.Td><Text size="sm">{fmtDateTime(w.registeredAt)}</Text><Text size="xs" c="dimmed">by {w.registeredBy ?? '—'}</Text></Table.Td>
                    <Table.Td><Text size="sm">{w.lastSeenAt ? fmtRelative(w.lastSeenAt) : 'Never'}</Text><Text size="xs" c="dimmed">{w.lastIp ?? ''}</Text></Table.Td>
                    <Table.Td>
                      <Menu position="bottom-end">
                        <Menu.Target><ActionIcon variant="subtle" aria-label={`Actions for ${w.name}`}><IconDots size={18} /></ActionIcon></Menu.Target>
                        <Menu.Dropdown>
                          <Menu.Item leftSection={<IconEdit size={16} />} onClick={() => setEditing(w)}>Edit</Menu.Item>
                          <Menu.Item leftSection={<IconLink size={16} />} onClick={() => bind(w)}>Bind this browser</Menu.Item>
                        </Menu.Dropdown>
                      </Menu>
                    </Table.Td>
                  </Table.Tr>
                ))}
              </Table.Tbody>
            </Table>
          </ScrollArea>
        )}
      </Card>
      <Modal opened={editing !== null} onClose={() => setEditing(null)} title={editing === 'new' ? 'Register workstation' : 'Edit workstation'}>
        {editing !== null && <WsForm ws={editing === 'new' ? undefined : editing} onCancel={() => setEditing(null)} onDone={() => { setEditing(null); reload(true); status.reload(true); }} />}
      </Modal>
    </>
  );
}
