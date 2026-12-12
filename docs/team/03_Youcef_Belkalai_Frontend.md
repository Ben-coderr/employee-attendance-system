# Youcef Belkalai - Frontend (React), user manual, training

## Mission
Own the user interface: every page for the 6 roles, its look and its usability; keep the user manual and its
screenshots up to date and train the pilot users (T09).

## You own
- `frontend/` (React + TypeScript + Vite + Mantine): pages, API client, layout, notifications bell
- `docs/16-user-manual.md` and `docs/screenshots/`

## Understand well
- How the SPA talks to the backend: `axios` with cookies, the CSRF token (`XSRF-TOKEN` cookie → `X-XSRF-TOKEN` header),
  the 401/403 handling and the forced password change.
- How the menu depends on the role, and why the backend still checks every permission.
- Live updates: `EventSource('/api/stream')`, events `notification` and `activity`.
- The build: `npm run build` writes into `backend/src/main/resources/static`, so one JAR serves everything.
- The employee dashboard: why the check-in button can be disabled (workstation banner, shift window).

## Tasks
| Id | Task | Dates |
|---|---|---|
| T01 | Go through every page with each demo role; fix layout/text problems; finish missing pages | 14-15 Dec |
| T01 | Re-take the screenshots of the user manual | 15 Dec |
| T09 | Train the pilot department (30 min): sign in, check-in/out, correction request | 24-28 Dec |

## Demo you present
Tour of the application: employee (check-in, history, request) → department manager (team dashboard) → HR
(corrections, reports, export) → management (company dashboard).

## Definition of done
- [ ] Every page opens without console error for each role
- [ ] Screens are readable on a laptop and a phone
- [ ] User manual matches the screens
- [ ] Can explain the CSRF token and the role-based menu
