# Pointage — Employee Attendance (frontend)

React 19 + Vite 8 + TypeScript + Mantine 9 single-page app for the attendance system.
It talks to the Spring Boot backend (`../backend`) through `/api` only (same origin, session cookie + CSRF cookie).

## Run in development

```bash
# backend must be running on http://localhost:8080
cd attendance-system/frontend
npm install
npm run dev            # http://localhost:5173 (proxies /api, including the SSE stream, to :8080)
```

## Build for production

```bash
npm run build          # type-checks, then writes the bundle to ../backend/src/main/resources/static
```

The backend then serves the app itself (`SpaController` forwards client routes to `index.html`), so after a
backend rebuild everything runs from one jar on port 8080. No CDN, inline script or external font is used
(compatible with the strict CSP `script-src 'self'`).

## Structure

| Path | Content |
| --- | --- |
| `src/api/client.ts` | axios instance (`withCredentials`, XSRF-TOKEN → X-XSRF-TOKEN), error helpers, file download |
| `src/api/types.ts` | TypeScript types of the backend JSON |
| `src/auth/` | `AuthContext` (login/logout/me, CSRF refresh), role rules (`roles.ts`), route guards |
| `src/hooks/useStream.tsx` | one `EventSource('/api/stream')`: live notifications (bell, toasts) and `activity` events (dashboards) |
| `src/hooks/useFetch.ts` | small GET hook |
| `src/components/` | layout (sidebar by role, header, bell, user menu), tables, badges, record drawer, forms |
| `src/pages/` | one file per route |

## Routes

| Route | Roles |
| --- | --- |
| `/login`, `/change-password` | everyone |
| `/me`, `/my/attendance`, `/my/requests` (`?new=1`) | any account linked to an employee |
| `/dashboard` (`?date=`) | DEPT_MANAGER, HR_ASSISTANT, HR_MANAGER, MANAGEMENT |
| `/attendance` (`?status= &employeeId= &departmentId= &from= &to=`) | same |
| `/employees`, `/employees/:id`, `/departments` | same (edit: HR_MANAGER) |
| `/schedules` | HR_ASSISTANT, HR_MANAGER, MANAGEMENT (edit: HR_MANAGER) |
| `/corrections` | HR_ASSISTANT, HR_MANAGER (decide), DEPT_MANAGER (read only) |
| `/reports` | DEPT_MANAGER, HR_*, MANAGEMENT (Excel / PDF export) |
| `/notifications` | everyone |
| `/users`, `/workstations`, `/import` | IT_ADMIN |
| `/audit` | IT_ADMIN, HR_* (integrity check: IT_ADMIN, HR_MANAGER) |
| `/settings` | IT_ADMIN (edit), HR_MANAGER (read) |

Landing page after sign-in: EMPLOYEE → `/me`, IT_ADMIN → `/users`, other roles → `/dashboard`.
Unknown routes show a 404 page, forbidden ones a 403 page (the backend enforces the same rules).

Screenshots of every page are in `../docs/screenshots/`.
