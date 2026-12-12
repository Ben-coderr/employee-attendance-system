import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Alert, Button, Card, Grid, Group, Modal, Progress, ScrollArea, Stack, Table, Text, TextInput, ActionIcon, Tooltip } from '@mantine/core';
import { BarChart } from '@mantine/charts';
import { useForm } from '@mantine/form';
import { IconEdit, IconPlus } from '@tabler/icons-react';
import { useFetch } from '../hooks/useFetch';
import { api, fieldErrorsOf, notifySuccess, toApiError } from '../api/client';
import type { Department } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { isHrManager } from '../auth/roles';
import { EmptyState, ErrorAlert, PageHeader, SectionCard, SortTh, sortRows, TableSkeleton, type SortDir } from '../components/ui';
import { DateRangeFilter } from '../components/Filters';
import { EmployeePicker } from '../components/EmployeePicker';
import { fmtPct } from '../lib/format';

function DepartmentForm({ dept, onDone, onCancel }: { dept?: Department; onDone: () => void; onCancel: () => void }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const form = useForm({
    initialValues: { departmentId: dept?.departmentId ?? '', name: dept?.name ?? '', managerEmployeeId: dept?.managerEmployeeId ?? (null as string | null) },
    validate: {
      departmentId: (v) => (dept || /^D\d{2,3}$/.test(v.trim()) ? null : 'Format D00 (letter D + 2 digits)'),
      name: (v) => (v.trim().length >= 2 ? null : 'Enter a name'),
    },
  });
  const submit = form.onSubmit(async (v) => {
    setBusy(true);
    setError(null);
    try {
      const body = { departmentId: v.departmentId.trim().toUpperCase(), name: v.name.trim(), managerEmployeeId: v.managerEmployeeId };
      if (dept) await api.put(`/departments/${dept.departmentId}`, body);
      else await api.post('/departments', body);
      notifySuccess(dept ? 'Department updated.' : 'Department created.');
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
        <TextInput label="Department ID" placeholder="D13" withAsterisk disabled={!!dept} {...form.getInputProps('departmentId')} />
        <TextInput label="Name" withAsterisk {...form.getInputProps('name')} />
        <EmployeePicker
          label="Manager"
          departmentId={dept?.departmentId}
          value={form.values.managerEmployeeId}
          onChange={(v) => form.setFieldValue('managerEmployeeId', v)}
          error={form.errors.managerEmployeeId}
        />
        <Group justify="flex-end">
          <Button variant="default" onClick={onCancel}>
            Cancel
          </Button>
          <Button type="submit" loading={busy}>
            Save
          </Button>
        </Group>
      </Stack>
    </form>
  );
}

export default function DepartmentsPage() {
  const { me } = useAuth();
  const navigate = useNavigate();
  const [from, setFrom] = useState<string | null>(null);
  const [to, setTo] = useState<string | null>(null);
  const [sort, setSort] = useState('name');
  const [dir, setDir] = useState<SortDir>('asc');
  const [editing, setEditing] = useState<Department | 'new' | null>(null);
  const { data, error, loading, reload } = useFetch<Department[]>('/departments', { from, to });
  const onSort = (f: string) => {
    if (f === sort) setDir(dir === 'asc' ? 'desc' : 'asc');
    else {
      setSort(f);
      setDir(f === 'name' ? 'asc' : 'desc');
    }
  };
  const rows = sortRows(data ?? [], sort, dir);

  return (
    <>
      <PageHeader
        title="Departments"
        subtitle="Headcount and attendance indicators per department"
        actions={
          <>
            <DateRangeFilter from={from} to={to} onChange={(a, b) => { setFrom(a); setTo(b); }} label="" />
            {isHrManager(me) && (
              <Button leftSection={<IconPlus size={16} />} onClick={() => setEditing('new')}>
                Add department
              </Button>
            )}
          </>
        }
      />
      <ErrorAlert error={error} />
      <Grid gap="md">
        <Grid.Col span={12}>
          <Card withBorder radius="md">
            {loading && !data ? (
              <TableSkeleton cols={8} />
            ) : rows.length === 0 ? (
              <EmptyState title="No departments" />
            ) : (
              <ScrollArea>
                <Table miw={960}>
                  <Table.Thead>
                    <Table.Tr>
                      <SortTh field="name" sort={sort} dir={dir} onSort={onSort}>Department</SortTh>
                      <SortTh field="managerName" sort={sort} dir={dir} onSort={onSort}>Manager</SortTh>
                      <SortTh field="activeEmployees" sort={sort} dir={dir} onSort={onSort}>Employees</SortTh>
                      <SortTh field="records" sort={sort} dir={dir} onSort={onSort}>Records</SortTh>
                      <SortTh field="attendanceRate" sort={sort} dir={dir} onSort={onSort} w={170}>Attendance</SortTh>
                      <SortTh field="lateRate" sort={sort} dir={dir} onSort={onSort}>Late rate</SortTh>
                      <SortTh field="absenceRate" sort={sort} dir={dir} onSort={onSort}>Absence</SortTh>
                      <SortTh field="missingCheckouts" sort={sort} dir={dir} onSort={onSort}>No check-out</SortTh>
                      {isHrManager(me) && <Table.Th />}
                    </Table.Tr>
                  </Table.Thead>
                  <Table.Tbody>
                    {rows.map((d) => (
                      <Table.Tr key={d.departmentId} className="clickable-row" onClick={() => navigate(`/attendance?departmentId=${d.departmentId}${from ? `&from=${from}&to=${to}` : ''}`)}>
                        <Table.Td>
                          <Text size="sm" fw={600}>{d.name}</Text>
                          <Text size="xs" c="dimmed">{d.departmentId}</Text>
                        </Table.Td>
                        <Table.Td>
                          <Text size="sm">{d.managerName ?? '—'}</Text>
                          {d.managerEmployeeId && <Text size="xs" c="dimmed">{d.managerEmployeeId}</Text>}
                        </Table.Td>
                        <Table.Td>
                          {d.activeEmployees}
                          {d.totalEmployees !== d.activeEmployees && <Text span size="xs" c="dimmed"> / {d.totalEmployees}</Text>}
                        </Table.Td>
                        <Table.Td>{d.records.toLocaleString('en-US')}</Table.Td>
                        <Table.Td>
                          <Group gap="xs" wrap="nowrap">
                            <Progress value={d.attendanceRate ?? 0} w={80} color={(d.attendanceRate ?? 0) >= 97 ? 'teal' : (d.attendanceRate ?? 0) >= 93 ? 'yellow' : 'red'} aria-label={`${d.name} attendance`} />
                            <Text size="sm">{fmtPct(d.attendanceRate)}</Text>
                          </Group>
                        </Table.Td>
                        <Table.Td c={(d.lateRate ?? 0) > 25 ? 'orange.7' : undefined}>{fmtPct(d.lateRate)}</Table.Td>
                        <Table.Td>{fmtPct(d.absenceRate)}</Table.Td>
                        <Table.Td>{d.missingCheckouts}</Table.Td>
                        {isHrManager(me) && (
                          <Table.Td onClick={(e) => e.stopPropagation()}>
                            <Tooltip label="Edit">
                              <ActionIcon variant="subtle" aria-label={`Edit ${d.name}`} onClick={() => setEditing(d)}>
                                <IconEdit size={18} />
                              </ActionIcon>
                            </Tooltip>
                          </Table.Td>
                        )}
                      </Table.Tr>
                    ))}
                  </Table.Tbody>
                </Table>
              </ScrollArea>
            )}
          </Card>
        </Grid.Col>
        {rows.length > 1 && (
          <Grid.Col span={12}>
            <SectionCard title="Late rate vs absence rate by department">
              <BarChart
                h={420}
                orientation="vertical"
                yAxisProps={{ width: 170 }}
                data={sortRows(data ?? [], 'lateRate', 'desc').map((d) => ({ dept: d.name, 'Late %': d.lateRate ?? 0, 'Absence %': d.absenceRate ?? 0 }))}
                dataKey="dept"
                series={[
                  { name: 'Late %', color: 'orange.5' },
                  { name: 'Absence %', color: 'red.6' },
                ]}
                withLegend
                legendProps={{ verticalAlign: 'bottom' }}
                unit="%"
              />
            </SectionCard>
          </Grid.Col>
        )}
      </Grid>
      <Modal opened={editing !== null} onClose={() => setEditing(null)} title={editing === 'new' ? 'Add department' : 'Edit department'}>
        {editing !== null && (
          <DepartmentForm
            dept={editing === 'new' ? undefined : editing}
            onCancel={() => setEditing(null)}
            onDone={() => {
              setEditing(null);
              reload(true);
            }}
          />
        )}
      </Modal>
    </>
  );
}
