import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { Anchor, Avatar, Badge, Breadcrumbs, Button, Card, Grid, Group, Modal, SimpleGrid, Skeleton, Stack, Text, Title } from '@mantine/core';
import { BarChart } from '@mantine/charts';
import { modals } from '@mantine/modals';
import { IconEdit, IconList, IconUserOff, IconUserCheck } from '@tabler/icons-react';
import { useFetch } from '../hooks/useFetch';
import { api, notifyError, notifySuccess } from '../api/client';
import type { AttendanceRecord, Employee, Stats, PeriodStats } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { isHr, isHrManager, ROLE_LABELS } from '../auth/roles';
import { ErrorAlert, SectionCard, StatCard } from '../components/ui';
import { RecordTable } from '../components/RecordTable';
import { RecordDrawer } from '../components/RecordDrawer';
import { EmployeeForm } from '../components/EmployeeForm';
import { fmtDate, fmtPct, fmtPeriod, fmtTime, initials } from '../lib/format';

interface Detail {
  employee: Employee;
  stats: {
    records: number;
    presentDays: number;
    lateDays: number;
    absentDays: number;
    missingCheckouts: number;
    earlyLeaves: number;
    avgLateMinutes: number | null;
    firstDay: string | null;
    lastDay: string | null;
  };
  recent: AttendanceRecord[];
}

function Info({ label, value }: { label: string; value: React.ReactNode }) {
  return (
    <div>
      <Text size="xs" c="dimmed">
        {label}
      </Text>
      <Text size="sm" fw={500} component="div">
        {value ?? '—'}
      </Text>
    </div>
  );
}

export default function EmployeeDetailPage() {
  const { id } = useParams();
  const { me } = useAuth();
  const navigate = useNavigate();
  const { data, error, loading, reload } = useFetch<Detail>(`/employees/${id}`);
  const report = useFetch<Stats & { trend: PeriodStats[] }>(`/reports/employees/${id}`);
  const [editing, setEditing] = useState(false);
  const [record, setRecord] = useState<number | null>(null);

  if (error) return <ErrorAlert error={error} title="Employee not available" />;
  if (loading || !data) return <Skeleton h={400} />;
  const e = data.employee;
  const s = data.stats;
  const r = report.data;

  const toggleActive = () =>
    modals.openConfirmModal({
      title: e.status === 'ACTIVE' ? 'Deactivate employee?' : 'Reactivate employee?',
      children: (
        <Text size="sm">
          {e.status === 'ACTIVE'
            ? `${e.fullName} will no longer be expected at work and their account will be disabled. History is kept.`
            : `${e.fullName} will be active again.`}
        </Text>
      ),
      labels: { confirm: e.status === 'ACTIVE' ? 'Deactivate' : 'Reactivate', cancel: 'Cancel' },
      confirmProps: { color: e.status === 'ACTIVE' ? 'red' : 'teal' },
      onConfirm: async () => {
        try {
          await api.post(`/employees/${e.employeeId}/${e.status === 'ACTIVE' ? 'deactivate' : 'activate'}`);
          notifySuccess(e.status === 'ACTIVE' ? 'Employee deactivated.' : 'Employee reactivated.');
          reload(true);
        } catch (err) {
          notifyError(err);
        }
      },
    });

  return (
    <>
      <Breadcrumbs mb="sm">
        <Anchor component={Link} to="/employees" size="sm">
          Employees
        </Anchor>
        <Text size="sm">{e.employeeId}</Text>
      </Breadcrumbs>
      <Card withBorder radius="md" mb="md" p="lg">
        <Group justify="space-between" align="flex-start" wrap="wrap">
          <Group wrap="nowrap">
            <Avatar size={64} radius="xl" color="blue">
              {initials(e.fullName)}
            </Avatar>
            <div>
              <Group gap="xs">
                <Title order={2} fz={24}>
                  {e.fullName}
                </Title>
                <Badge color={e.status === 'ACTIVE' ? 'green' : 'gray'} variant="light">
                  {e.status === 'ACTIVE' ? 'Active' : 'Inactive'}
                </Badge>
                {e.departmentManager && (
                  <Badge color="violet" variant="light">
                    Department manager
                  </Badge>
                )}
              </Group>
              <Text c="dimmed">
                {e.jobTitle} · {e.departmentName} · {e.employeeId}
              </Text>
            </div>
          </Group>
          <Group gap="xs">
            <Button variant="default" leftSection={<IconList size={16} />} onClick={() => navigate(`/attendance?employeeId=${e.employeeId}`)}>
              All records
            </Button>
            {isHrManager(me) && (
              <>
                <Button variant="light" leftSection={<IconEdit size={16} />} onClick={() => setEditing(true)}>
                  Edit
                </Button>
                <Button
                  variant="light"
                  color={e.status === 'ACTIVE' ? 'red' : 'teal'}
                  leftSection={e.status === 'ACTIVE' ? <IconUserOff size={16} /> : <IconUserCheck size={16} />}
                  onClick={toggleActive}
                >
                  {e.status === 'ACTIVE' ? 'Deactivate' : 'Reactivate'}
                </Button>
              </>
            )}
          </Group>
        </Group>
        <SimpleGrid cols={{ base: 2, sm: 3, lg: 6 }} mt="lg">
          <Info label="Schedule" value={`${fmtTime(e.scheduleStart)}–${fmtTime(e.scheduleEnd)} (${e.scheduleId})`} />
          <Info label="Employment" value={e.employmentType} />
          <Info label="Hire date" value={fmtDate(e.hireDate)} />
          <Info label="Account" value={e.username ? `${e.username} · ${e.role ? ROLE_LABELS[e.role] : ''}` : 'No account'} />
          <Info label="Phone" value={e.phone} />
          <Info label="Commute" value={[e.commuteDistance, e.transportMode].filter(Boolean).join(' · ') || null} />
        </SimpleGrid>
      </Card>

      <SimpleGrid cols={{ base: 2, md: 3, lg: 6 }} mb="md">
        <StatCard label="Days recorded" value={s.records} hint={s.firstDay ? `${fmtDate(s.firstDay)} → ${fmtDate(s.lastDay)}` : undefined} />
        <StatCard label="Attendance" value={fmtPct(r?.attendanceRate)} color="teal" />
        <StatCard label="Late days" value={s.lateDays} hint={s.avgLateMinutes ? `avg ${s.avgLateMinutes} min` : undefined} />
        <StatCard label="Absences" value={s.absentDays} />
        <StatCard label="Missing check-out" value={s.missingCheckouts} />
        <StatCard label="Early leaves" value={s.earlyLeaves} />
      </SimpleGrid>

      <Grid gap="md">
        <Grid.Col span={{ base: 12, lg: 4 }}>
          <SectionCard title="Monthly pattern">
            {r && r.trend.length ? (
              <BarChart
                h={240}
                data={r.trend.map((t) => ({ month: fmtPeriod(t.period), 'On time': t.present - t.late, Late: t.late, Absent: t.absent }))}
                dataKey="month"
                type="stacked"
                series={[
                  { name: 'On time', color: 'green.6' },
                  { name: 'Late', color: 'orange.5' },
                  { name: 'Absent', color: 'red.6' },
                ]}
                withLegend
                legendProps={{ verticalAlign: 'bottom' }}
              />
            ) : (
              <Text size="sm" c="dimmed">
                No data.
              </Text>
            )}
          </SectionCard>
        </Grid.Col>
        <Grid.Col span={{ base: 12, lg: 8 }}>
          <SectionCard title="Latest records">
            <Stack>
              <RecordTable rows={data.recent} onRow={(x) => setRecord(x.recordId)} />
            </Stack>
          </SectionCard>
        </Grid.Col>
      </Grid>

      <Modal opened={editing} onClose={() => setEditing(false)} title={`Edit ${e.fullName}`} size="lg">
        {editing && (
          <EmployeeForm
            employee={e}
            onCancel={() => setEditing(false)}
            onDone={() => {
              setEditing(false);
              reload(true);
            }}
          />
        )}
      </Modal>
      <RecordDrawer recordId={record} onClose={() => setRecord(null)} canCorrect={isHr(me)} onChanged={() => reload(true)} />
    </>
  );
}
