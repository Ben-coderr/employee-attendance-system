import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Badge, Button, Card, Group, SegmentedControl, Stack, Text, ThemeIcon, UnstyledButton } from '@mantine/core';
import { IconAlertTriangle, IconBell, IconCircleCheck, IconInfoCircle, IconAlertOctagon } from '@tabler/icons-react';
import { useFetch } from '../hooks/useFetch';
import { useStream } from '../hooks/useStream';
import { api, notifyError } from '../api/client';
import type { AppNotification, Page } from '../api/types';
import { EmptyState, ErrorAlert, PageHeader, Pager, TableSkeleton } from '../components/ui';
import { fmtDateTime, fmtRelative } from '../lib/format';

const ICON = { INFO: IconInfoCircle, SUCCESS: IconCircleCheck, WARNING: IconAlertTriangle, DANGER: IconAlertOctagon };
const COLOR = { INFO: 'blue', SUCCESS: 'teal', WARNING: 'orange', DANGER: 'red' };

export default function NotificationsPage() {
  const navigate = useNavigate();
  const { refreshUnread, onNotification, unread } = useStream();
  const [filter, setFilter] = useState('all');
  const [page, setPage] = useState(0);
  const { data, error, loading, reload } = useFetch<Page<AppNotification>>('/notifications', { unreadOnly: filter === 'unread' ? true : undefined, page, size: 20 });

  useEffect(() => onNotification(() => reload(true)), [onNotification, reload]);

  const markRead = async (n: AppNotification) => {
    if (n.read) return;
    await api.post(`/notifications/${n.id}/read`).catch(() => undefined);
    refreshUnread();
    reload(true);
  };

  return (
    <>
      <PageHeader
        title="Notifications"
        subtitle={`${unread} unread`}
        actions={
          <Button
            variant="light"
            disabled={unread === 0}
            onClick={() =>
              api
                .post('/notifications/read-all')
                .then(() => {
                  refreshUnread();
                  reload(true);
                })
                .catch((e) => notifyError(e))
            }
          >
            Mark all as read
          </Button>
        }
      />
      <Card withBorder radius="md">
        <SegmentedControl mb="md" value={filter} onChange={(v) => { setFilter(v); setPage(0); }} data={[{ value: 'all', label: 'All' }, { value: 'unread', label: 'Unread' }]} aria-label="Filter notifications" />
        <ErrorAlert error={error} />
        {loading && !data ? (
          <TableSkeleton cols={3} />
        ) : !data || data.items.length === 0 ? (
          <EmptyState icon={<IconBell size={28} />} title="No notifications" message="Alerts about lateness, corrections and the system appear here in real time." />
        ) : (
          <Stack gap={0}>
            {data.items.map((n) => {
              const Icon = ICON[n.severity] ?? IconInfoCircle;
              return (
                <UnstyledButton
                  key={n.id}
                  className="notif-row"
                  p="sm"
                  style={{ borderBottom: '1px solid var(--mantine-color-gray-2)' }}
                  onClick={() => {
                    markRead(n);
                    if (n.link) navigate(n.link);
                  }}
                >
                  <Group wrap="nowrap" align="flex-start">
                    <ThemeIcon variant="light" color={COLOR[n.severity] ?? 'blue'} radius="xl" size="lg">
                      <Icon size={18} />
                    </ThemeIcon>
                    <div style={{ flex: 1, minWidth: 0 }}>
                      <Group gap="xs">
                        <Text fw={n.read ? 500 : 700} size="sm">{n.title}</Text>
                        {!n.read && <Badge size="xs" color="blue">new</Badge>}
                        <Badge size="xs" variant="outline" color="gray">{n.type.replace(/_/g, ' ').toLowerCase()}</Badge>
                      </Group>
                      <Text size="sm" c="dimmed">{n.message}</Text>
                    </div>
                    <Text size="xs" c="dimmed" title={fmtDateTime(n.createdAt)} style={{ whiteSpace: 'nowrap' }}>{fmtRelative(n.createdAt)}</Text>
                  </Group>
                </UnstyledButton>
              );
            })}
          </Stack>
        )}
        {data && data.total > 20 && <Pager page={page} size={20} total={data.total} onPage={setPage} />}
      </Card>
    </>
  );
}
