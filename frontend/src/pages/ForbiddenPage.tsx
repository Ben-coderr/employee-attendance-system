import { Button, Center, Stack, Text, ThemeIcon, Title } from '@mantine/core';
import { IconLock } from '@tabler/icons-react';
import { useNavigate } from 'react-router-dom';

export default function ForbiddenPage({ message }: { message?: string }) {
  const navigate = useNavigate();
  return (
    <Center mih="60vh">
      <Stack align="center" gap="xs">
        <ThemeIcon size={72} radius="xl" color="red" variant="light">
          <IconLock size={40} />
        </ThemeIcon>
        <Title order={1} fz={40}>
          403 — Access denied
        </Title>
        <Text c="dimmed" ta="center" maw={460}>
          {message ?? 'Your role does not give you access to this page. Contact your administrator if you think this is a mistake.'}
        </Text>
        <Button mt="md" onClick={() => navigate('/')}>
          Go to my home page
        </Button>
      </Stack>
    </Center>
  );
}
