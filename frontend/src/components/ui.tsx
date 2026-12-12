import type { ReactNode } from 'react';
import {
  Alert,
  Box,
  Card,
  Center,
  Group,
  Paper,
  Skeleton,
  Stack,
  Table,
  Text,
  ThemeIcon,
  Title,
  UnstyledButton,
  Pagination,
  Select,
} from '@mantine/core';
import { IconAlertTriangle, IconChevronDown, IconChevronUp, IconSelector, IconInbox } from '@tabler/icons-react';
import type { ApiError } from '../api/client';

export function PageHeader({ title, subtitle, actions }: { title: string; subtitle?: ReactNode; actions?: ReactNode }) {
  return (
    <Group justify="space-between" align="flex-end" mb="lg" wrap="wrap" gap="sm">
      <Box>
        <Title order={2} fz={{ base: 22, sm: 26 }}>
          {title}
        </Title>
        {subtitle && (
          <Text c="dimmed" size="sm" mt={4} component="div">
            {subtitle}
          </Text>
        )}
      </Box>
      {actions && <Group gap="xs">{actions}</Group>}
    </Group>
  );
}

export function StatCard({
  label,
  value,
  hint,
  icon,
  color = 'blue',
  onClick,
  loading,
}: {
  label: string;
  value: ReactNode;
  hint?: ReactNode;
  icon?: ReactNode;
  color?: string;
  onClick?: () => void;
  loading?: boolean;
}) {
  const inner = (
    <Paper withBorder p="md" radius="md" h="100%" className={onClick ? 'stat-card clickable' : 'stat-card'}>
      <Group justify="space-between" align="flex-start" wrap="nowrap">
        <Box>
          <Text size="xs" c="dimmed" tt="uppercase" fw={700} lts={0.4}>
            {label}
          </Text>
          {loading ? (
            <Skeleton h={30} w={80} mt={6} />
          ) : (
            <Text fz={28} fw={700} lh={1.2} mt={4}>
              {value}
            </Text>
          )}
          {hint && (
            <Text size="xs" c="dimmed" mt={4}>
              {hint}
            </Text>
          )}
        </Box>
        {icon && (
          <ThemeIcon variant="light" color={color} size={42} radius="md">
            {icon}
          </ThemeIcon>
        )}
      </Group>
    </Paper>
  );
  if (!onClick) return inner;
  return (
    <UnstyledButton onClick={onClick} w="100%" h="100%" aria-label={`${label}: open list`}>
      {inner}
    </UnstyledButton>
  );
}

export function EmptyState({ title = 'Nothing to show', message, icon }: { title?: string; message?: ReactNode; icon?: ReactNode }) {
  return (
    <Center py={40}>
      <Stack align="center" gap={6}>
        <ThemeIcon size={52} radius="xl" variant="light" color="gray">
          {icon ?? <IconInbox size={28} />}
        </ThemeIcon>
        <Text fw={600}>{title}</Text>
        {message && (
          <Text size="sm" c="dimmed" ta="center" maw={420}>
            {message}
          </Text>
        )}
      </Stack>
    </Center>
  );
}

export function ErrorAlert({ error, title = 'Could not load data' }: { error: ApiError | null; title?: string }) {
  if (!error) return null;
  return (
    <Alert color="red" variant="light" icon={<IconAlertTriangle size={18} />} title={title} mb="md">
      {error.message}
    </Alert>
  );
}

export function SectionCard({ title, actions, children, p = 'md' }: { title?: ReactNode; actions?: ReactNode; children: ReactNode; p?: string }) {
  return (
    <Card withBorder radius="md" p={p}>
      {(title || actions) && (
        <Group justify="space-between" mb="sm" wrap="nowrap">
          {typeof title === 'string' ? (
            <Text fw={600} size="md">
              {title}
            </Text>
          ) : (
            title
          )}
          {actions}
        </Group>
      )}
      {children}
    </Card>
  );
}

export function TableSkeleton({ rows = 8, cols = 6 }: { rows?: number; cols?: number }) {
  return (
    <Table>
      <Table.Tbody>
        {Array.from({ length: rows }).map((_, i) => (
          <Table.Tr key={i}>
            {Array.from({ length: cols }).map((__, j) => (
              <Table.Td key={j}>
                <Skeleton h={14} />
              </Table.Td>
            ))}
          </Table.Tr>
        ))}
      </Table.Tbody>
    </Table>
  );
}

export type SortDir = 'asc' | 'desc';

export function SortTh({
  children,
  field,
  sort,
  dir,
  onSort,
  ...rest
}: {
  children: ReactNode;
  field: string;
  sort: string;
  dir: SortDir;
  onSort: (field: string) => void;
  w?: number | string;
  ta?: 'left' | 'right' | 'center';
}) {
  const active = sort === field;
  const Icon = active ? (dir === 'asc' ? IconChevronUp : IconChevronDown) : IconSelector;
  return (
    <Table.Th {...rest} aria-sort={active ? (dir === 'asc' ? 'ascending' : 'descending') : 'none'}>
      <UnstyledButton onClick={() => onSort(field)} className="sort-th">
        <Group gap={4} wrap="nowrap">
          <Text fw={600} size="sm">
            {children}
          </Text>
          <Icon size={14} stroke={1.6} />
        </Group>
      </UnstyledButton>
    </Table.Th>
  );
}

/** Client-side sort helper for arrays of plain objects. */
export function sortRows<T>(rows: T[], field: string, dir: SortDir): T[] {
  const mul = dir === 'asc' ? 1 : -1;
  return [...rows].sort((a, b) => {
    const av = (a as Record<string, unknown>)[field];
    const bv = (b as Record<string, unknown>)[field];
    if (av === bv) return 0;
    if (av === null || av === undefined) return 1;
    if (bv === null || bv === undefined) return -1;
    if (typeof av === 'number' && typeof bv === 'number') return (av - bv) * mul;
    return String(av).localeCompare(String(bv), undefined, { numeric: true }) * mul;
  });
}

export function Pager({
  page,
  size,
  total,
  onPage,
  onSize,
}: {
  page: number;
  size: number;
  total: number;
  onPage: (p: number) => void;
  onSize?: (s: number) => void;
}) {
  const pages = Math.max(1, Math.ceil(total / size));
  const from = total === 0 ? 0 : page * size + 1;
  const to = Math.min(total, (page + 1) * size);
  return (
    <Group justify="space-between" mt="md" wrap="wrap" gap="sm">
      <Group gap="xs">
        <Text size="sm" c="dimmed">
          {from}–{to} of {total.toLocaleString('en-US')}
        </Text>
        {onSize && (
          <Select
            aria-label="Rows per page"
            size="xs"
            w={90}
            data={['10', '20', '50', '100']}
            value={String(size)}
            onChange={(v) => v && onSize(Number(v))}
            allowDeselect={false}
          />
        )}
      </Group>
      <Pagination size="sm" total={pages} value={page + 1} onChange={(p) => onPage(p - 1)} siblings={1} boundaries={1} />
    </Group>
  );
}
