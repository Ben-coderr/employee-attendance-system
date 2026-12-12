import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { Center, Loader } from '@mantine/core';
import { useAuth } from './AuthContext';
import { can, type Area } from './roles';
import ForbiddenPage from '../pages/ForbiddenPage';

export function FullPageLoader() {
  return (
    <Center h="100vh">
      <Loader />
    </Center>
  );
}

export function RequireAuth({ children }: { children: ReactNode }) {
  const { me, loading } = useAuth();
  const location = useLocation();
  if (loading) return <FullPageLoader />;
  if (!me) return <Navigate to={`/login?next=${encodeURIComponent(location.pathname + location.search)}`} replace />;
  if (me.mustChangePassword && location.pathname !== '/change-password') return <Navigate to="/change-password" replace />;
  return <>{children}</>;
}

export function RequireArea({ area, children }: { area: Area; children: ReactNode }) {
  const { me } = useAuth();
  if (!can(me, area)) return <ForbiddenPage />;
  return <>{children}</>;
}

export function RequireEmployee({ children }: { children: ReactNode }) {
  const { me } = useAuth();
  if (!me?.employeeId) return <ForbiddenPage message="This page is only available to accounts linked to an employee record." />;
  return <>{children}</>;
}
