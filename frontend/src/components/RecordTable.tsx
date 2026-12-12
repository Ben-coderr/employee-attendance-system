import { Table, Text, ScrollArea } from '@mantine/core';
import type { ReactNode } from 'react';
import type { AttendanceRecord } from '../api/types';
import { fmtDate, fmtMinutes, fmtTime } from '../lib/format';
import { RecordBadges } from './StatusBadge';
import { EmptyState } from './ui';

/** Compact read-only list of attendance records (dashboards, employee detail). */
export function RecordTable({
  rows,
  showEmployee = false,
  onRow,
  action,
  empty = 'No attendance records yet.',
}: {
  rows: AttendanceRecord[];
  showEmployee?: boolean;
  onRow?: (r: AttendanceRecord) => void;
  action?: (r: AttendanceRecord) => ReactNode;
  empty?: string;
}) {
  if (!rows.length) return <EmptyState title="No records" message={empty} />;
  return (
    <ScrollArea>
      <Table miw={showEmployee ? 820 : 640}>
        <Table.Thead>
          <Table.Tr>
            <Table.Th>Date</Table.Th>
            {showEmployee && <Table.Th>Employee</Table.Th>}
            <Table.Th>Shift</Table.Th>
            <Table.Th>Arrival</Table.Th>
            <Table.Th>Departure</Table.Th>
            <Table.Th>Late</Table.Th>
            <Table.Th>Worked</Table.Th>
            <Table.Th>Status</Table.Th>
            {action && <Table.Th />}
          </Table.Tr>
        </Table.Thead>
        <Table.Tbody>
          {rows.map((r) => (
            <Table.Tr key={r.recordId} onClick={onRow ? () => onRow(r) : undefined} className={onRow ? 'clickable-row' : undefined}>
              <Table.Td>
                <Text size="sm" fw={500}>
                  {fmtDate(r.workDate)}
                </Text>
              </Table.Td>
              {showEmployee && (
                <Table.Td>
                  <Text size="sm">{r.fullName}</Text>
                  <Text size="xs" c="dimmed">
                    {r.employeeId} · {r.departmentName}
                  </Text>
                </Table.Td>
              )}
              <Table.Td>
                <Text size="sm" c="dimmed">
                  {fmtTime(r.scheduledStart)}–{fmtTime(r.scheduledEnd)}
                </Text>
              </Table.Td>
              <Table.Td>{fmtTime(r.arrivalTime)}</Table.Td>
              <Table.Td>{fmtTime(r.departureTime)}</Table.Td>
              <Table.Td>
                {(r.lateMinutes ?? 0) > 0 ? (
                  <Text size="sm" c="orange.7" fw={500}>
                    {fmtMinutes(r.lateMinutes)}
                  </Text>
                ) : (
                  '—'
                )}
              </Table.Td>
              <Table.Td>{fmtMinutes(r.workedMinutes)}</Table.Td>
              <Table.Td>
                <RecordBadges r={r} />
              </Table.Td>
              {action && <Table.Td onClick={(e) => e.stopPropagation()}>{action(r)}</Table.Td>}
            </Table.Tr>
          ))}
        </Table.Tbody>
      </Table>
    </ScrollArea>
  );
}
