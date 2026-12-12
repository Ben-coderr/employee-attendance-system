import { useState } from 'react';
import { ActionIcon, Alert, Badge, Button, Card, Code, CopyButton, Group, Menu, Modal, ScrollArea, Select, SimpleGrid, Stack, Table, Text, TextInput, Tooltip } from '@mantine/core';
import { useForm } from '@mantine/form';
import { useDebouncedValue } from '@mantine/hooks';
import { modals } from '@mantine/modals';
import { IconCheck, IconCopy, IconDots, IconEdit, IconKey, IconLock, IconLockOpen, IconPlus, IconSearch, IconUserCheck, IconUserOff, IconUsers, IconLogin, IconAlertTriangle, IconDeviceDesktop } from '@tabler/icons-react';
import { useFetch } from '../hooks/useFetch';
import { api, fieldErrorsOf, notifyError, notifySuccess, toApiError } from '../api/client';
import type { Page, RoleInfo, UserRow } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { ALL_ROLES, ROLE_LABELS } from '../auth/roles';
import { EmptyState, ErrorAlert, PageHeader, Pager, SortTh, sortRows, StatCard, TableSkeleton, type SortDir } from '../components/ui';
import { EmployeePicker } from '../components/EmployeePicker';
import { fmtDateTime, fmtRelative } from '../lib/format';

const ROLE_COLOR: Record<string, string> = { EMPLOYEE: 'gray', DEPT_MANAGER: 'violet', HR_ASSISTANT: 'cyan', HR_MANAGER: 'blue', MANAGEMENT: 'indigo', IT_ADMIN: 'red' };

function UserForm({ user, onDone, onCancel }: { user?: UserRow; onDone: (temp?: { username: string; password: string }) => void; onCancel: () => void }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const form = useForm({
    initialValues: { username: user?.username ?? '', email: user?.email ?? '', role: (user?.role ?? 'EMPLOYEE') as string, employeeId: user?.employeeId ?? (null as string | null) },
    validate: {
      username: (v) => (user || /^[a-z0-9._-]{3,50}$/.test(v.trim()) ? null : '3–50 lowercase letters, digits, dot, dash or underscore'),
      email: (v) => (!v || /^\S+@\S+\.\S+$/.test(v) ? null : 'Invalid e-mail'),
      employeeId: (v, all) => ((all.role === 'EMPLOYEE' || all.role === 'DEPT_MANAGER') && !v ? 'This role needs a linked employee' : null),
    },
  });
  const submit = form.onSubmit(async (v) => {
    setBusy(true);
    setError(null);
    try {
      const body = { username: v.username.trim(), email: v.email || '', role: v.role, employeeId: v.employeeId ?? '' };
      if (user) {
        await api.put(`/users/${user.userId}`, body);
        notifySuccess('User updated.');
        onDone();
      } else {
        const res = await api.post<{ user: UserRow; temporaryPassword: string }>('/users', body);
        notifySuccess(`Account ${res.data.user.username} created.`);
        onDone({ username: res.data.user.username, password: res.data.temporaryPassword });
      }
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
        {error && <Alert color="red" role="alert">{error}</Alert>}
        <TextInput label="Username" withAsterisk disabled={!!user} placeholder="firstname.lastname" {...form.getInputProps('username')} />
        <TextInput label="E-mail" placeholder="name@company.dz" {...form.getInputProps('email')} />
        <Select label="Role" withAsterisk allowDeselect={false} data={ALL_ROLES.map((r) => ({ value: r, label: ROLE_LABELS[r] }))} {...form.getInputProps('role')} />
        <EmployeePicker label="Linked employee" value={form.values.employeeId} onChange={(v) => form.setFieldValue('employeeId', v)} error={form.errors.employeeId} />
        {!user && <Text size="xs" c="dimmed">A temporary password is generated. The user must change it at first sign-in.</Text>}
        <Group justify="flex-end">
          <Button variant="default" onClick={onCancel}>Cancel</Button>
          <Button type="submit" loading={busy}>{user ? 'Save' : 'Create account'}</Button>
        </Group>
      </Stack>
    </form>
  );
}

export default function UsersPage() {
  const { me } = useAuth();
  const [q, setQ] = useState('');
  const [dq] = useDebouncedValue(q, 350);
  const [role, setRole] = useState<string | null>(null);
  const [active, setActive] = useState<string | null>(null);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [sort, setSort] = useState('username');
  const [dir, setDir] = useState<SortDir>('asc');
  const [editing, setEditing] = useState<UserRow | 'new' | null>(null);
  const [temp, setTemp] = useState<{ username: string; password: string } | null>(null);
  const { data, error, loading, reload } = useFetch<Page<UserRow>>('/users', { q: dq, role, active, page, size });
  const roles = useFetch<RoleInfo[]>('/roles');
  const activity = useFetch<Record<string, number>>('/system/activity');

  const onSort = (f: string) => {
    if (f === sort) setDir(dir === 'asc' ? 'desc' : 'asc');
    else { setSort(f); setDir('asc'); }
  };

  const action = (u: UserRow, kind: 'deactivate' | 'activate' | 'unlock' | 'reset-password') => {
    const text = {
      deactivate: [`Deactivate ${u.username}?`, 'The user can no longer sign in and open sessions are revoked.', 'Deactivate', 'red'],
      activate: [`Reactivate ${u.username}?`, 'The user will be able to sign in again.', 'Reactivate', 'teal'],
      unlock: [`Unlock ${u.username}?`, 'Failed sign-in attempts are reset.', 'Unlock', 'blue'],
      'reset-password': [`Reset the password of ${u.username}?`, 'A new temporary password is generated; the user must change it at next sign-in. Remembered sessions are revoked.', 'Reset password', 'orange'],
    }[kind];
    modals.openConfirmModal({
      title: text[0],
      children: <Text size="sm">{text[1]}</Text>,
      labels: { confirm: text[2], cancel: 'Cancel' },
      confirmProps: { color: text[3] },
      onConfirm: async () => {
        try {
          const res = await api.post<{ temporaryPassword?: string; user?: UserRow }>(`/users/${u.userId}/${kind}`);
          if (kind === 'reset-password' && res.data.temporaryPassword) setTemp({ username: u.username, password: res.data.temporaryPassword });
          else notifySuccess(`${u.username}: ${text[2].toLowerCase()} done.`);
          reload(true);
          activity.reload(true);
        } catch (e) {
          notifyError(e);
        }
      },
    });
  };

  const a = activity.data;
  return (
    <>
      <PageHeader title="Users & roles" subtitle="Accounts, roles and access control" actions={<Button leftSection={<IconPlus size={16} />} onClick={() => setEditing('new')}>New user</Button>} />
      <SimpleGrid cols={{ base: 2, md: 5 }} mb="md">
        <StatCard loading={!a} label="Users" value={a?.totalUsers ?? '—'} hint={`${a?.activeUsers ?? '—'} active`} icon={<IconUsers size={22} />} />
        <StatCard loading={!a} label="Locked" value={a?.lockedUsers ?? '—'} icon={<IconLock size={22} />} color="orange" onClick={() => setActive(null)} />
        <StatCard loading={!a} label="Sign-ins (24 h)" value={a?.logins24h ?? '—'} icon={<IconLogin size={22} />} color="teal" />
        <StatCard loading={!a} label="Failed sign-ins (24 h)" value={a?.failedLogins24h ?? '—'} icon={<IconAlertTriangle size={22} />} color="red" />
        <StatCard loading={!a} label="Rejected check-ins (7 d)" value={a?.rejectedCheckins7d ?? '—'} hint={`${a?.activeWorkstations ?? '—'} active workstations`} icon={<IconDeviceDesktop size={22} />} color="grape" />
      </SimpleGrid>
      <Group gap="xs" mb="md">
        {(roles.data ?? []).map((r) => (
          <Tooltip key={r.code} label={r.description} multiline w={260}>
            <Badge size="lg" variant={role === r.code ? 'filled' : 'light'} color={ROLE_COLOR[r.code]} style={{ cursor: 'pointer' }} onClick={() => { setRole(role === r.code ? null : r.code); setPage(0); }}>
              {r.label} · {r.users}
            </Badge>
          </Tooltip>
        ))}
      </Group>
      <Card withBorder radius="md">
        <Group mb="md" align="flex-end" gap="sm">
          <TextInput label="Search" placeholder="Username, e-mail or employee" leftSection={<IconSearch size={16} />} value={q} onChange={(e) => { setQ(e.currentTarget.value); setPage(0); }} w={260} />
          <Select label="Role" placeholder="All roles" clearable data={ALL_ROLES.map((r) => ({ value: r, label: ROLE_LABELS[r] }))} value={role} onChange={(v) => { setRole(v); setPage(0); }} w={200} />
          <Select label="State" placeholder="All" clearable data={[{ value: 'true', label: 'Active' }, { value: 'false', label: 'Deactivated' }]} value={active} onChange={(v) => { setActive(v); setPage(0); }} w={150} />
        </Group>
        <ErrorAlert error={error} />
        {loading && !data ? <TableSkeleton cols={7} /> : !data || data.items.length === 0 ? <EmptyState title="No users" /> : (
          <ScrollArea>
            <Table miw={980}>
              <Table.Thead>
                <Table.Tr>
                  <SortTh field="username" sort={sort} dir={dir} onSort={onSort}>User</SortTh>
                  <SortTh field="role" sort={sort} dir={dir} onSort={onSort}>Role</SortTh>
                  <SortTh field="employeeName" sort={sort} dir={dir} onSort={onSort}>Employee</SortTh>
                  <Table.Th>State</Table.Th>
                  <SortTh field="lastLoginAt" sort={sort} dir={dir} onSort={onSort}>Last sign-in</SortTh>
                  <SortTh field="createdAt" sort={sort} dir={dir} onSort={onSort}>Created</SortTh>
                  <Table.Th />
                </Table.Tr>
              </Table.Thead>
              <Table.Tbody>
                {sortRows(data.items, sort, dir).map((u) => (
                  <Table.Tr key={u.userId}>
                    <Table.Td>
                      <Text size="sm" fw={600}>{u.username}</Text>
                      <Text size="xs" c="dimmed">{u.email ?? '—'}</Text>
                    </Table.Td>
                    <Table.Td><Badge variant="light" color={ROLE_COLOR[u.role]}>{u.roleLabel}</Badge></Table.Td>
                    <Table.Td>
                      {u.employeeId ? (<><Text size="sm">{u.employeeName}</Text><Text size="xs" c="dimmed">{u.employeeId} · {u.departmentName}</Text></>) : <Text size="sm" c="dimmed">—</Text>}
                    </Table.Td>
                    <Table.Td>
                      <Group gap={4}>
                        <Badge size="sm" variant="light" color={u.active ? 'green' : 'gray'}>{u.active ? 'Active' : 'Deactivated'}</Badge>
                        {u.locked && <Badge size="sm" variant="light" color="orange">Locked</Badge>}
                        {u.mustChangePassword && <Badge size="sm" variant="outline" color="gray">Temp. password</Badge>}
                        {u.failedAttempts > 0 && !u.locked && <Badge size="sm" variant="outline" color="red">{u.failedAttempts} failed</Badge>}
                      </Group>
                    </Table.Td>
                    <Table.Td><Text size="sm" title={fmtDateTime(u.lastLoginAt)}>{u.lastLoginAt ? fmtRelative(u.lastLoginAt) : 'Never'}</Text></Table.Td>
                    <Table.Td><Text size="sm">{fmtDateTime(u.createdAt)}</Text></Table.Td>
                    <Table.Td>
                      <Menu position="bottom-end" withinPortal>
                        <Menu.Target>
                          <ActionIcon variant="subtle" aria-label={`Actions for ${u.username}`}><IconDots size={18} /></ActionIcon>
                        </Menu.Target>
                        <Menu.Dropdown>
                          <Menu.Item leftSection={<IconEdit size={16} />} onClick={() => setEditing(u)}>Edit role / link</Menu.Item>
                          <Menu.Item leftSection={<IconKey size={16} />} onClick={() => action(u, 'reset-password')}>Reset password</Menu.Item>
                          {u.locked && <Menu.Item leftSection={<IconLockOpen size={16} />} onClick={() => action(u, 'unlock')}>Unlock</Menu.Item>}
                          {u.userId !== me?.userId && (u.active
                            ? <Menu.Item color="red" leftSection={<IconUserOff size={16} />} onClick={() => action(u, 'deactivate')}>Deactivate</Menu.Item>
                            : <Menu.Item color="teal" leftSection={<IconUserCheck size={16} />} onClick={() => action(u, 'activate')}>Reactivate</Menu.Item>)}
                        </Menu.Dropdown>
                      </Menu>
                    </Table.Td>
                  </Table.Tr>
                ))}
              </Table.Tbody>
            </Table>
          </ScrollArea>
        )}
        {data && data.total > 0 && <Pager page={page} size={size} total={data.total} onPage={setPage} onSize={(s) => { setSize(s); setPage(0); }} />}
      </Card>

      <Modal opened={editing !== null} onClose={() => setEditing(null)} title={editing === 'new' ? 'New user account' : `Edit ${typeof editing === 'object' && editing ? editing.username : ''}`}>
        {editing !== null && (
          <UserForm
            user={editing === 'new' ? undefined : editing}
            onCancel={() => setEditing(null)}
            onDone={(t) => {
              setEditing(null);
              if (t) setTemp(t);
              reload(true);
              roles.reload(true);
            }}
          />
        )}
      </Modal>
      <Modal opened={temp !== null} onClose={() => setTemp(null)} title="Temporary password" closeOnClickOutside={false}>
        {temp && (
          <Stack>
            <Alert color="orange" variant="light">Give this password to <b>{temp.username}</b> through a secure channel. It is shown only once; the user must change it at first sign-in.</Alert>
            <Group justify="center" gap="xs">
              <Code fz="lg" p="sm" data-testid="temp-password">{temp.password}</Code>
              <CopyButton value={temp.password}>
                {({ copied, copy }) => (
                  <ActionIcon variant="light" color={copied ? 'teal' : 'blue'} onClick={copy} aria-label="Copy password" size="lg">
                    {copied ? <IconCheck size={18} /> : <IconCopy size={18} />}
                  </ActionIcon>
                )}
              </CopyButton>
            </Group>
            <Button onClick={() => setTemp(null)}>I have noted it</Button>
          </Stack>
        )}
      </Modal>
    </>
  );
}
