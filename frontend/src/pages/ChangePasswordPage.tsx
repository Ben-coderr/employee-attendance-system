import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Alert, Box, Button, Center, Group, List, Paper, PasswordInput, Progress, Stack, Text, Title } from '@mantine/core';
import { useForm } from '@mantine/form';
import { IconInfoCircle } from '@tabler/icons-react';
import { useAuth } from '../auth/AuthContext';
import { landingFor } from '../auth/roles';
import { api, fieldErrorsOf, notifySuccess, toApiError } from '../api/client';

export default function ChangePasswordPage() {
  const { me, reload, logout } = useAuth();
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const username = me?.username ?? '';
  const form = useForm({
    initialValues: { currentPassword: '', newPassword: '', confirm: '' },
    validate: {
      currentPassword: (v) => (v ? null : 'Enter your current password'),
      newPassword: (v, all) => {
        if (v.length < 10) return 'At least 10 characters';
        if (!/[A-Za-z]/.test(v) || !/\d/.test(v)) return 'Use both letters and digits';
        if (username && v.toLowerCase().includes(username.toLowerCase())) return 'Must not contain your username';
        if (v === all.currentPassword) return 'Choose a password different from the current one';
        return null;
      },
      confirm: (v, all) => (v === all.newPassword ? null : 'Passwords do not match'),
    },
  });

  const pwd = form.values.newPassword;
  const score = [pwd.length >= 10, /[A-Za-z]/.test(pwd), /\d/.test(pwd), /[^A-Za-z0-9]/.test(pwd) || pwd.length >= 14].filter(Boolean).length;

  const submit = form.onSubmit(async (v) => {
    setBusy(true);
    setError(null);
    try {
      const res = await api.post<{ message?: string }>('/auth/change-password', {
        currentPassword: v.currentPassword,
        newPassword: v.newPassword,
      });
      notifySuccess(res.data?.message ?? 'Your password has been changed.');
      const m = await reload();
      navigate(m ? landingFor({ ...m, mustChangePassword: false }) : '/login', { replace: true });
    } catch (e) {
      const err = toApiError(e);
      const fe = fieldErrorsOf(err);
      if (Object.keys(fe).length) form.setErrors(fe);
      setError(err.message);
    } finally {
      setBusy(false);
    }
  });

  const forced = !!me?.mustChangePassword;

  const content = (
    <Paper withBorder radius="lg" p="xl" maw={480} w="100%">
      <form onSubmit={submit} noValidate>
        <Stack>
          <Box>
            <Title order={2} fz={22}>
              Change password
            </Title>
            <Text c="dimmed" size="sm">
              {me?.fullName} · {me?.username}
            </Text>
          </Box>
          {forced && (
            <Alert color="orange" icon={<IconInfoCircle size={18} />} variant="light">
              You must choose a new password before continuing.
            </Alert>
          )}
          {error && (
            <Alert color="red" variant="light" role="alert">
              {error}
            </Alert>
          )}
          <PasswordInput label="Current password" autoComplete="current-password" {...form.getInputProps('currentPassword')} />
          <PasswordInput label="New password" autoComplete="new-password" {...form.getInputProps('newPassword')} />
          <Progress value={score * 25} color={score < 3 ? 'red' : score < 4 ? 'yellow' : 'teal'} size="sm" aria-label="Password strength" />
          <PasswordInput label="Confirm new password" autoComplete="new-password" {...form.getInputProps('confirm')} />
          <List size="xs" c="dimmed" spacing={2}>
            <List.Item>At least 10 characters, with letters and digits</List.Item>
            <List.Item>Must not contain your username</List.Item>
          </List>
          <Group justify="space-between">
            {forced ? (
              <Button variant="subtle" color="gray" onClick={() => logout().then(() => navigate('/login'))}>
                Sign out
              </Button>
            ) : (
              <Button variant="default" onClick={() => navigate(-1)}>
                Cancel
              </Button>
            )}
            <Button type="submit" loading={busy}>
              Update password
            </Button>
          </Group>
        </Stack>
      </form>
    </Paper>
  );

  return (
    <Center mih="100vh" p="md" bg="var(--app-bg)">
      {content}
    </Center>
  );
}
