import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Alert,
  Badge,
  Button,
  Card,
  Divider,
  Grid,
  Group,
  SimpleGrid,
  Skeleton,
  Stack,
  Text,
  ThemeIcon,
  Title,
} from '@mantine/core';
import { BarChart } from '@mantine/charts';
import {
  IconAlertTriangle,
  IconCalendarCheck,
  IconClockExclamation,
  IconDeviceDesktop,
  IconDeviceDesktopOff,
  IconFilePencil,
  IconHourglass,
  IconLogin2,
  IconLogout2,
  IconUserX,
  IconWifi,
  IconWifiOff,
} from '@tabler/icons-react';
import dayjs from 'dayjs';
import { api, notifySuccess, toApiError } from '../api/client';
import type { MyDashboard, AttendanceRecord } from '../api/types';
import { useFetch } from '../hooks/useFetch';
import { useStream } from '../hooks/useStream';
import { useAuth } from '../auth/AuthContext';
import { ErrorAlert, PageHeader, SectionCard, StatCard } from '../components/ui';
import { RecordTable } from '../components/RecordTable';
import { RecordBadges } from '../components/StatusBadge';
import { fmtDate, fmtMinutes, fmtPct, fmtPeriod, fmtTime } from '../lib/format';
import { notifications } from '@mantine/notifications';

function useServerClock(serverNow: string | undefined) {
  const [offset, setOffset] = useState(0);
  const [now, setNow] = useState(dayjs());
  useEffect(() => {
    if (serverNow) setOffset(dayjs(serverNow).diff(dayjs()));
  }, [serverNow]);
  useEffect(() => {
    const t = setInterval(() => setNow(dayjs()), 1000);
    return () => clearInterval(t);
  }, []);
  return now.add(offset, 'ms');
}

export default function MyDashboardPage() {
  const { me } = useAuth();
  const navigate = useNavigate();
  const { onActivity } = useStream();
  const { data, error, loading, reload } = useFetch<MyDashboard>('/dashboard/me');
  const [busy, setBusy] = useState<'in' | 'out' | null>(null);
  const clock = useServerClock(data?.now);

  useEffect(
    () => onActivity((a) => a.employeeId === me?.employeeId && reload(true)),
    [onActivity, me?.employeeId, reload],
  );

  const punch = async (kind: 'in' | 'out') => {
    setBusy(kind);
    try {
      const res = await api.post<{ message: string; record: AttendanceRecord }>(`/attendance/check-${kind}`);
      notifySuccess(res.data.message, kind === 'in' ? 'Checked in' : 'Checked out');
      await reload(true);
    } catch (e) {
      const err = toApiError(e);
      notifications.show({ color: 'red', title: kind === 'in' ? 'Check-in refused' : 'Check-out refused', message: err.message, autoClose: 8000 });
      await reload(true);
    } finally {
      setBusy(null);
    }
  };

  if (error) return <ErrorAlert error={error} />;

  const d = data;
  const ws = d?.workstation;
  const today = d?.today;
  const all = d?.allTimeStats;
  const month = d?.monthStats;
  const pending = typeof d?.pendingRequests === 'number' ? d.pendingRequests : (d?.pendingRequests?.length ?? 0);

  return (
    <>
      <PageHeader
        title={`Hello, ${me?.fullName ?? ''}`}
        subtitle={d ? `${d.employee.jobTitle} · ${d.employee.departmentName} · ${d.employee.employeeId}` : ' '}
        actions={
          <Button leftSection={<IconFilePencil size={16} />} variant="light" onClick={() => navigate('/my/requests?new=1')}>
            Request a correction
          </Button>
        }
      />

      <Grid gap="md">
        <Grid.Col span={{ base: 12, md: 7 }}>
          <Card withBorder radius="md" p="lg" h="100%">
            {loading || !d ? (
              <Stack>
                <Skeleton h={40} w={200} />
                <Skeleton h={20} />
                <Skeleton h={48} />
              </Stack>
            ) : (
              <Stack gap="md">
                <Group justify="space-between" align="flex-start">
                  <div>
                    <Text size="sm" c="dimmed">
                      {clock.format('dddd D MMMM YYYY')}
                    </Text>
                    <Title order={2} fz={44} className="clock" lh={1.1}>
                      {clock.format('HH:mm:ss')}
                    </Title>
                  </div>
                  <Stack gap={2} align="flex-end">
                    <Text size="xs" c="dimmed" tt="uppercase" fw={700}>
                      Today's shift
                    </Text>
                    {d.shift ? (
                      <>
                        <Text fw={600}>
                          {fmtTime(d.shift.start)} – {fmtTime(d.shift.end)}
                        </Text>
                        <Text size="xs" c="dimmed">
                          {d.shift.scheduleName}
                          {d.shift.graceMinutes ? ` · ${d.shift.graceMinutes} min grace` : ''}
                        </Text>
                      </>
                    ) : (
                      <Badge color="gray" variant="light">
                        Not a working day
                      </Badge>
                    )}
                  </Stack>
                </Group>

                <SimpleGrid cols={3} spacing="xs">
                  <Card withBorder p="sm" radius="md" shadow="none">
                    <Text size="xs" c="dimmed">
                      Arrival
                    </Text>
                    <Text fw={700} fz="lg">
                      {fmtTime(today?.arrivalTime)}
                    </Text>
                  </Card>
                  <Card withBorder p="sm" radius="md" shadow="none">
                    <Text size="xs" c="dimmed">
                      Departure
                    </Text>
                    <Text fw={700} fz="lg">
                      {fmtTime(today?.departureTime)}
                    </Text>
                  </Card>
                  <Card withBorder p="sm" radius="md" shadow="none">
                    <Text size="xs" c="dimmed" mb={4}>
                      Status
                    </Text>
                    {today ? <RecordBadges r={today} /> : <Text c="dimmed">Not checked in</Text>}
                  </Card>
                </SimpleGrid>

                <Group grow>
                  <Button
                    size="md"
                    color="teal"
                    leftSection={<IconLogin2 size={20} />}
                    disabled={!d.canCheckIn}
                    loading={busy === 'in'}
                    onClick={() => punch('in')}
                  >
                    Check in
                  </Button>
                  <Button
                    size="md"
                    color="indigo"
                    leftSection={<IconLogout2 size={20} />}
                    disabled={!d.canCheckOut}
                    loading={busy === 'out'}
                    onClick={() => punch('out')}
                  >
                    Check out
                  </Button>
                </Group>
                {d.hint && (
                  <Text size="sm" c="dimmed" ta="center">
                    {d.hint}
                  </Text>
                )}
              </Stack>
            )}
          </Card>
        </Grid.Col>

        <Grid.Col span={{ base: 12, md: 5 }}>
          <Stack h="100%" gap="md">
            <Card withBorder radius="md" p="lg">
              <Text fw={600} mb="sm">
                This computer
              </Text>
              {!ws ? (
                <Skeleton h={60} />
              ) : (
                <Stack gap="xs">
                  <Group gap="sm" wrap="nowrap">
                    <ThemeIcon variant="light" color={ws.registered ? (ws.allowedForMe ? 'teal' : 'orange') : 'gray'} size="lg">
                      {ws.registered ? <IconDeviceDesktop size={20} /> : <IconDeviceDesktopOff size={20} />}
                    </ThemeIcon>
                    <div>
                      <Text size="sm" fw={600}>
                        {ws.registered ? ws.name : 'Not a registered workstation'}
                      </Text>
                      <Text size="xs" c="dimmed">
                        {ws.registered ? ws.location ?? 'Company workstation' : ws.workstationRequired ? 'Check-in requires a company PC' : 'Any computer is accepted'}
                      </Text>
                    </div>
                  </Group>
                  <Group gap="sm" wrap="nowrap">
                    <ThemeIcon variant="light" color={ws.networkAllowed ? 'teal' : 'red'} size="lg">
                      {ws.networkAllowed ? <IconWifi size={20} /> : <IconWifiOff size={20} />}
                    </ThemeIcon>
                    <div>
                      <Text size="sm" fw={600}>
                        {ws.networkAllowed ? 'Company network' : 'Outside the company network'}
                      </Text>
                      <Text size="xs" c="dimmed">
                        IP {ws.clientIp}
                      </Text>
                    </div>
                  </Group>
                  {ws.reason && (
                    <Alert color="orange" variant="light" p="xs" icon={<IconAlertTriangle size={16} />}>
                      <Text size="xs">{ws.reason}</Text>
                    </Alert>
                  )}
                </Stack>
              )}
            </Card>
            <Card withBorder radius="md" p="lg" style={{ flex: 1 }}>
              <Group justify="space-between">
                <div>
                  <Text fw={600}>Correction requests</Text>
                  <Text size="sm" c="dimmed">
                    {pending ? `${pending} pending review` : 'No pending requests'}
                  </Text>
                </div>
                <Button variant="default" size="xs" onClick={() => navigate('/my/requests')}>
                  View
                </Button>
              </Group>
            </Card>
          </Stack>
        </Grid.Col>
      </Grid>

      <Divider my="lg" label={`This month (${dayjs(d?.now).format('MMMM YYYY')})`} labelPosition="left" />
      <SimpleGrid cols={{ base: 2, md: 4 }} spacing="md">
        <StatCard loading={loading} label="Attendance rate" value={fmtPct(month?.attendanceRate)} hint={`${month?.records ?? 0} working days recorded`} icon={<IconCalendarCheck size={22} />} color="teal" />
        <StatCard loading={loading} label="Late arrivals" value={month?.late ?? 0} hint={`${month?.totalLateMinutes ?? 0} min in total`} icon={<IconClockExclamation size={22} />} color="orange" />
        <StatCard loading={loading} label="Absences" value={month?.absent ?? 0} icon={<IconUserX size={22} />} color="red" />
        <StatCard loading={loading} label="Hours worked" value={month ? `${month.workedHours}h` : '—'} icon={<IconHourglass size={22} />} color="blue" />
      </SimpleGrid>

      <Grid gap="md" mt="md">
        <Grid.Col span={{ base: 12, lg: 5 }}>
          <SectionCard title="All-time summary">
            <SimpleGrid cols={2} spacing="sm" mb="md">
              <div>
                <Text size="xs" c="dimmed">
                  Attendance rate
                </Text>
                <Text fw={700} fz="xl">
                  {fmtPct(all?.attendanceRate)}
                </Text>
              </div>
              <div>
                <Text size="xs" c="dimmed">
                  Punctuality
                </Text>
                <Text fw={700} fz="xl">
                  {fmtPct(all?.punctualityRate)}
                </Text>
              </div>
              <div>
                <Text size="xs" c="dimmed">
                  Late days / avg
                </Text>
                <Text fw={700}>
                  {all?.late ?? 0} · {all?.avgLateMinutes ?? 0} min
                </Text>
              </div>
              <div>
                <Text size="xs" c="dimmed">
                  Early leaves
                </Text>
                <Text fw={700}>{all?.earlyLeaves ?? 0}</Text>
              </div>
            </SimpleGrid>
            {all && all.trend.length > 0 ? (
              <BarChart
                h={200}
                data={all.trend.map((t) => ({ period: fmtPeriod(t.period), 'On time': t.present - t.late, Late: t.late, Absent: t.absent }))}
                dataKey="period"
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
                No history yet.
              </Text>
            )}
          </SectionCard>
        </Grid.Col>
        <Grid.Col span={{ base: 12, lg: 7 }}>
          <SectionCard
            title="Recent days"
            actions={
              <Button variant="subtle" size="xs" onClick={() => navigate('/my/attendance')}>
                Full history
              </Button>
            }
            p="md"
          >
            {loading ? <Skeleton h={200} /> : <RecordTable rows={(d?.recent ?? []).slice(0, 8)} />}
            {all && (
              <Text size="xs" c="dimmed" mt="xs">
                Worked {fmtMinutes(all.workedMinutes)} over {all.records} recorded days · last record {fmtDate(d?.recent?.[0]?.workDate)}
              </Text>
            )}
          </SectionCard>
        </Grid.Col>
      </Grid>
    </>
  );
}
