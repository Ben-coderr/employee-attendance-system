import { Badge, Group, Tooltip } from '@mantine/core';
import type { AttendanceRecord } from '../api/types';
import { fmtMinutes } from '../lib/format';

export const STATUS_META: Record<string, { label: string; color: string }> = {
  PRESENT: { label: 'On time', color: 'green' },
  LATE: { label: 'Late', color: 'orange' },
  ABSENT: { label: 'Absent', color: 'red' },
  MISSING_CHECKOUT: { label: 'Missing check-out', color: 'grape' },
  IN_PROGRESS: { label: 'In progress', color: 'blue' },
  EARLY_LEAVE: { label: 'Early leave', color: 'yellow' },
  CORRECTED: { label: 'Corrected', color: 'gray' },
  ON_TIME: { label: 'On time', color: 'green' },
};

export const REQUEST_META: Record<string, { label: string; color: string }> = {
  PENDING: { label: 'Pending', color: 'blue' },
  APPROVED: { label: 'Approved', color: 'green' },
  REJECTED: { label: 'Rejected', color: 'red' },
  CANCELLED: { label: 'Cancelled', color: 'gray' },
};

export const LEAVE_TYPES: Record<string, { label: string; color: string }> = {
  ANNUAL: { label: 'Annual leave', color: 'teal' },
  SICK: { label: 'Sick leave', color: 'red' },
  TRAINING: { label: 'Training', color: 'indigo' },
  UNPAID: { label: 'Unpaid leave', color: 'gray' },
  OTHER: { label: 'Other', color: 'grape' },
};

export function LeaveTypeBadge({ type }: { type: string }) {
  const m = LEAVE_TYPES[type] ?? { label: type, color: 'gray' };
  return (
    <Badge variant="light" color={m.color} size="sm">
      {m.label}
    </Badge>
  );
}

export function StatusBadge({ status, size = 'sm' }: { status: string | null | undefined; size?: string }) {
  if (!status) return <>—</>;
  const m = STATUS_META[status] ?? { label: status, color: 'gray' };
  return (
    <Badge color={m.color} variant={status === 'CORRECTED' ? 'outline' : 'light'} size={size} radius="sm">
      {m.label}
    </Badge>
  );
}

export function RequestBadge({ status }: { status: string }) {
  const m = REQUEST_META[status] ?? { label: status, color: 'gray' };
  return (
    <Badge color={m.color} variant="light" size="sm" radius="sm">
      {m.label}
    </Badge>
  );
}

/** Primary status plus the secondary flags a record can carry (late on a missing check-out, early leave, corrected). */
export function RecordBadges({ r }: { r: AttendanceRecord }) {
  const late = (r.lateMinutes ?? 0) > 0;
  return (
    <Group gap={4} wrap="nowrap">
      <StatusBadge status={r.status} />
      {late && r.status !== 'LATE' && r.status !== 'ABSENT' && (
        <Tooltip label={`${fmtMinutes(r.lateMinutes)} late`}>
          <Badge color="orange" variant="dot" size="sm" radius="sm">
            Late
          </Badge>
        </Tooltip>
      )}
      {(r.earlyLeaveMinutes ?? 0) > 0 && (
        <Tooltip label={`Left ${fmtMinutes(r.earlyLeaveMinutes)} early`}>
          <Badge color="yellow" variant="light" size="sm" radius="sm">
            Early leave
          </Badge>
        </Tooltip>
      )}
      {r.corrected && (
        <Badge color="gray" variant="outline" size="sm" radius="sm">
          Corrected
        </Badge>
      )}
    </Group>
  );
}
