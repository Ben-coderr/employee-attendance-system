import { useState } from 'react';
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom';
import { Alert, Box, Button, Center, Checkbox, Paper, PasswordInput, Stack, Text, TextInput, Title } from '@mantine/core';
import { useForm } from '@mantine/form';
import { IconAlertCircle, IconLock } from '@tabler/icons-react';
import { LogoMark } from '../components/Logo';
import { useAuth } from '../auth/AuthContext';
import { landingFor } from '../auth/roles';
import { toApiError } from '../api/client';
import { FullPageLoader } from '../auth/Guards';

export default function LoginPage() {
  const { me, loading, login } = useAuth();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const [error, setError] = useState<{ code: string; message: string } | null>(null);
  const [busy, setBusy] = useState(false);
  const form = useForm({
    initialValues: { username: '', password: '', rememberMe: false },
    validate: {
      username: (v) => (v.trim() ? null : 'Enter your username'),
      password: (v) => (v ? null : 'Enter your password'),
    },
  });

  if (loading) return <FullPageLoader />;
  if (me) return <Navigate to={landingFor(me)} replace />;

  const submit = form.onSubmit(async (v) => {
    setBusy(true);
    setError(null);
    try {
      const m = await login(v.username.trim(), v.password, v.rememberMe);
      const next = params.get('next');
      navigate(m.mustChangePassword ? '/change-password' : next && next.startsWith('/') && next !== '/login' ? next : landingFor(m), {
        replace: true,
      });
    } catch (e) {
      const err = toApiError(e);
      setError(err);
      form.setFieldValue('password', '');
    } finally {
      setBusy(false);
    }
  });

  return (
    <Box className="login-bg">
      <Center mih="100vh" p="md">
        <Stack w="100%" maw={420} gap="lg">
          <Stack align="center" gap={6}>
            <Box style={{ borderRadius: 20, boxShadow: '0 10px 30px rgba(0,0,0,.25)' }}>
              <LogoMark size={68} onDark />
            </Box>
            <Title order={1} c="white" ta="center" fz={28}>
              Pointage — Employee Attendance
            </Title>
            <Text c="blue.1" ta="center" size="sm">
              Système de Gestion de Pointage des Employés
            </Text>
          </Stack>
          <Paper radius="lg" p="xl" shadow="xl">
            <form onSubmit={submit} noValidate>
              <Stack>
                <Title order={3} fz={20}>
                  Sign in to your account
                </Title>
                {error && (
                  <Alert
                    color={error.code === 'ACCOUNT_LOCKED' ? 'orange' : 'red'}
                    icon={error.code === 'ACCOUNT_LOCKED' ? <IconLock size={18} /> : <IconAlertCircle size={18} />}
                    variant="light"
                    role="alert"
                  >
                    {error.message}
                  </Alert>
                )}
                <TextInput
                  label="Username"
                  placeholder="e.g. e0001"
                  autoComplete="username"
                  autoFocus
                  {...form.getInputProps('username')}
                />
                <PasswordInput label="Password" autoComplete="current-password" {...form.getInputProps('password')} />
                <Checkbox label="Keep me signed in on this computer" {...form.getInputProps('rememberMe', { type: 'checkbox' })} />
                <Button type="submit" loading={busy} fullWidth size="md">
                  Sign in
                </Button>
                <Text size="xs" c="dimmed" ta="center">
                  Forgot your password? Contact the IT administrator; passwords are reset by IT.
                </Text>
              </Stack>
            </form>
          </Paper>
          <Text size="xs" c="blue.1" ta="center">
            Check-in is accepted only from registered company workstations on the company network.
          </Text>
        </Stack>
      </Center>
    </Box>
  );
}
