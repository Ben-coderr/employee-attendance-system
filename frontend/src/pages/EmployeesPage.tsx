import { useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { Avatar, Badge, Button, Card, Group, Modal, ScrollArea, Select, Table, Text, TextInput } from '@mantine/core';
import { useDebouncedValue } from '@mantine/hooks';
import { IconPlus, IconSearch } from '@tabler/icons-react';
import { useFetch } from '../hooks/useFetch';
import type { Employee, Page, Schedule } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { isHrManager, ROLE_LABELS } from '../auth/roles';
import { EmptyState, ErrorAlert, PageHeader, Pager, SortTh, sortRows, TableSkeleton, type SortDir } from '../components/ui';
import { DepartmentSelect } from '../components/Filters';
import { EmployeeForm } from '../components/EmployeeForm';
import { fmtDate, fmtTime, initials } from '../lib/format';

export default function EmployeesPage() {
  const { me } = useAuth();
  const navigate = useNavigate();
  const [q, setQ] = useState('');
  const [dq] = useDebouncedValue(q, 350);
  const [dept, setDept] = useState<string | null>(new URLSearchParams(window.location.search).get('departmentId'));
  const [status, setStatus] = useState<string | null>('ACTIVE');
  const [params] = useSearchParams();
  const [schedule, setSchedule] = useState<string | null>(params.get('scheduleId'));
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const [sort, setSort] = useState('employeeId');
  const [dir, setDir] = useState<SortDir>('asc');
  const [creating, setCreating] = useState(false);
  const schedules = useFetch<Schedule[]>('/schedules');
  const { data, error, loading, reload } = useFetch<Page<Employee>>('/employees', {
    q: dq,
    departmentId: dept,
    status,
    scheduleId: schedule,
    page,
    size,
  });
  const reset = <T,>(fn: (v: T) => void) => (v: T) => {
    fn(v);
    setPage(0);
  };
  const onSort = (f: string) => {
    if (f === sort) setDir(dir === 'asc' ? 'desc' : 'asc');
    else {
      setSort(f);
      setDir('asc');
    }
  };

  return (
    <>
      <PageHeader
        title="Employees"
        subtitle={data ? `${data.total} employees${me?.role === 'DEPT_MANAGER' ? ' in your department' : ''}` : ' '}
        actions={
          isHrManager(me) && (
            <Button leftSection={<IconPlus size={16} />} onClick={() => setCreating(true)}>
              Add employee
            </Button>
          )
        }
      />
      <Card withBorder radius="md">
        <Group mb="md" align="flex-end" wrap="wrap" gap="sm">
          <TextInput
            label="Search"
            placeholder="Name, ID or job title"
            leftSection={<IconSearch size={16} />}
            value={q}
            onChange={(e) => {
              setQ(e.currentTarget.value);
              setPage(0);
            }}
            w={240}
          />
          {me?.role !== 'DEPT_MANAGER' && <DepartmentSelect value={dept} onChange={reset(setDept)} />}
          <Select
            label="Schedule"
            placeholder="All schedules"
            data={(schedules.data ?? []).map((s) => ({ value: s.scheduleId, label: s.name }))}
            value={schedule}
            onChange={reset(setSchedule)}
            clearable
            w={230}
          />
          <Select
            label="Status"
            placeholder="All"
            data={[
              { value: 'ACTIVE', label: 'Active' },
              { value: 'INACTIVE', label: 'Inactive' },
            ]}
            value={status}
            onChange={reset(setStatus)}
            clearable
            w={140}
          />
        </Group>
        <ErrorAlert error={error} />
        {loading && !data ? (
          <TableSkeleton cols={7} />
        ) : !data || data.items.length === 0 ? (
          <EmptyState title="No employees" message="No employee matches these filters." />
        ) : (
          <ScrollArea>
            <Table miw={920}>
              <Table.Thead>
                <Table.Tr>
                  <SortTh field="employeeId" sort={sort} dir={dir} onSort={onSort}>
                    Employee
                  </SortTh>
                  <SortTh field="departmentName" sort={sort} dir={dir} onSort={onSort}>
                    Department
                  </SortTh>
                  <SortTh field="jobTitle" sort={sort} dir={dir} onSort={onSort}>
                    Job title
                  </SortTh>
                  <SortTh field="scheduleStart" sort={sort} dir={dir} onSort={onSort}>
                    Schedule
                  </SortTh>
                  <SortTh field="hireDate" sort={sort} dir={dir} onSort={onSort}>
                    Hired
                  </SortTh>
                  <Table.Th>Account</Table.Th>
                  <SortTh field="status" sort={sort} dir={dir} onSort={onSort}>
                    Status
                  </SortTh>
                </Table.Tr>
              </Table.Thead>
              <Table.Tbody>
                {sortRows(data.items, sort, dir).map((e) => (
                  <Table.Tr key={e.employeeId} className="clickable-row" onClick={() => navigate(`/employees/${e.employeeId}`)}>
                    <Table.Td>
                      <Group gap="sm" wrap="nowrap">
                        <Avatar size={32} radius="xl" color="blue">
                          {initials(e.fullName)}
                        </Avatar>
                        <div>
                          <Text size="sm" fw={500} component="div">
                            {e.fullName}
                            {e.departmentManager && (
                              <Badge ml={6} size="xs" variant="light" color="violet">
                                Manager
                              </Badge>
                            )}
                          </Text>
                          <Text size="xs" c="dimmed">
                            {e.employeeId}
                          </Text>
                        </div>
                      </Group>
                    </Table.Td>
                    <Table.Td>{e.departmentName}</Table.Td>
                    <Table.Td>
                      <Text size="sm">{e.jobTitle}</Text>
                      <Text size="xs" c="dimmed">
                        {e.employmentType}
                      </Text>
                    </Table.Td>
                    <Table.Td>
                      <Text size="sm">
                        {fmtTime(e.scheduleStart)}–{fmtTime(e.scheduleEnd)}
                      </Text>
                      <Text size="xs" c="dimmed">
                        {e.scheduleId}
                      </Text>
                    </Table.Td>
                    <Table.Td>
                      <Text size="sm">{fmtDate(e.hireDate)}</Text>
                    </Table.Td>
                    <Table.Td>
                      {e.username ? (
                        <>
                          <Text size="sm">{e.username}</Text>
                          <Text size="xs" c="dimmed">
                            {e.role ? ROLE_LABELS[e.role] : ''}
                          </Text>
                        </>
                      ) : (
                        <Text size="sm" c="dimmed">
                          No account
                        </Text>
                      )}
                    </Table.Td>
                    <Table.Td>
                      <Badge color={e.status === 'ACTIVE' ? 'green' : 'gray'} variant="light" size="sm">
                        {e.status === 'ACTIVE' ? 'Active' : 'Inactive'}
                      </Badge>
                    </Table.Td>
                  </Table.Tr>
                ))}
              </Table.Tbody>
            </Table>
          </ScrollArea>
        )}
        {data && data.total > 0 && (
          <Pager page={page} size={size} total={data.total} onPage={setPage} onSize={(s) => { setSize(s); setPage(0); }} />
        )}
        <Text size="xs" c="dimmed" mt="xs">
          Column sorting applies to the current page; use the filters to narrow the list.
        </Text>
      </Card>
      <Modal opened={creating} onClose={() => setCreating(false)} title="Add employee" size="lg">
        {creating && (
          <EmployeeForm
            onCancel={() => setCreating(false)}
            onDone={(e) => {
              setCreating(false);
              reload(true);
              navigate(`/employees/${e.employeeId}`);
            }}
          />
        )}
      </Modal>
    </>
  );
}
