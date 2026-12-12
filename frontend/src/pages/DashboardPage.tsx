import { useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import {
  Badge,
  Button,
  Grid,
  Group,
  Progress,
  ScrollArea,
  SimpleGrid,
  Skeleton,
  Stack,
  Table,
  Text,
  ThemeIcon,
  Timeline,
  Alert,
} from '@mantine/core';
import { DateInput } from '@mantine/dates';
import { AreaChart, BarChart, DonutChart } from '@mantine/charts';
import {
  IconAlarm,
  IconCalendar,
  IconClockExclamation,
  IconLogin2,
  IconLogout2,
  IconPlayerPlay,
  IconRefresh,
  IconUserCheck,
  IconUsers,
  IconUserX,
  IconInfoCircle,
  IconBolt,
} from '@tabler/icons-react';
import dayjs from 'dayjs';
import { useFetch } from '../hooks/useFetch';
import { useStream } from '../hooks/useStream';
import { useAuth } from '../auth/AuthContext';
import type { ActivityEvent, Overview } from '../api/types';
import { ErrorAlert, PageHeader, SectionCard, StatCard, sortRows, SortTh, type SortDir } from '../components/ui';
import { DepartmentSelect } from '../components/Filters';
import { fmtDate, fmtPct, fmtPeriod, fmtRelative, fmtTime } from '../lib/format';

export default function DashboardPage() {
  const { me } = useAuth();
  const navigate = useNavigate();
  const { onActivity, connected } = useStream();
  const [params] = useSearchParams();
  const [date, setDate] = useState<string>(params.get('date') ?? dayjs().format('YYYY-MM-DD'));
  const [dept, setDept] = useState<string | null>(null);
  const { data, error, loading, reload } = useFetch<Overview>('/dashboard/overview', { date, departmentId: dept });
  const [live, setLive] = useState<ActivityEvent[]>([]);
  const [sort, setSort] = useState('departmentName');
  const [dir, setDir] = useState<SortDir>('asc');
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);

  useEffect(() => setLive([]), [date, dept]);

  useEffect(
    () =>
      onActivity((a) => {
        if (dept && a.departmentId !== dept) return;
        setLive((l) => [a, ...l].slice(0, 15));
        if (date === dayjs().format('YYYY-MM-DD')) {
          clearTimeout(timer.current);
          timer.current = setTimeout(() => reload(true), 800);
        }
      }),
    [onActivity, date, dept, reload],
  );

  const k = data?.kpis;
  const go = (status?: string) =>
    navigate(`/attendance?from=${date}&to=${date}${status ? `&status=${status}` : ''}${dept ? `&departmentId=${dept}` : ''}`);

  const donut = useMemo(() => {
    if (!k) return [];
    return [
      { name: 'On time', value: Math.max(0, k.present - k.late), color: 'green.6' },
      { name: 'Late', value: k.late, color: 'orange.5' },
      { name: 'Absent', value: k.absent, color: 'red.6' },
      { name: 'Not arrived yet', value: k.awaitingArrival + k.notStartedYet, color: 'gray.4' },
    ].filter((x) => x.value > 0);
  }, [k]);

  const onSort = (f: string) => {
    if (f === sort) setDir(dir === 'asc' ? 'desc' : 'asc');
    else {
      setSort(f);
      setDir(f === 'departmentName' ? 'asc' : 'desc');
    }
  };

  const noData = data && k && k.present + k.absent + k.inProgress === 0;
  const lastDay = data?.dataRange?.lastDate;
  const scope = me?.role === 'DEPT_MANAGER' ? 'your department' : dept ? 'the selected department' : 'the whole company';

  return (
    <>
      <PageHeader
        title="Attendance dashboard"
        subtitle={
          <Group gap={6} component="span">
            <span>
              {fmtDate(date)} · {scope}
            </span>
            {connected && (
              <Badge size="xs" variant="dot" color="teal">
                live
              </Badge>
            )}
          </Group>
        }
        actions={
          <>
            <DateInput
              aria-label="Day"
              value={date}
              onChange={(v) => v && setDate(dayjs(v).format('YYYY-MM-DD'))}
              valueFormat="ddd D MMM YYYY"
              leftSection={<IconCalendar size={16} />}
              w={190}
            />
            {me?.role !== 'DEPT_MANAGER' && <DepartmentSelect value={dept} onChange={setDept} label="" w={220} />}
            <Button variant="default" leftSection={<IconRefresh size={16} />} onClick={() => reload()} aria-label="Refresh">
              Refresh
            </Button>
          </>
        }
      />

      <ErrorAlert error={error} />
      {data && !data.workingDay && (
        <Alert color="gray" variant="light" mb="md" icon={<IconInfoCircle size={18} />}>
          {fmtDate(date)} is not a working day.
        </Alert>
      )}
      {noData && data?.workingDay && lastDay && (
        <Alert color="blue" variant="light" mb="md" icon={<IconInfoCircle size={18} />}>
          <Group justify="space-between" wrap="wrap">
            <Text size="sm">
              No attendance recorded for this day yet. Imported history runs from {fmtDate(data.dataRange.firstDate)} to {fmtDate(lastDay)}
              {data.liveSince ? `; live check-ins since ${fmtDate(data.liveSince)}` : ''}.
            </Text>
            <Group gap="xs">
              <Button size="xs" variant="light" onClick={() => setDate('2026-10-14')}>
                Wed 14 Oct 2026
              </Button>
              <Button size="xs" variant="light" onClick={() => setDate(lastDay)}>
                Last imported day
              </Button>
            </Group>
          </Group>
        </Alert>
      )}

      <SimpleGrid cols={{ base: 2, sm: 3, lg: 6 }} spacing="md">
        <StatCard loading={loading} label="Scheduled" value={k?.scheduled ?? '—'} hint={`${k?.totalEmployees ?? '—'} active${k?.onLeave ? ` · ${k.onLeave} on leave` : ''}`} icon={<IconUsers size={22} />} onClick={() => go()} />
        <StatCard loading={loading} label="Present" value={k?.present ?? '—'} hint={`Attendance ${fmtPct(k?.attendanceRate)}`} icon={<IconUserCheck size={22} />} color="green" onClick={() => go('PRESENT')} />
        <StatCard loading={loading} label="Late" value={k?.late ?? '—'} hint={`Late rate ${fmtPct(k?.lateRate)}`} icon={<IconClockExclamation size={22} />} color="orange" onClick={() => go('LATE')} />
        <StatCard loading={loading} label="Absent" value={k?.absent ?? '—'} hint={k?.awaitingArrival ? `${k.awaitingArrival} not arrived yet` : undefined} icon={<IconUserX size={22} />} color="red" onClick={() => go('ABSENT')} />
        <StatCard loading={loading} label="Missing check-out" value={k?.missingCheckout ?? '—'} icon={<IconAlarm size={22} />} color="grape" onClick={() => go('MISSING_CHECKOUT')} />
        <StatCard loading={loading} label="In progress" value={k?.inProgress ?? '—'} hint={`${k?.checkedOut ?? 0} checked out · ${k?.earlyLeaves ?? 0} left early`} icon={<IconPlayerPlay size={22} />} color="blue" onClick={() => go('IN_PROGRESS')} />
      </SimpleGrid>

      <Grid mt="md" gap="md">
        <Grid.Col span={{ base: 12, lg: 8 }}>
          <SectionCard title="Daily attendance and lateness (last 30 working days)">
            {loading && !data ? (
              <Skeleton h={260} />
            ) : (data?.dailyTrend?.length ?? 0) === 0 ? (
              <Text c="dimmed" size="sm">
                No data.
              </Text>
            ) : (
              <AreaChart
                h={260}
                data={data!.dailyTrend.map((t) => ({ day: fmtPeriod(t.period), 'Attendance %': t.attendanceRate ?? 0, 'Late %': t.lateRate ?? 0 }))}
                dataKey="day"
                series={[
                  { name: 'Attendance %', color: 'teal.6' },
                  { name: 'Late %', color: 'orange.5' },
                ]}
                curveType="monotone"
                withLegend
                legendProps={{ verticalAlign: 'bottom' }}
                yAxisProps={{ domain: [0, 100] }}
                unit="%"
              />
            )}
          </SectionCard>
        </Grid.Col>
        <Grid.Col span={{ base: 12, lg: 4 }}>
          <SectionCard title="Today's breakdown">
            {loading && !data ? (
              <Skeleton h={260} />
            ) : donut.length === 0 ? (
              <Text c="dimmed" size="sm">
                Nothing recorded.
              </Text>
            ) : (
              <Stack align="center">
                <DonutChart data={donut} size={190} thickness={28} withLabelsLine={false} withTooltip chartLabel={fmtPct(k?.attendanceRate, 0)} />
                <Group gap="md" justify="center">
                  {donut.map((d) => (
                    <Group gap={6} key={d.name}>
                      <Badge color={d.color.split('.')[0]} variant="filled" size="xs" circle>
                        {' '}
                      </Badge>
                      <Text size="xs">
                        {d.name}: <b>{d.value}</b>
                      </Text>
                    </Group>
                  ))}
                </Group>
              </Stack>
            )}
          </SectionCard>
        </Grid.Col>

        <Grid.Col span={{ base: 12, lg: 8 }}>
          <SectionCard title="By department">
            {loading && !data ? (
              <Skeleton h={240} />
            ) : (
              <ScrollArea>
                <Table miw={640}>
                  <Table.Thead>
                    <Table.Tr>
                      <SortTh field="departmentName" sort={sort} dir={dir} onSort={onSort}>
                        Department
                      </SortTh>
                      <SortTh field="scheduled" sort={sort} dir={dir} onSort={onSort}>
                        Scheduled
                      </SortTh>
                      <SortTh field="present" sort={sort} dir={dir} onSort={onSort}>
                        Present
                      </SortTh>
                      <SortTh field="late" sort={sort} dir={dir} onSort={onSort}>
                        Late
                      </SortTh>
                      <SortTh field="absent" sort={sort} dir={dir} onSort={onSort}>
                        Absent
                      </SortTh>
                      <SortTh field="missingCheckout" sort={sort} dir={dir} onSort={onSort}>
                        No C/O
                      </SortTh>
                      <SortTh field="attendanceRate" sort={sort} dir={dir} onSort={onSort}>
                        Attendance
                      </SortTh>
                    </Table.Tr>
                  </Table.Thead>
                  <Table.Tbody>
                    {sortRows(data?.departments ?? [], sort, dir).map((d) => (
                      <Table.Tr
                        key={d.departmentId}
                        className="clickable-row"
                        onClick={() => navigate(`/attendance?from=${date}&to=${date}&departmentId=${d.departmentId}`)}
                      >
                        <Table.Td>
                          <Text size="sm" fw={500}>
                            {d.departmentName}
                          </Text>
                        </Table.Td>
                        <Table.Td>{d.scheduled}</Table.Td>
                        <Table.Td>{d.present}</Table.Td>
                        <Table.Td c={d.late ? 'orange.7' : undefined}>{d.late}</Table.Td>
                        <Table.Td c={d.absent ? 'red.7' : undefined}>{d.absent}</Table.Td>
                        <Table.Td c={d.missingCheckout ? 'grape.7' : undefined}>{d.missingCheckout}</Table.Td>
                        <Table.Td>
                          <Group gap="xs" wrap="nowrap">
                            <Progress
                              value={d.attendanceRate ?? 0}
                              color={(d.attendanceRate ?? 0) >= 95 ? 'teal' : (d.attendanceRate ?? 0) >= 85 ? 'yellow' : 'red'}
                              w={50}
                              aria-label={`${d.departmentName} attendance`}
                            />
                            <Text size="sm">{fmtPct(d.attendanceRate)}</Text>
                          </Group>
                        </Table.Td>
                      </Table.Tr>
                    ))}
                  </Table.Tbody>
                </Table>
              </ScrollArea>
            )}
          </SectionCard>
        </Grid.Col>
        <Grid.Col span={{ base: 12, lg: 4 }}>
          <SectionCard
            title="Recent activity"
            actions={
              live.length > 0 && (
                <Badge color="teal" variant="light" leftSection={<IconBolt size={12} />}>
                  {live.length} live
                </Badge>
              )
            }
          >
            <ScrollArea.Autosize mah={330}>
              {live.length === 0 && (data?.recentActivity?.length ?? 0) === 0 ? (
                <Text size="sm" c="dimmed">
                  No check-ins or check-outs yet for this day.
                </Text>
              ) : (
                <Timeline bulletSize={24} lineWidth={2}>
                  {live.map((a, i) => (
                    <Timeline.Item
                      key={`live-${i}`}
                      bullet={
                        <ThemeIcon size={22} radius="xl" color="teal">
                          <IconBolt size={13} />
                        </ThemeIcon>
                      }
                      title={<Text size="sm" fw={600}>{a.employeeName}</Text>}
                    >
                      <Text size="xs" c="dimmed">
                        {a.message} · {fmtRelative(a.occurredAt)}
                      </Text>
                    </Timeline.Item>
                  ))}
                  {(data?.recentActivity ?? []).slice(0, 12).map((a, i) => (
                    <Timeline.Item
                      key={`${a.recordId}-${a.type}-${i}`}
                      bullet={
                        <ThemeIcon size={22} radius="xl" color={a.type === 'CHECK_IN' ? ((a.minutes ?? 0) > 0 ? 'orange' : 'green') : 'indigo'}>
                          {a.type === 'CHECK_IN' ? <IconLogin2 size={13} /> : <IconLogout2 size={13} />}
                        </ThemeIcon>
                      }
                      title={
                        <Text size="sm" fw={600}>
                          {a.employeeName}
                        </Text>
                      }
                    >
                      <Text size="xs" c="dimmed">
                        {a.type === 'CHECK_IN' ? 'Checked in' : 'Checked out'} at {fmtTime(a.at)}
                        {a.type === 'CHECK_IN' && (a.minutes ?? 0) > 0 ? ` · ${a.minutes} min late` : ''} · {a.departmentName}
                      </Text>
                    </Timeline.Item>
                  ))}
                </Timeline>
              )}
            </ScrollArea.Autosize>
          </SectionCard>
        </Grid.Col>

        <Grid.Col span={12}>
          <SectionCard title="Monthly trend">
            {loading && !data ? (
              <Skeleton h={220} />
            ) : (
              <BarChart
                h={220}
                data={(data?.monthlyTrend ?? []).map((t) => ({
                  month: fmtPeriod(t.period),
                  'On time': t.present - t.late,
                  Late: t.late,
                  Absent: t.absent,
                  'Missing check-out': t.missingCheckout,
                }))}
                dataKey="month"
                series={[
                  { name: 'On time', color: 'green.6' },
                  { name: 'Late', color: 'orange.5' },
                  { name: 'Absent', color: 'red.6' },
                  { name: 'Missing check-out', color: 'grape.5' },
                ]}
                withLegend
                legendProps={{ verticalAlign: 'bottom' }}
              />
            )}
          </SectionCard>
        </Grid.Col>
      </Grid>
    </>
  );
}
