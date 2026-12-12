import { Box, Group, Text } from '@mantine/core';

/**
 * Pointage brand mark: a flat tile with a day ring (clock) and a check (presence confirmed).
 * Same drawing as public/favicon.svg and the PWA icons.
 */
export function LogoMark({ size = 36, onDark = false }: { size?: number; onDark?: boolean }) {
  const fg = onDark ? '#1c64f2' : '#ffffff';
  return (
    <svg width={size} height={size} viewBox="0 0 64 64" role="img" aria-label="Pointage" style={{ flex: 'none', display: 'block' }}>
      <rect width="64" height="64" rx="16" fill={onDark ? '#ffffff' : '#1c64f2'} />
      <path d="M48.91 25.84 A18 18 0 1 1 35.13 14.27" fill="none" stroke={fg} strokeWidth="5" strokeLinecap="round" />
      <path d="M23.5 32.5 L29.5 38.5 L41.5 25.5" fill="none" stroke={fg} strokeWidth="5" strokeLinecap="round" strokeLinejoin="round" />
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
