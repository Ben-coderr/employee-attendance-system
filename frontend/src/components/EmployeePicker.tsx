import { useState } from 'react';
import { MultiSelect, Select } from '@mantine/core';
import { useDebouncedValue } from '@mantine/hooks';
import { useFetch } from '../hooks/useFetch';
import type { Employee, Page } from '../api/types';

/** Searchable employee select (server-side search on /api/employees). */
export function EmployeePicker({
  value,
  onChange,
  label = 'Employee',
  departmentId,
  placeholder = 'Search by name or ID',
  clearable = true,
  error,
}: {
  value: string | null;
  onChange: (v: string | null) => void;
  label?: string;
  departmentId?: string | null;
  placeholder?: string;
  clearable?: boolean;
  error?: React.ReactNode;
}) {
  const [search, setSearch] = useState('');
  const [dq] = useDebouncedValue(search, 300);
  const { data } = useFetch<Page<Employee>>('/employees', { q: dq, departmentId, status: 'ACTIVE', size: 50 });
  const opts = (data?.items ?? []).map((e) => ({ value: e.employeeId, label: `${e.fullName} (${e.employeeId})` }));
  if (value && !opts.some((o) => o.value === value)) opts.unshift({ value, label: value });
  return (
    <Select
      label={label}
      placeholder={placeholder}
      data={opts}
      value={value}
      onChange={onChange}
      searchable
      searchValue={search}
      onSearchChange={setSearch}
      clearable={clearable}
      nothingFoundMessage="No employee found"
      filter={({ options }) => options}
      error={error}
    />
  );
}

export function EmployeeMultiPicker({ value, onChange, label = 'Employees' }: { value: string[]; onChange: (v: string[]) => void; label?: string }) {
  const [search, setSearch] = useState('');
  const [dq] = useDebouncedValue(search, 300);
  const { data } = useFetch<Page<Employee>>('/employees', { q: dq, status: 'ACTIVE', size: 50 });
  const opts = (data?.items ?? []).map((e) => ({ value: e.employeeId, label: `${e.fullName} (${e.employeeId}) · ${e.scheduleId}` }));
  for (const v of value) if (!opts.some((o) => o.value === v)) opts.push({ value: v, label: v });
  return (
    <MultiSelect
      label={label}
      placeholder="Search by name or ID"
      data={opts}
      value={value}
      onChange={onChange}
      searchable
      searchValue={search}
      onSearchChange={setSearch}
      nothingFoundMessage="No employee found"
      filter={({ options }) => options}
      clearable
    />
  );
}
