import { useState } from 'react';
import { Alert, Badge, Button, Card, Code, Group, ScrollArea, Select, Table, Text, TextInput } from '@mantine/core';
import { useDebouncedValue } from '@mantine/hooks';
import { IconSearch, IconShieldCheck, IconShieldX } from '@tabler/icons-react';
import { useFetch } from '../hooks/useFetch';
import { api, notifyError } from '../api/client';
import type { AuditRow, Page } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { EmptyState, ErrorAlert, PageHeader, Pager, TableSkeleton } from '../components/ui';
import { DateRangeFilter } from '../components/Filters';
import { fmtDateTime } from '../lib/format';

const actionColor = (a: string) =>
  /FAIL|REJECT|DENIED|LOCK/.test(a) ? 'red' : /DELETE|DEACTIVAT|RESET/.test(a) ? 'orange' : /CORRECT|APPROV/.test(a) ? 'grape' : /LOGIN|LOGOUT/.test(a) ? 'gray' : 'blue';

export default function AuditPage() {
  const { me } = useAuth();
  const [from, setFrom] = useState<string | null>(null);
  const [to, setTo] = useState<string | null>(null);
  const [action, setAction] = useState<string | null>(null);
  const [actor, setActor] = useState('');
  const [q, setQ] = useState('');
  const [entityType, setEntityType] = useState<string | null>(null);
  const [da] = useDebouncedValue(actor, 350);
  const [dq] = useDebouncedValue(q, 350);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [verify, setVerify] = useState<{ chainValid: boolean; rowsChecked: number; [k: string]: unknown } | null>(null);
  const [verifying, setVerifying] = useState(false);
  const actions = useFetch<string[]>('/audit/actions');
  const { data, error, loading } = useFetch<Page<AuditRow>>('/audit', { from, to, action, actor: da, q: dq, entityType, page, size });
  const canVerify = me?.role === 'IT_ADMIN' || me?.role === 'HR_MANAGER';

  const runVerify = async () => {
    setVerifying(true);
    try {
      const r = await api.get('/audit/verify');
      setVerify(r.data);
    } catch (e) {
      notifyError(e, 'Verification failed');
    } finally {
      setVerifying(false);
    }
  };
  const reset = <T,>(fn: (v: T) => void) => (v: T) => { fn(v); setPage(0); };

  return (
    <>
      <PageHeader
        title="Audit log"
        subtitle="Tamper-evident journal of every sensitive action (hash chain)"
        actions={canVerify && <Button leftSection={<IconShieldCheck size={16} />} variant="light" loading={verifying} onClick={runVerify}>Verify integrity</Button>}
      />
      {verify && (
        <Alert mb="md" color={verify.chainValid ? 'teal' : 'red'} icon={verify.chainValid ? <IconShieldCheck size={18} /> : <IconShieldX size={18} />} title={verify.chainValid ? 'Audit chain is intact' : 'Audit chain is BROKEN'} withCloseButton onClose={() => setVerify(null)}>
          {verify.rowsChecked.toLocaleString('en-US')} entries checked.
          {!verify.chainValid && <Text size="sm">First invalid entry: {String(verify.firstInvalidId ?? verify.brokenAt ?? 'unknown')}</Text>}
        </Alert>
      )}
      <Card withBorder radius="md">
        <Group mb="md" align="flex-end" gap="sm" wrap="wrap">
          <DateRangeFilter from={from} to={to} onChange={(a, b) => { setFrom(a); setTo(b); setPage(0); }} />
          <Select label="Action" placeholder="All actions" data={actions.data ?? []} value={action} onChange={reset(setAction)} clearable searchable w={230} />
          <Select label="Entity" placeholder="All" data={['USER', 'EMPLOYEE', 'ATTENDANCE', 'CORRECTION', 'DEPARTMENT', 'SCHEDULE', 'SETTING', 'WORKSTATION', 'IMPORT']} value={entityType} onChange={reset(setEntityType)} clearable w={160} />
          <TextInput label="Actor" placeholder="username" value={actor} onChange={(e) => { setActor(e.currentTarget.value); setPage(0); }} w={150} />
          <TextInput label="Details" placeholder="Search text" leftSection={<IconSearch size={16} />} value={q} onChange={(e) => { setQ(e.currentTarget.value); setPage(0); }} w={200} />
        </Group>
        <ErrorAlert error={error} />
        {loading && !data ? <TableSkeleton cols={6} /> : !data?.items.length ? <EmptyState title="No entries" /> : (
          <ScrollArea>
            <Table miw={960}>
              <Table.Thead>
                <Table.Tr><Table.Th>#</Table.Th><Table.Th>When</Table.Th><Table.Th>Actor</Table.Th><Table.Th>Action</Table.Th><Table.Th>Entity</Table.Th><Table.Th>Details</Table.Th><Table.Th>IP</Table.Th></Table.Tr>
              </Table.Thead>
              <Table.Tbody>
                {data.items.map((a) => (
                  <Table.Tr key={a.id}>
                    <Table.Td><Text size="xs" c="dimmed">{a.id}</Text></Table.Td>
                    <Table.Td><Text size="sm" style={{ whiteSpace: 'nowrap' }}>{fmtDateTime(a.occurredAt)}</Text></Table.Td>
                    <Table.Td><Text size="sm" fw={500}>{a.actorUsername ?? 'system'}</Text></Table.Td>
                    <Table.Td><Badge variant="light" size="sm" color={actionColor(a.action)}>{a.action.replace(/_/g, ' ')}</Badge></Table.Td>
                    <Table.Td><Text size="sm">{a.entityType ?? '—'}</Text>{a.entityId && <Text size="xs" c="dimmed">{a.entityId}</Text>}</Table.Td>
                    <Table.Td maw={380}><Text size="sm" lineClamp={2}>{a.details}</Text></Table.Td>
                    <Table.Td><Code fz="xs">{a.ipAddress ?? ''}</Code></Table.Td>
                  </Table.Tr>
                ))}
              </Table.Tbody>
            </Table>
          </ScrollArea>
        )}
        {data && data.total > 0 && <Pager page={page} size={size} total={data.total} onPage={setPage} onSize={(s) => { setSize(s); setPage(0); }} />}
      </Card>
    </>
  );
}
