import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Button, Card, Grid, Group, Menu, NumberInput, ScrollArea, SimpleGrid, Skeleton, Table, Tabs, Text } from '@mantine/core';
import { BarChart, LineChart } from '@mantine/charts';
import { IconDownload, IconFileSpreadsheet, IconFileTypePdf } from '@tabler/icons-react';
import dayjs from 'dayjs';
import { useFetch } from '../hooks/useFetch';
import { download, notifyError, notifySuccess } from '../api/client';
import type { PeriodStats, Stats } from '../api/types';
import { useAuth } from '../auth/AuthContext';
import { EmptyState, ErrorAlert, PageHeader, SectionCard, SortTh, sortRows, StatCard, type SortDir } from '../components/ui';
import { DateRangeFilter, DepartmentSelect } from '../components/Filters';
import { fmtDate, fmtNum, fmtPct, fmtPeriod } from '../lib/format';

type Row = Stats & Record<string, unknown>;
interface ReportOverview {
  period: { from: string; to: string; departmentId: string | null };
  summary: Stats;
  departments: (Row & { departmentId: string; departmentName: string })[];
  trend: PeriodStats[];
  monthly: PeriodStats[];
  weekdays: (Row & { weekdayIndex: number; weekday: string })[];
  repeatedLateness: {
    employeeId: string;
    fullName: string;
    departmentName: string;
    scheduleId: string;
    records: number;
    lateDays: number;
    totalLateMinutes: number;
    avgLateMinutes: number | null;
    maxLateMinutes: number | null;
    lastLateDate: string | null;
  }[];
}

export default function ReportsPage() {
  const { me } = useAuth();
  const navigate = useNavigate();
  const range = useFetch<{ firstDate: string | null; lastDate: string | null; records: number }>('/reports/range');
  const [from, setFrom] = useState<string | null>(null);
  const [to, setTo] = useState<string | null>(null);
  const [dept, setDept] = useState<string | null>(null);
  const [minDays, setMinDays] = useState<number>(3);
  const [exporting, setExporting] = useState<string | null>(null);
  const [sort, setSort] = useState('lateDays');
  const [dir, setDir] = useState<SortDir>('desc');

  useEffect(() => {
    if (range.data && !from) {
      setFrom(range.data.firstDate ?? dayjs().startOf('month').format('YYYY-MM-DD'));
      setTo(range.data.lastDate && dayjs(range.data.lastDate).isAfter(dayjs()) ? range.data.lastDate : dayjs().format('YYYY-MM-DD'));
    }
  }, [range.data, from]);

  // from/to are always sent explicitly.
  const { data, error, loading } = useFetch<ReportOverview>(from && to ? '/reports/overview' : null, {
    from,
    to,
    departmentId: dept,
    minLateDays: minDays,
  });
  const s = data?.summary;

  const exp = async (type: 'monthly' | 'daily' | 'lateness', format: 'xlsx' | 'pdf') => {
    setExporting(type + format);
    try {
      const name = await download(
        '/reports/export',
        { type, format, from, to, departmentId: dept, minDays, date: type === 'daily' ? to : undefined },
        `${type}-report.${format}`,
      );
      notifySuccess(`${name} downloaded.`, 'Export ready');
    } catch (e) {
      notifyError(e, 'Export failed');
    } finally {
      setExporting(null);
    }
  };

  const onSort = (f: string) => {
    if (f === sort) setDir(dir === 'asc' ? 'desc' : 'asc');
    else {
      setSort(f);
      setDir(f === 'fullName' ? 'asc' : 'desc');
    }
  };

  return (
    <>
      <PageHeader
        title="Reports"
        subtitle={from && to ? `${fmtDate(from)} → ${fmtDate(to)}${me?.role === 'DEPT_MANAGER' ? ' · your department' : ''}` : ' '}
        actions={
          <Menu position="bottom-end" shadow="md" width={250}>
            <Menu.Target>
              <Button leftSection={<IconDownload size={16} />} loading={!!exporting} disabled={!from}>
                Export
              </Button>
            </Menu.Target>
            <Menu.Dropdown>
              <Menu.Label>Monthly / period report</Menu.Label>
              <Menu.Item leftSection={<IconFileSpreadsheet size={16} />} onClick={() => exp('monthly', 'xlsx')}>Excel (.xlsx)</Menu.Item>
              <Menu.Item leftSection={<IconFileTypePdf size={16} />} onClick={() => exp('monthly', 'pdf')}>PDF</Menu.Item>
              <Menu.Label>Daily report (end date)</Menu.Label>
              <Menu.Item leftSection={<IconFileSpreadsheet size={16} />} onClick={() => exp('daily', 'xlsx')}>Excel (.xlsx)</Menu.Item>
              <Menu.Item leftSection={<IconFileTypePdf size={16} />} onClick={() => exp('daily', 'pdf')}>PDF</Menu.Item>
              <Menu.Label>Repeated lateness</Menu.Label>
              <Menu.Item leftSection={<IconFileSpreadsheet size={16} />} onClick={() => exp('lateness', 'xlsx')}>Excel (.xlsx)</Menu.Item>
              <Menu.Item leftSection={<IconFileTypePdf size={16} />} onClick={() => exp('lateness', 'pdf')}>PDF</Menu.Item>
            </Menu.Dropdown>
          </Menu>
        }
      />
      <Card withBorder radius="md" mb="md">
        <Group align="flex-end" gap="sm" wrap="wrap">
          <DateRangeFilter from={from} to={to} onChange={(a, b) => { if (a && b) { setFrom(a); setTo(b); } }} />
          {me?.role !== 'DEPT_MANAGER' && <DepartmentSelect value={dept} onChange={setDept} />}
          <NumberInput label="Repeated lateness: min. late days" min={1} max={30} value={minDays} onChange={(v) => setMinDays(Number(v) || 1)} w={230} />
          {range.data && (
            <Text size="xs" c="dimmed" pb={8}>
              Data available {fmtDate(range.data.firstDate)} → {fmtDate(range.data.lastDate)} ({fmtNum(range.data.records)} records)
            </Text>
          )}
        </Group>
      </Card>
      <ErrorAlert error={error ?? range.error} />

      <SimpleGrid cols={{ base: 2, md: 3, lg: 6 }} mb="md">
        <StatCard loading={loading || !s} label="Attendance rate" value={fmtPct(s?.attendanceRate)} hint={`${fmtNum(s?.records)} records`} color="teal" />
        <StatCard loading={loading || !s} label="Punctuality" value={fmtPct(s?.punctualityRate)} hint={`${fmtNum(s?.late)} late arrivals`} />
        <StatCard loading={loading || !s} label="Late rate" value={fmtPct(s?.lateRate)} hint={`avg ${s?.avgLateMinutes ?? '—'} min · max ${s?.maxLateMinutes ?? '—'}`} />
        <StatCard loading={loading || !s} label="Absence rate" value={fmtPct(s?.absenceRate)} hint={`${fmtNum(s?.absent)} absences`} />
        <StatCard loading={loading || !s} label="Missing check-out" value={fmtNum(s?.missingCheckout)} hint={fmtPct(s?.missingCheckoutRate)} />
        <StatCard loading={loading || !s} label="Hours worked" value={s ? fmtNum(Math.round(s.workedHours)) : '—'} hint={`${fmtNum(s?.corrected)} corrected records`} />
      </SimpleGrid>

      <Tabs defaultValue="trend">
        <Tabs.List mb="md">
          <Tabs.Tab value="trend">Trends</Tabs.Tab>
          <Tabs.Tab value="departments">Departments</Tabs.Tab>
          <Tabs.Tab value="weekdays">Weekdays</Tabs.Tab>
          <Tabs.Tab value="lateness">Repeated lateness {data ? `(${data.repeatedLateness.length})` : ''}</Tabs.Tab>
        </Tabs.List>

        <Tabs.Panel value="trend">
          <Grid gap="md">
            <Grid.Col span={{ base: 12, lg: 8 }}>
              <SectionCard title="Daily rates">
                {!data ? <Skeleton h={280} /> : data.trend.length === 0 ? <EmptyState /> : (
                  <LineChart
                    h={280}
                    data={data.trend.map((t) => ({ day: fmtPeriod(t.period), 'Attendance %': t.attendanceRate ?? 0, 'Late %': t.lateRate ?? 0, 'Absence %': t.absenceRate ?? 0 }))}
                    dataKey="day"
                    series={[
                      { name: 'Attendance %', color: 'teal.6' },
                      { name: 'Late %', color: 'orange.5' },
                      { name: 'Absence %', color: 'red.6' },
                    ]}
                    curveType="monotone"
                    withLegend
                    legendProps={{ verticalAlign: 'bottom' }}
                    unit="%"
                  />
                )}
              </SectionCard>
            </Grid.Col>
            <Grid.Col span={{ base: 12, lg: 4 }}>
              <SectionCard title="By month">
                {!data ? <Skeleton h={280} /> : (
                  <BarChart
                    h={280}
                    data={data.monthly.map((t) => ({ month: fmtPeriod(t.period), Late: t.late, Absent: t.absent, 'Missing check-out': t.missingCheckout }))}
                    dataKey="month"
                    series={[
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
        </Tabs.Panel>

        <Tabs.Panel value="departments">
          <SectionCard>
            {!data ? <Skeleton h={300} /> : (
              <ScrollArea>
                <Table miw={860}>
                  <Table.Thead>
                    <Table.Tr>
                      <Table.Th>Department</Table.Th>
                      <Table.Th>Employees</Table.Th>
                      <Table.Th>Records</Table.Th>
                      <Table.Th>Attendance</Table.Th>
                      <Table.Th>Late rate</Table.Th>
                      <Table.Th>Avg late</Table.Th>
                      <Table.Th>Absence</Table.Th>
                      <Table.Th>No check-out</Table.Th>
                    </Table.Tr>
                  </Table.Thead>
                  <Table.Tbody>
                    {sortRows(data.departments, 'lateRate', 'desc').map((d) => (
                      <Table.Tr key={d.departmentId}>
                        <Table.Td><Text size="sm" fw={500}>{d.departmentName}</Text></Table.Td>
                        <Table.Td>{d.employees}</Table.Td>
                        <Table.Td>{fmtNum(d.records)}</Table.Td>
                        <Table.Td>{fmtPct(d.attendanceRate)}</Table.Td>
                        <Table.Td c={(d.lateRate ?? 0) > 25 ? 'orange.7' : undefined}>{fmtPct(d.lateRate)}</Table.Td>
                        <Table.Td>{d.avgLateMinutes ?? '—'} min</Table.Td>
                        <Table.Td>{fmtPct(d.absenceRate)}</Table.Td>
                        <Table.Td>{d.missingCheckout}</Table.Td>
                      </Table.Tr>
                    ))}
                  </Table.Tbody>
                </Table>
              </ScrollArea>
            )}
          </SectionCard>
        </Tabs.Panel>

        <Tabs.Panel value="weekdays">
          <SectionCard title="Lateness and absence by weekday">
            {!data ? <Skeleton h={280} /> : (
              <BarChart
                h={280}
                data={[...data.weekdays].sort((a, b) => a.weekdayIndex - b.weekdayIndex).map((w) => ({ day: w.weekday, 'Late %': w.lateRate ?? 0, 'Absence %': w.absenceRate ?? 0 }))}
                dataKey="day"
                series={[
                  { name: 'Late %', color: 'orange.5' },
                  { name: 'Absence %', color: 'red.6' },
                ]}
                withLegend
                legendProps={{ verticalAlign: 'bottom' }}
                unit="%"
              />
            )}
          </SectionCard>
        </Tabs.Panel>

        <Tabs.Panel value="lateness">
          <SectionCard title={`Employees late on at least ${minDays} days`}>
            {!data ? <Skeleton h={300} /> : data.repeatedLateness.length === 0 ? (
              <EmptyState title="No repeated lateness" message="No employee reaches the threshold in this period." />
            ) : (
              <ScrollArea>
                <Table miw={860}>
                  <Table.Thead>
                    <Table.Tr>
                      <SortTh field="fullName" sort={sort} dir={dir} onSort={onSort}>Employee</SortTh>
                      <SortTh field="departmentName" sort={sort} dir={dir} onSort={onSort}>Department</SortTh>
                      <SortTh field="lateDays" sort={sort} dir={dir} onSort={onSort}>Late days</SortTh>
                      <SortTh field="totalLateMinutes" sort={sort} dir={dir} onSort={onSort}>Total late</SortTh>
                      <SortTh field="avgLateMinutes" sort={sort} dir={dir} onSort={onSort}>Average</SortTh>
                      <SortTh field="maxLateMinutes" sort={sort} dir={dir} onSort={onSort}>Max</SortTh>
                      <SortTh field="lastLateDate" sort={sort} dir={dir} onSort={onSort}>Last late</SortTh>
                    </Table.Tr>
                  </Table.Thead>
                  <Table.Tbody>
                    {sortRows(data.repeatedLateness, sort, dir).map((r) => (
                      <Table.Tr key={r.employeeId} className="clickable-row" onClick={() => navigate(`/attendance?employeeId=${r.employeeId}&status=LATE&from=${from}&to=${to}`)}>
                        <Table.Td>
                          <Text size="sm" fw={500}>{r.fullName}</Text>
                          <Text size="xs" c="dimmed">{r.employeeId} · {r.scheduleId}</Text>
                        </Table.Td>
                        <Table.Td>{r.departmentName}</Table.Td>
                        <Table.Td><Text fw={700} c="orange.7" size="sm">{r.lateDays}</Text><Text size="xs" c="dimmed">of {r.records} days</Text></Table.Td>
                        <Table.Td>{r.totalLateMinutes} min</Table.Td>
                        <Table.Td>{r.avgLateMinutes ?? '—'} min</Table.Td>
                        <Table.Td>{r.maxLateMinutes ?? '—'} min</Table.Td>
                        <Table.Td>{fmtDate(r.lastLateDate)}</Table.Td>
                      </Table.Tr>
                    ))}
                  </Table.Tbody>
                </Table>
              </ScrollArea>
            )}
          </SectionCard>
        </Tabs.Panel>
      </Tabs>
    </>
  );
}
