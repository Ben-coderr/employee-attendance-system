import type { Me, Role } from '../api/types';

export const ROLE_LABELS: Record<Role, string> = {
  EMPLOYEE: 'Employee',
  DEPT_MANAGER: 'Department Manager',
  HR_ASSISTANT: 'HR Assistant',
  HR_MANAGER: 'HR Manager',
  MANAGEMENT: 'Management',
  IT_ADMIN: 'IT Administrator',
};

export const ALL_ROLES = Object.keys(ROLE_LABELS) as Role[];

/** Who can open each staff area (mirrors the backend's @PreAuthorize rules). */
export const ACCESS = {
  dashboard: ['DEPT_MANAGER', 'HR_ASSISTANT', 'HR_MANAGER', 'MANAGEMENT'],
  attendance: ['DEPT_MANAGER', 'HR_ASSISTANT', 'HR_MANAGER', 'MANAGEMENT'],
  employees: ['DEPT_MANAGER', 'HR_ASSISTANT', 'HR_MANAGER', 'MANAGEMENT'],
  departments: ['DEPT_MANAGER', 'HR_ASSISTANT', 'HR_MANAGER', 'MANAGEMENT'],
  schedules: ['HR_ASSISTANT', 'HR_MANAGER', 'MANAGEMENT'],
  corrections: ['DEPT_MANAGER', 'HR_ASSISTANT', 'HR_MANAGER'],
  leave: ['DEPT_MANAGER', 'HR_ASSISTANT', 'HR_MANAGER', 'MANAGEMENT'],
  reports: ['DEPT_MANAGER', 'HR_ASSISTANT', 'HR_MANAGER', 'MANAGEMENT'],
  audit: ['HR_ASSISTANT', 'HR_MANAGER', 'IT_ADMIN'],
  settings: ['HR_MANAGER', 'IT_ADMIN'],
  users: ['IT_ADMIN'],
  workstations: ['IT_ADMIN'],
  import: ['IT_ADMIN'],
} satisfies Record<string, Role[]>;

export type Area = keyof typeof ACCESS;

export const can = (me: Me | null, area: Area) => !!me && (ACCESS[area] as Role[]).includes(me.role);

export const isHr = (me: Me | null) => !!me && (me.role === 'HR_ASSISTANT' || me.role === 'HR_MANAGER');
export const isHrManager = (me: Me | null) => me?.role === 'HR_MANAGER';
export const isItAdmin = (me: Me | null) => me?.role === 'IT_ADMIN';

export function landingFor(me: Me): string {
  if (me.mustChangePassword) return '/change-password';
  switch (me.role) {
    case 'EMPLOYEE':
      return '/me';
    case 'IT_ADMIN':
      return '/users';
    default:
      return '/dashboard';
  }
}
