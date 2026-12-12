import { lazy, Suspense, type ReactNode } from 'react';
import { Navigate, Route, Routes } from 'react-router-dom';
import { AppLayout } from './components/AppLayout';
import { FullPageLoader, RequireArea, RequireAuth, RequireEmployee } from './auth/Guards';
import { useAuth } from './auth/AuthContext';
import { landingFor } from './auth/roles';
import LoginPage from './pages/LoginPage';
import ChangePasswordPage from './pages/ChangePasswordPage';
import NotFoundPage from './pages/NotFoundPage';
import ForbiddenPage from './pages/ForbiddenPage';
import type { Area } from './auth/roles';

const MyDashboardPage = lazy(() => import('./pages/MyDashboardPage'));
const MyAttendancePage = lazy(() => import('./pages/MyAttendancePage'));
const MyRequestsPage = lazy(() => import('./pages/MyRequestsPage'));
const DashboardPage = lazy(() => import('./pages/DashboardPage'));
const AttendancePage = lazy(() => import('./pages/AttendancePage'));
const EmployeesPage = lazy(() => import('./pages/EmployeesPage'));
const EmployeeDetailPage = lazy(() => import('./pages/EmployeeDetailPage'));
const DepartmentsPage = lazy(() => import('./pages/DepartmentsPage'));
const SchedulesPage = lazy(() => import('./pages/SchedulesPage'));
const CorrectionsPage = lazy(() => import('./pages/CorrectionsPage'));
const LeavePage = lazy(() => import('./pages/LeavePage'));
const MyLeavePage = lazy(() => import('./pages/MyLeavePage'));
const ReportsPage = lazy(() => import('./pages/ReportsPage'));
const NotificationsPage = lazy(() => import('./pages/NotificationsPage'));
const UsersPage = lazy(() => import('./pages/UsersPage'));
const WorkstationsPage = lazy(() => import('./pages/WorkstationsPage'));
const ImportPage = lazy(() => import('./pages/ImportPage'));
const AuditPage = lazy(() => import('./pages/AuditPage'));
const SettingsPage = lazy(() => import('./pages/SettingsPage'));

function Home() {
  const { me, loading } = useAuth();
  if (loading) return <FullPageLoader />;
  return <Navigate to={me ? landingFor(me) : '/login'} replace />;
}

const area = (a: Area, el: ReactNode) => <RequireArea area={a}>{el}</RequireArea>;
const emp = (el: ReactNode) => <RequireEmployee>{el}</RequireEmployee>;

export default function App() {
  return (
    <Suspense fallback={<FullPageLoader />}>
      <Routes>
        <Route path="/" element={<Home />} />
        <Route path="/login" element={<LoginPage />} />
        <Route
          path="/change-password"
          element={
            <RequireAuth>
              <ChangePasswordPage />
            </RequireAuth>
          }
        />
        <Route
          element={
            <RequireAuth>
              <AppLayout />
            </RequireAuth>
          }
        >
          <Route path="/me" element={emp(<MyDashboardPage />)} />
          <Route path="/my/attendance" element={emp(<MyAttendancePage />)} />
          <Route path="/my/requests" element={emp(<MyRequestsPage />)} />
          <Route path="/my/leave" element={emp(<MyLeavePage />)} />
          <Route path="/dashboard" element={area('dashboard', <DashboardPage />)} />
          <Route path="/attendance" element={area('attendance', <AttendancePage />)} />
          <Route path="/employees" element={area('employees', <EmployeesPage />)} />
          <Route path="/employees/:id" element={area('employees', <EmployeeDetailPage />)} />
          <Route path="/departments" element={area('departments', <DepartmentsPage />)} />
          <Route path="/schedules" element={area('schedules', <SchedulesPage />)} />
          <Route path="/corrections" element={area('corrections', <CorrectionsPage />)} />
          <Route path="/leave" element={area('leave', <LeavePage />)} />
          <Route path="/reports" element={area('reports', <ReportsPage />)} />
          <Route path="/notifications" element={<NotificationsPage />} />
          <Route path="/users" element={area('users', <UsersPage />)} />
          <Route path="/workstations" element={area('workstations', <WorkstationsPage />)} />
          <Route path="/import" element={area('import', <ImportPage />)} />
          <Route path="/audit" element={area('audit', <AuditPage />)} />
          <Route path="/settings" element={area('settings', <SettingsPage />)} />
          <Route path="/403" element={<ForbiddenPage />} />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Routes>
    </Suspense>
  );
}
