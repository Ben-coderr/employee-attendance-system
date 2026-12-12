import { useEffect, useState } from 'react';
import { NavLink as RouterLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import {
  ActionIcon,
  AppShell,
  Avatar,
  Badge,
  Box,
  Burger,
  Button,
  Divider,
  Group,
  Indicator,
  Menu,
  NavLink,
  Popover,
  ScrollArea,
  Stack,
  Text,
  Tooltip,
  UnstyledButton,
} from '@mantine/core';
import { useDisclosure, useHotkeys, useLocalStorage, useMediaQuery } from '@mantine/hooks';
import {
  IconLayoutSidebarLeftCollapse,
  IconLayoutSidebarLeftExpand,
  IconBeach,
  IconBell,
  IconBuilding,
  IconCalendarStats,
  IconChartBar,
  IconChecklist,
  IconClockHour4,
  IconDatabaseImport,
  IconDeviceDesktop,
  IconFileAnalytics,
  IconHome,
  IconKey,
  IconLayoutDashboard,
  IconLogout,
  IconSettings,
  IconShieldCheck,
  IconUserCircle,
  IconUsers,
  IconUsersGroup,
  IconFilePencil,
  IconCircleFilled,
} from '@tabler/icons-react';
import { useAuth } from '../auth/AuthContext';
import { Logo } from './Logo';
import { can, ROLE_LABELS, type Area } from '../auth/roles';
import { useStream } from '../hooks/useStream';
import { api } from '../api/client';
import type { AppNotification, Page } from '../api/types';
import { fmtRelative, initials } from '../lib/format';

interface Item {
  to: string;
  label: string;
  icon: typeof IconHome;
  area?: Area;
}

const MY_ITEMS: Item[] = [
  { to: '/me', label: 'My dashboard', icon: IconHome },
  { to: '/my/attendance', label: 'My attendance', icon: IconCalendarStats },
  { to: '/my/requests', label: 'My requests', icon: IconFilePencil },
  { to: '/my/leave', label: 'My leave', icon: IconBeach },
];

const STAFF_ITEMS: Item[] = [
  { to: '/dashboard', label: 'Dashboard', icon: IconLayoutDashboard, area: 'dashboard' },
  { to: '/attendance', label: 'Attendance', icon: IconClockHour4, area: 'attendance' },
  { to: '/employees', label: 'Employees', icon: IconUsers, area: 'employees' },
  { to: '/departments', label: 'Departments', icon: IconBuilding, area: 'departments' },
  { to: '/schedules', label: 'Schedules', icon: IconCalendarStats, area: 'schedules' },
  { to: '/corrections', label: 'Corrections', icon: IconChecklist, area: 'corrections' },
  { to: '/leave', label: 'Leave', icon: IconBeach, area: 'leave' },
  { to: '/reports', label: 'Reports', icon: IconFileAnalytics, area: 'reports' },
];

const ADMIN_ITEMS: Item[] = [
  { to: '/users', label: 'Users', icon: IconUsersGroup, area: 'users' },
  { to: '/workstations', label: 'Workstations', icon: IconDeviceDesktop, area: 'workstations' },
  { to: '/import', label: 'Data import', icon: IconDatabaseImport, area: 'import' },
  { to: '/audit', label: 'Audit log', icon: IconShieldCheck, area: 'audit' },
  { to: '/settings', label: 'Settings', icon: IconSettings, area: 'settings' },
];

const SEVERITY_COLOR: Record<string, string> = { INFO: 'blue', SUCCESS: 'teal', WARNING: 'orange', DANGER: 'red' };

function Bell() {
  const { unread, refreshUnread, onNotification } = useStream();
  const [opened, setOpened] = useState(false);
  const [items, setItems] = useState<AppNotification[] | null>(null);
  const navigate = useNavigate();

  const load = () =>
    api
      .get<Page<AppNotification>>('/notifications', { params: { size: 6 } })
      .then((r) => setItems(r.data.items))
      .catch(() => setItems([]));

  useEffect(() => onNotification(() => opened && load()), [onNotification, opened]);

  const open = (n: AppNotification) => {
    setOpened(false);
    if (!n.read) api.post(`/notifications/${n.id}/read`).then(refreshUnread).catch(() => undefined);
    if (n.link) navigate(n.link);
  };

  return (
    <Popover
      width={360}
      position="bottom-end"
      shadow="md"
      opened={opened}
      onChange={setOpened}
      onOpen={load}
      withinPortal
    >
      <Popover.Target>
        <Indicator label={unread > 99 ? '99+' : unread} size={18} color="red" disabled={unread === 0} offset={4}>
          <ActionIcon
            variant="subtle"
            color="gray"
            size="lg"
            aria-label={`Notifications, ${unread} unread`}
            onClick={() => {
              setOpened((o) => !o);
              if (!opened) load();
            }}
          >
            <IconBell size={22} />
          </ActionIcon>
        </Indicator>
      </Popover.Target>
      <Popover.Dropdown p={0}>
        <Group justify="space-between" px="md" py="sm">
          <Text fw={600}>Notifications</Text>
          {unread > 0 && (
            <Button
              size="compact-xs"
              variant="subtle"
              onClick={() =>
                api.post('/notifications/read-all').then(() => {
                  refreshUnread();
                  load();
                })
              }
            >
              Mark all read
            </Button>
          )}
        </Group>
        <Divider />
        <ScrollArea.Autosize mah={360}>
          {items === null ? (
            <Text p="md" size="sm" c="dimmed">
              Loading…
            </Text>
          ) : items.length === 0 ? (
            <Text p="md" size="sm" c="dimmed">
              You're all caught up.
            </Text>
          ) : (
            items.map((n) => (
              <UnstyledButton key={n.id} onClick={() => open(n)} className="notif-row" w="100%" px="md" py="xs">
                <Group gap="sm" wrap="nowrap" align="flex-start">
                  <IconCircleFilled size={8} style={{ marginTop: 7, flex: 'none' }} color={n.read ? 'transparent' : 'var(--mantine-color-blue-6)'} />
                  <Box style={{ minWidth: 0 }}>
                    <Group gap={6} wrap="nowrap">
                      <Badge size="xs" variant="light" color={SEVERITY_COLOR[n.severity] ?? 'blue'}>
                        {n.type.replace(/_/g, ' ').toLowerCase()}
                      </Badge>
                      <Text size="xs" c="dimmed">
                        {fmtRelative(n.createdAt)}
                      </Text>
                    </Group>
                    <Text size="sm" fw={n.read ? 400 : 600} lineClamp={1}>
                      {n.title}
                    </Text>
                    <Text size="xs" c="dimmed" lineClamp={2}>
                      {n.message}
                    </Text>
                  </Box>
                </Group>
              </UnstyledButton>
            ))
          )}
        </ScrollArea.Autosize>
        <Divider />
        <Button
          variant="subtle"
          fullWidth
          radius={0}
          onClick={() => {
            setOpened(false);
            navigate('/notifications');
          }}
        >
          View all notifications
        </Button>
      </Popover.Dropdown>
    </Popover>
  );
}

export function AppLayout() {
  const { me, logout } = useAuth();
  const { connected } = useStream();
  const [opened, { toggle, close }] = useDisclosure();
  const navigate = useNavigate();
  const location = useLocation();

  useEffect(() => close(), [location.pathname, close]);

  // desktop: the sidebar can shrink to icons only (remembered on this computer, shortcut Ctrl/⌘ + B)
  const [collapsed, setCollapsed] = useLocalStorage({ key: 'pointage.sidebar.collapsed', defaultValue: false });
  const desktop = useMediaQuery('(min-width: 48em)') ?? true;
  const mini = collapsed && desktop;
  const toggleSidebar = () => setCollapsed((c) => !c);
  useHotkeys([['mod+B', toggleSidebar]]);

  if (!me) return null;
  const staff = STAFF_ITEMS.filter((i) => !i.area || can(me, i.area));
  const admin = ADMIN_ITEMS.filter((i) => !i.area || can(me, i.area));
  // HR roles see the audit log in their HR section; settings for HR manager only (read).
  const section = (title: string, items: Item[]) =>
    items.length > 0 && (
      <Box mb="sm">
        {mini ? (
          <Divider my={6} mx={6} />
        ) : (
          <Text size="xs" fw={700} c="dimmed" tt="uppercase" px="sm" mb={4} lts={0.5}>
            {title}
          </Text>
        )}
        {items.map((i) => {
          const link = (
            <NavLink
              key={i.to}
              component={RouterLink}
              to={i.to}
              label={mini ? undefined : i.label}
              aria-label={i.label}
              leftSection={<i.icon size={mini ? 20 : 18} stroke={1.7} />}
              active={location.pathname === i.to || location.pathname.startsWith(i.to + '/')}
              variant="light"
              className={mini ? 'side-link side-link-mini' : 'side-link'}
            />
          );
          return mini ? (
            <Tooltip key={i.to} label={i.label} position="right" withArrow offset={12}>
              {link}
            </Tooltip>
          ) : (
            link
          );
        })}
      </Box>
    );

  const signOut = async () => {
    await logout();
    navigate('/login', { replace: true });
  };

  return (
    <AppShell
      header={{ height: 60 }}
      navbar={{ width: { base: 250, sm: collapsed ? 72 : 250 }, breakpoint: 'sm', collapsed: { mobile: !opened } }}
      transitionDuration={180}
      padding="lg"
    >
      <AppShell.Header>
        <Group h="100%" px="md" justify="space-between" wrap="nowrap">
          <Group gap="sm" wrap="nowrap">
            <Burger opened={opened} onClick={toggle} hiddenFrom="sm" size="sm" aria-label="Toggle navigation" />
            <Tooltip label={`${collapsed ? 'Expand' : 'Collapse'} sidebar (Ctrl/⌘ + B)`}>
              <ActionIcon variant="subtle" color="gray" size="lg" onClick={toggleSidebar} visibleFrom="sm" aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}>
                {collapsed ? <IconLayoutSidebarLeftExpand size={22} stroke={1.6} /> : <IconLayoutSidebarLeftCollapse size={22} stroke={1.6} />}
              </ActionIcon>
            </Tooltip>
            <UnstyledButton component={RouterLink} to="/" aria-label="Home">
              <Box hiddenFrom="xs">
                <Logo size={34} compact />
              </Box>
              <Box visibleFrom="xs">
                <Logo size={36} />
              </Box>
            </UnstyledButton>
          </Group>
          <Group gap="xs" wrap="nowrap">
            <Tooltip label={connected ? 'Live updates connected' : 'Live updates reconnecting…'}>
              <Badge
                variant="dot"
                color={connected ? 'teal' : 'gray'}
                visibleFrom="sm"
                aria-label={connected ? 'Live' : 'Offline'}
              >
                {connected ? 'Live' : 'Offline'}
              </Badge>
            </Tooltip>
            <Bell />
            <Menu position="bottom-end" width={230} shadow="md">
              <Menu.Target>
                <UnstyledButton aria-label="User menu" className="user-btn">
                  <Group gap="xs" wrap="nowrap">
                    <Avatar color="blue" radius="xl" size={34}>
                      {initials(me.fullName)}
                    </Avatar>
                    <Box visibleFrom="md">
                      <Text size="sm" fw={600} lh={1.15}>
                        {me.fullName}
                      </Text>
                      <Text size="xs" c="dimmed" lh={1.15}>
                        {ROLE_LABELS[me.role]}
                      </Text>
                    </Box>
                  </Group>
                </UnstyledButton>
              </Menu.Target>
              <Menu.Dropdown>
                <Menu.Label>
                  {me.username}
                  {me.employeeId ? ` · ${me.employeeId}` : ''}
                </Menu.Label>
                {me.employeeId && (
                  <Menu.Item leftSection={<IconUserCircle size={16} />} onClick={() => navigate('/me')}>
                    My dashboard
                  </Menu.Item>
                )}
                <Menu.Item leftSection={<IconKey size={16} />} onClick={() => navigate('/change-password')}>
                  Change password
                </Menu.Item>
                <Menu.Divider />
                <Menu.Item color="red" leftSection={<IconLogout size={16} />} onClick={signOut}>
                  Sign out
                </Menu.Item>
              </Menu.Dropdown>
            </Menu>
          </Group>
        </Group>
      </AppShell.Header>

      <AppShell.Navbar p={mini ? 10 : 'sm'}>
        <AppShell.Section grow component={ScrollArea}>
          <Stack gap={0}>
            {me.employeeId && section('Me', MY_ITEMS)}
            {section(me.role === 'IT_ADMIN' ? 'Monitoring' : 'Workspace', staff)}
            {section('Administration', admin)}
            {section('General', [{ to: '/notifications', label: 'Notifications', icon: IconBell }])}
          </Stack>
        </AppShell.Section>
        <AppShell.Section>
          <Divider mb="xs" />
          {mini ? (
            <Tooltip label="Expand sidebar (Ctrl/⌘ + B)" position="right" withArrow offset={12}>
              <ActionIcon variant="subtle" color="gray" size="lg" mx="auto" display="flex" onClick={toggleSidebar} aria-label="Expand sidebar">
                <IconLayoutSidebarLeftExpand size={20} stroke={1.6} />
              </ActionIcon>
            </Tooltip>
          ) : (
            <Group gap="xs" px="xs" wrap="nowrap" justify="space-between">
              <Group gap="xs" wrap="nowrap">
                <IconChartBar size={16} color="var(--mantine-color-dimmed)" />
                <Text size="xs" c="dimmed">
                  Signed in as {ROLE_LABELS[me.role]}
                </Text>
              </Group>
              <Tooltip label="Collapse sidebar (Ctrl/⌘ + B)">
                <ActionIcon variant="subtle" color="gray" size="sm" onClick={toggleSidebar} visibleFrom="sm" aria-label="Collapse sidebar">
                  <IconLayoutSidebarLeftCollapse size={16} stroke={1.6} />
                </ActionIcon>
              </Tooltip>
            </Group>
          )}
        </AppShell.Section>
      </AppShell.Navbar>

      <AppShell.Main bg="var(--app-bg)">
        <Box maw={1400} mx="auto">
          <Outlet />
        </Box>
      </AppShell.Main>
    </AppShell>
  );
}
