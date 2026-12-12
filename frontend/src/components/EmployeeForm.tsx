import { useState } from 'react';
import { Alert, Autocomplete, Button, Group, Select, SimpleGrid, Stack, TextInput } from '@mantine/core';
import { DateInput } from '@mantine/dates';
import { useForm } from '@mantine/form';
import dayjs from 'dayjs';
import { api, fieldErrorsOf, notifySuccess, toApiError } from '../api/client';
import type { Department, Employee, Schedule } from '../api/types';
import { useFetch } from '../hooks/useFetch';

export const EMPLOYMENT_TYPES = ['Permanent', 'Fixed-term', 'Part-time', 'Intern', 'Contractor'];
const DISTANCES = ['< 5 km', '5–15 km', '15–30 km', '> 30 km'];
const TRANSPORT = ['Private car', 'Public transport', 'Company bus', 'Walking', 'Motorbike', 'Taxi'];

export function EmployeeForm({ employee, onDone, onCancel }: { employee?: Employee; onDone: (e: Employee) => void; onCancel: () => void }) {
  const depts = useFetch<Department[]>('/departments');
  const schedules = useFetch<Schedule[]>('/schedules');
  const titles = useFetch<string[]>('/employees/job-titles');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const editing = !!employee;
  const form = useForm({
    initialValues: {
      employeeId: employee?.employeeId ?? '',
      fullName: employee?.fullName ?? '',
      departmentId: employee?.departmentId ?? (null as string | null),
      jobTitle: employee?.jobTitle ?? '',
      employmentType: employee?.employmentType ?? 'Permanent',
      scheduleId: employee?.scheduleId ?? (null as string | null),
      hireDate: employee?.hireDate ?? (dayjs().format('YYYY-MM-DD') as string | null),
      phone: employee?.phone ?? '',
      commuteDistance: employee?.commuteDistance ?? '',
      transportMode: employee?.transportMode ?? '',
    },
    validate: {
      employeeId: (v) => (editing || /^E\d{4}$/.test(v.trim()) ? null : 'Format E0000 (letter E + 4 digits)'),
      fullName: (v) => (v.trim().length >= 3 ? null : 'Enter the full name'),
      departmentId: (v) => (v ? null : 'Choose a department'),
      jobTitle: (v) => (v.trim() ? null : 'Enter the job title'),
      scheduleId: (v) => (v ? null : 'Choose a schedule'),
      phone: (v) => (!v || /^[+\d\s-]{6,20}$/.test(v) ? null : 'Invalid phone number'),
    },
  });

  const submit = form.onSubmit(async (v) => {
    setBusy(true);
    setError(null);
    const body = {
      ...v,
      employeeId: v.employeeId.trim().toUpperCase(),
      fullName: v.fullName.trim(),
      phone: v.phone || null,
      commuteDistance: v.commuteDistance || null,
      transportMode: v.transportMode || null,
      version: employee?.version,
    };
    try {
      const res = editing
        ? await api.put<Employee>(`/employees/${employee!.employeeId}`, body)
        : await api.post<Employee>('/employees', body);
      notifySuccess(editing ? 'Employee updated.' : `Employee ${res.data.employeeId} created.`);
      onDone(res.data);
    } catch (e) {
      const err = toApiError(e);
      const fe = fieldErrorsOf(err);
      if (Object.keys(fe).length) form.setErrors(fe);
      setError(err.message);
    } finally {
      setBusy(false);
    }
  });

  return (
    <form onSubmit={submit} noValidate>
      <Stack>
        {error && (
          <Alert color="red" variant="light" role="alert">
            {error}
          </Alert>
        )}
        <SimpleGrid cols={{ base: 1, sm: 2 }}>
          <TextInput label="Employee ID" placeholder="E0241" withAsterisk disabled={editing} {...form.getInputProps('employeeId')} />
          <TextInput label="Full name" withAsterisk {...form.getInputProps('fullName')} />
          <Select
            label="Department"
            withAsterisk
            searchable
            data={(depts.data ?? []).map((d) => ({ value: d.departmentId, label: d.name }))}
            {...form.getInputProps('departmentId')}
          />
          <Autocomplete label="Job title" withAsterisk data={titles.data ?? []} {...form.getInputProps('jobTitle')} />
          <Select label="Employment type" data={EMPLOYMENT_TYPES} allowDeselect={false} {...form.getInputProps('employmentType')} />
          <Select
            label="Schedule"
            withAsterisk
            data={(schedules.data ?? []).filter((s) => s.active).map((s) => ({ value: s.scheduleId, label: s.name }))}
            {...form.getInputProps('scheduleId')}
          />
          <DateInput label="Hire date" valueFormat="D MMM YYYY" maxDate={dayjs().add(1, 'year').format('YYYY-MM-DD')} {...form.getInputProps('hireDate')} />
          <TextInput label="Phone" placeholder="+213 …" {...form.getInputProps('phone')} />
          <Select label="Commute distance" data={DISTANCES} clearable {...form.getInputProps('commuteDistance')} />
          <Select label="Transport mode" data={TRANSPORT} clearable {...form.getInputProps('transportMode')} />
        </SimpleGrid>
        <Group justify="flex-end">
          <Button variant="default" onClick={onCancel}>
            Cancel
          </Button>
          <Button type="submit" loading={busy}>
            {editing ? 'Save changes' : 'Create employee'}
          </Button>
        </Group>
      </Stack>
    </form>
  );
}
