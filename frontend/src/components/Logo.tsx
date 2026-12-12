import { useId } from 'react';
import { Box, Group, Text } from '@mantine/core';

/**
 * Pointage brand mark: a day ring (clock) with a check (presence confirmed) and an amber dot (the
 * moment you clock in). Same drawing as public/favicon.svg and the PWA icons.
 */
export function LogoMark({ size = 36, onDark = false }: { size?: number; onDark?: boolean }) {
  const id = useId().replace(/:/g, '');
  return (
    <svg width={size} height={size} viewBox="0 0 64 64" role="img" aria-label="Pointage" style={{ flex: 'none', display: 'block' }}>
      <defs>
        <linearGradient id={`g${id}`} x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="#2563eb" />
          <stop offset="1" stopColor="#0d9488" />
        </linearGradient>
      </defs>
      <rect width="64" height="64" rx="16" fill={onDark ? '#ffffff' : `url(#g${id})`} />
      <path
        d="M48.91 25.84 A18 18 0 1 1 35.13 14.27"
        fill="none"
        stroke={onDark ? `url(#g${id})` : '#fff'}
        strokeWidth="5"
        strokeLinecap="round"
      />
      <path
        d="M23.5 32.5 L29.5 38.5 L41.5 25.5"
        fill="none"
        stroke={onDark ? `url(#g${id})` : '#fff'}
        strokeWidth="5"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
      <circle cx="43.6" cy="18.2" r="3.6" fill="#fbbf24" />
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
