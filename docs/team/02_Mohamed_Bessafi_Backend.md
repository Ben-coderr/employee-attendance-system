# Mohamed Bessafi - Backend (security, attendance rules, corrections)

## Mission
Own the Spring Boot application tier: authentication and permissions, the check-in/out rules, the correction
workflow and the REST API. Fix the problems found during the pilot (T08).

## You own (`backend/src/main/java/dz/pointage/`)
- `config/SecurityConfig.java`, `security/*` (AuthService, AccountStatusFilter, CryptoService, Role, ApiRememberMeServices)
- `attendance/*` (AttendanceService, AttendanceCalculator, WorkstationService, DayCloseService, controllers)
- `correction/*` (CorrectionService, CorrectionController)
- `common/*` (errors, pagination), `AttendanceApplication.java`, `backend/pom.xml`

## Understand well
- The request path: browser → Spring Security (session, CSRF) → `AccountStatusFilter` → controller → service →
  `JdbcTemplate` → MySQL. Why the role is checked on the server even if the UI hides the button.
- `AttendanceCalculator`: lateness to the minute, grace period, overnight shift, status precedence.
- `AttendanceService.checkIn`: workstation check, shift for "now", working day, `SELECT ... FOR UPDATE`, audit, events.
- `WorkstationService.verifyForCheckIn`: token cookie, SHA-256, network CIDR check, assigned PC.
- `CorrectionService.decide`: optimistic locking with `version`, self-approval forbidden, `@correction_allowed`
  and the history row.
- Passwords: BCrypt, policy, lockout after 5 failures; personal data with AES-256-GCM.

## Tasks
| Id | Task | Dates |
|---|---|---|
| T02 | Walk through the classes above with the debugger; run `AttendanceIT`, `AuthIT`, `CorrectionIT`, `PermissionIT` | 14-16 Dec |
| T02 | Make one small change yourself (e.g. a new error message) and add a test for it | 16 Dec |
| T07 | Support the pilot: watch the log, note every error message users see | 21-24 Dec |
| T08 | Fix the pilot problems, keep `mvn test` green | 24-28 Dec |

## Demo you present
Check-in refused from an unregistered PC, accepted from a registered one, late arrival computed; employee correction
request approved by HR, history visible; second reviewer refused (409).

## Definition of done
- [ ] Can explain each class listed above without notes
- [ ] Made one change + one test yourself
- [ ] Knows every error code of check-in/out and corrections and when it appears
- [ ] Pilot fixes merged, tests green
