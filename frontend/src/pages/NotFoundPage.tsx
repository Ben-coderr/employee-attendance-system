import { Button, Center, Stack, Text, Title } from '@mantine/core';
import { useNavigate } from 'react-router-dom';

export default function NotFoundPage() {
  const navigate = useNavigate();
  return (
    <Center mih="60vh">
      <Stack align="center" gap="xs">
        <Title order={1} fz={72} c="gray.4">
          404
        </Title>
        <Title order={2}>Page not found</Title>
        <Text c="dimmed">The page you are looking for does not exist or was moved.</Text>
        <Button mt="md" onClick={() => navigate('/')}>
          Go to my home page
        </Button>
      </Stack>
    </Center>
  );
}
