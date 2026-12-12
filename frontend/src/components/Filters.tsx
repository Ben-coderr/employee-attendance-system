import { DatePickerInput } from '@mantine/dates';
import { Select } from '@mantine/core';
import { IconCalendar } from '@tabler/icons-react';
import dayjs from 'dayjs';
import { useFetch } from '../hooks/useFetch';
import type { Department } from '../api/types';

export function DateRangeFilter({
  from,
  to,
  onChange,
  label = 'Period',
  w = 260,
}: {
  from: string | null;
  to: string | null;
  onChange: (from: string | null, to: string | null) => void;
  label?: string;
  w?: number;
}) {
  return (
    <DatePickerInput
      type="range"
      label={label}
      placeholder="Any date"
      value={[from, to]}
      onChange={([a, b]) => {
        if (a && b) onChange(dayjs(a).format('YYYY-MM-DD'), dayjs(b).format('YYYY-MM-DD'));
        else if (!a && !b) onChange(null, null);
      }}
      valueFormat="D MMM YYYY"
      clearable
      allowSingleDateInRange
      leftSection={<IconCalendar size={16} />}
      w={w}
      presets={[
        { value: [dayjs().startOf('month').format('YYYY-MM-DD'), dayjs().format('YYYY-MM-DD')], label: 'This month' },
        { value: ['2026-10-01', '2026-10-31'], label: 'October 2026' },
        { value: ['2026-11-01', '2026-11-30'], label: 'November 2026' },
      ]}
    />
  );
}

/** Department select backed by /api/departments (scoped by the backend for department managers). */
export function DepartmentSelect({
  value,
  onChange,
  label = 'Department',
  w = 220,
  allLabel = 'All departments',
}: {
  value: string | null;
  onChange: (v: string | null) => void;
  label?: string;
  w?: number;
  allLabel?: string;
}) {
  const { data } = useFetch<Department[]>('/departments');
  return (
    <Select
      label={label}
      placeholder={allLabel}
      data={(data ?? []).map((d) => ({ value: d.departmentId, label: `${d.name} (${d.departmentId})` }))}
      value={value}
      onChange={onChange}
      clearable
      searchable
      w={w}
      nothingFoundMessage="No department"
    />
  );
}

export const STATUS_OPTIONS = [
  { value: 'PRESENT', label: 'Present (on time + late)' },
  { value: 'ON_TIME', label: 'On time' },
  { value: 'LATE', label: 'Late' },
  { value: 'ABSENT', label: 'Absent' },
  { value: 'MISSING_CHECKOUT', label: 'Missing check-out' },
  { value: 'IN_PROGRESS', label: 'In progress' },
  { value: 'EARLY_LEAVE', label: 'Early leave' },
  { value: 'CORRECTED', label: 'Corrected' },
];
