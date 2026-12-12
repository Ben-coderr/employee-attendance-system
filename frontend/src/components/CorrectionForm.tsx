import { useState } from 'react';
import { Alert, Button, Group, Stack, Text, Textarea } from '@mantine/core';
import { DateInput, TimeInput } from '@mantine/dates';
import { useForm } from '@mantine/form';
import { IconInfoCircle } from '@tabler/icons-react';
import dayjs from 'dayjs';
import { api, fieldErrorsOf, notifySuccess, toApiError } from '../api/client';
import type { CorrectionRequest } from '../api/types';

/** Builds LocalDateTime strings; a departure earlier than the arrival is taken as the next day (night shift). */
export function toDateTimes(date: string, arrival: string, departure: string) {
  const a = arrival ? `${date}T${arrival}:00` : null;
  let d: string | null = departure ? `${date}T${departure}:00` : null;
  if (a && d && departure < arrival) d = `${dayjs(date).add(1, 'day').format('YYYY-MM-DD')}T${departure}:00`;
  return { arrival: a, departure: d };
}

export function CorrectionForm({
  initialDate,
  initialArrival,
  initialDeparture,
  onDone,
  onCancel,
}: {
  initialDate?: string | null;
  initialArrival?: string;
  initialDeparture?: string;
  onDone: (r: CorrectionRequest) => void;
  onCancel: () => void;
}) {
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const form = useForm({
    initialValues: {
      workDate: initialDate ?? null as string | null,
      arrival: initialArrival ?? '',
      departure: initialDeparture ?? '',
      reason: '',
    },
    validate: {
      workDate: (v) => (!v ? 'Choose the day to correct' : dayjs(v).isAfter(dayjs(), 'day') ? 'The date cannot be in the future' : null),
      arrival: (v, all) => (!v && !all.departure ? 'Give the arrival and/or departure time' : null),
      reason: (v) => (v.trim().length < 10 ? 'Explain the reason (at least 10 characters)' : null),
    },
  });

  const submit = form.onSubmit(async (v) => {
    setBusy(true);
    setError(null);
    const t = toDateTimes(v.workDate!, v.arrival, v.departure);
    try {
      const res = await api.post<CorrectionRequest>('/corrections', {
        workDate: v.workDate,
        requestedArrival: t.arrival,
        requestedDeparture: t.departure,
        reason: v.reason.trim(),
      });
      notifySuccess('Your correction request was sent to HR.', 'Request submitted');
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
        <Alert variant="light" color="blue" icon={<IconInfoCircle size={18} />} p="xs">
          <Text size="xs">
            Ask HR to fix a forgotten or wrong check-in/check-out. HR checks the request and, once approved, the record is
            corrected and the change is kept in the history.
          </Text>
        </Alert>
        {error && (
          <Alert color="red" variant="light" role="alert">
            {error}
          </Alert>
        )}
        <DateInput label="Day" placeholder="Pick the day" valueFormat="ddd D MMM YYYY" maxDate={dayjs().format('YYYY-MM-DD')} withAsterisk {...form.getInputProps('workDate')} />
        <Group grow>
          <TimeInput label="Real arrival" {...form.getInputProps('arrival')} />
          <TimeInput label="Real departure" {...form.getInputProps('departure')} />
        </Group>
        <Textarea label="Reason" placeholder="e.g. Badge reader was down, I arrived at 08:25" autosize minRows={3} withAsterisk maxLength={1000} {...form.getInputProps('reason')} />
        <Group justify="flex-end">
          <Button variant="default" onClick={onCancel}>
            Cancel
          </Button>
          <Button type="submit" loading={busy}>
            Submit request
          </Button>
        </Group>
      </Stack>
    </form>
  );
}
