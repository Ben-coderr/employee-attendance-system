import { Box, Group, Text } from '@mantine/core';

/**
 * Pointage brand mark: a day ring with a check mark breaking out of it (presence confirmed).
 * Flat, one colour, transparent background. Same drawing as public/favicon.svg and the PWA icons.
 */
export function LogoMark({ size = 36, onDark = false }: { size?: number; onDark?: boolean }) {
  const c = onDark ? '#ffffff' : '#1c64f2';
  return (
    <svg width={size} height={size} viewBox="4 8 52 52" role="img" aria-label="Pointage" style={{ flex: 'none', display: 'block' }}>
      <path d="M49.70 30.53 A20 20 0 1 1 37.49 15.46" fill="none" stroke={c} strokeWidth="6" strokeLinecap="round" />
      <path d="M21 33.5 L28.5 41 L50 16" fill="none" stroke={c} strokeWidth="6" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  );
}

/** Mark + word mark. `compact` hides the words (collapsed sidebar, small screens). */
export function Logo({ size = 36, compact = false, subtitle = 'Employee Attendance' }: { size?: number; compact?: boolean; subtitle?: string }) {
  return (
    <Group gap={10} wrap="nowrap">
      <LogoMark size={size} />
      {!compact && (
        <Box>
          <Text fw={800} lh={1.05} size="lg" style={{ letterSpacing: -0.3 }}>
            Pointage
          </Text>
          <Text size="xs" c="dimmed" lh={1.1}>
            {subtitle}
          </Text>
        </Box>
      )}
    </Group>
  );
}
