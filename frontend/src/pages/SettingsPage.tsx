import { useState } from 'react';
import { ActionIcon, Alert, Badge, Button, Card, Code, Group, Modal, ScrollArea, Stack, Table, Text, TextInput, Tooltip } from '@mantine/core';
import { IconEdit, IconInfoCircle } from '@tabler/icons-react';
import { useFetch } from '../hooks/useFetch';
import { api, notifySuccess, toApiError } from '../api/client';
import type { Setting } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { EmptyState, ErrorAlert, PageHeader, TableSkeleton } from '../components/ui';

export default function SettingsPage() {
  const { me } = useAuth();
  const canEdit = me?.role === 'IT_ADMIN';
  const { data, error, loading, reload } = useFetch<Setting[]>('/settings');
  const [editing, setEditing] = useState<Setting | null>(null);
  const [value, setValue] = useState('');
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState<string | null>(null);

  const open = (s: Setting) => {
    setEditing(s);
    setValue(s.value);
    setErr(null);
  };
  const save = async () => {
    if (!editing) return;
    setBusy(true);
    setErr(null);
    try {
      await api.put(`/settings/${encodeURIComponent(editing.key)}`, { value });
      notifySuccess(`${editing.key} updated.`);
      setEditing(null);
      reload(true);
    } catch (e) {
      setErr(toApiError(e).message);
    } finally {
      setBusy(false);
    }
  };

  return (
    <>
      <PageHeader title="System settings" subtitle="Check-in rules, working calendar and day closing" />
      {!canEdit && (
        <Alert mb="md" variant="light" icon={<IconInfoCircle size={18} />}>Read-only view. Only the IT administrator can change settings.</Alert>
      )}
      <Card withBorder radius="md">
        <ErrorAlert error={error} />
        {loading && !data ? <TableSkeleton cols={4} /> : !data?.length ? <EmptyState title="No settings" /> : (
          <ScrollArea>
            <Table miw={820}>
              <Table.Thead>
                <Table.Tr><Table.Th>Setting</Table.Th><Table.Th>Value</Table.Th><Table.Th>Last changed by</Table.Th>{canEdit && <Table.Th />}</Table.Tr>
              </Table.Thead>
              <Table.Tbody>
                {data.map((s) => (
                  <Table.Tr key={s.key}>
                    <Table.Td maw={420}>
                      <Group gap={6}><Code>{s.key}</Code>{!s.editable && <Badge size="xs" variant="outline" color="gray">system</Badge>}</Group>
                      <Text size="xs" c="dimmed" mt={4}>{s.description}</Text>
                    </Table.Td>
                    <Table.Td maw={360}><Text size="sm" fw={600} style={{ wordBreak: 'break-all' }}>{s.value === '' ? <Text span c="dimmed">(empty)</Text> : s.value}</Text></Table.Td>
                    <Table.Td>{s.updatedBy ?? '—'}</Table.Td>
                    {canEdit && (
                      <Table.Td>
                        {s.editable && (
                          <Tooltip label="Edit"><ActionIcon variant="subtle" aria-label={`Edit ${s.key}`} onClick={() => open(s)}><IconEdit size={18} /></ActionIcon></Tooltip>
                        )}
                      </Table.Td>
                    )}
                  </Table.Tr>
                ))}
              </Table.Tbody>
            </Table>
          </ScrollArea>
        )}
      </Card>
      <Modal opened={!!editing} onClose={() => setEditing(null)} title={editing ? `Edit ${editing.key}` : ''}>
        {editing && (
          <Stack>
            <Text size="sm" c="dimmed">{editing.description}</Text>
            {err && <Alert color="red" role="alert">{err}</Alert>}
            <TextInput label="Value" value={value} onChange={(e) => setValue(e.currentTarget.value)} data-autofocus />
            <Group justify="flex-end">
              <Button variant="default" onClick={() => setEditing(null)}>Cancel</Button>
              <Button onClick={save} loading={busy} disabled={value === editing.value}>Save</Button>
            </Group>
          </Stack>
        )}
      </Modal>
    </>
  );
}
