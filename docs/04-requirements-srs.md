# 4. Software Requirements Specification (TD1, ISO/IEC/IEEE 29148 style)

## 4.1 Purpose and users

The system records employee attendance on the company network and turns it into reliable information for HR,
managers and management. Users and their rights:

| Role (code) | Who (from the dataset job titles) | Main rights |
|---|---|---|
| Employee (`EMPLOYEE`) | All other job titles | Check in/out, own history, own correction requests, notifications |
| Department manager (`DEPT_MANAGER`) | One per department (D02-D12), set by HR | Dashboard, attendance and reports of **own department only**, read correction requests |
| HR assistant (`HR_ASSISTANT`) | HR Assistant, HR Officer | Company-wide attendance, review requests, correct records, audit log |
| HR manager (`HR_MANAGER`) | HR Manager | Same + employees, departments, schedules, personal data, read settings |
| IT administrator (`IT_ADMIN`) | System Administrator + `admin` | Accounts, workstations, Excel import, settings, audit log and chain check |
| Management (`MANAGEMENT`) | `management` account | Company dashboards, reports and exports (read only) |

Every user with an employee profile (including managers and HR) also has the employee functions.

## 4.2 Functional requirements

Priority: **M** = must, **S** = should, **C** = could. Test ids refer to the [test report](testing/test-report.md).

### Authentication and accounts

| Id | Requirement | Pri. | Acceptance criteria | Stakeholder | Test |
|---|---|---|---|---|---|
| FR-01 | Users sign in with username (or e-mail) and password | M | Valid credentials open a session; invalid ones give the same generic message | All | AUTH-01, AUTH-02 |
| FR-02 | Account locked after 5 failed attempts for 15 min | M | 6th attempt refused with `ACCOUNT_LOCKED` even with the right password; IT can unlock | E | AUTH-04 |
| FR-03 | Deactivated users cannot sign in and lose open sessions | M | Login refused; next API call returns 401 | E | AUTH-03, AUTH-08 |
| FR-04 | Password policy and change; forced change after reset | M | ≥ 10 characters, letters + digits, not the username; API blocked until changed | E | AUTH-07, AUTH-09, UT-11 |
| FR-05 | "Remember me" for 14 days on a trusted computer | C | Persistent token stored hashed in `persistent_logins` | A | manual |
| FR-06 | IT creates, edits, (de)activates, unlocks accounts and resets passwords | M | Only `IT_ADMIN`; temporary password shown once | E | PERM-04, AUTH-04 |
| FR-07 | Sign-out ends the session | M | Session invalidated, cookie removed, audit `LOGOUT` | All | manual |

### Attendance capture

| Id | Requirement | Pri. | Acceptance criteria | Stakeholder | Test |
|---|---|---|---|---|---|
| FR-10 | Employee checks in with one click; the **server** time is recorded | M | Record created with arrival = server time, status `IN_PROGRESS` | A | ATT-01 |
| FR-11 | Lateness computed against the employee's own schedule, to the minute | M | 08:47 on a 08:30 shift = 17 min; 08:20 is late for 06:00, on time for 08:30 | C | ATT-02, ATT-07, UT-01..04 |
| FR-12 | Check-out records departure, early departure and worked time | M | 15:40 on a 08:00-16:00 shift = 20 min early, 460 min worked | A, C | ATT-05 |
| FR-13 | Duplicate check-in / check-out and check-out without check-in refused | M | `ALREADY_CHECKED_IN`, `ALREADY_CHECKED_OUT`, `NOT_CHECKED_IN`; one record per day | C | ATT-03..05 |
| FR-14 | Check-in only in the allowed window, on working days | M | Too early (> 120 min before start), after the shift, weekend refused | C | ATT-06 |
| FR-15 | Overnight shifts supported | S | 22:00-06:00: check-out at 05:30 closes the record of the previous day | C | ATT-08, UT-05 |
| FR-16 | Check-in only from a registered, active company workstation on the company network | M | `WORKSTATION_REQUIRED / NOT_ASSIGNED / INACTIVE`, `NETWORK_NOT_ALLOWED`; refusal audited, HR alerted | C, E | WS-01..04 |
| FR-17 | IT registers workstations and binds a browser to them | M | Token in HttpOnly cookie, only its SHA-256 stored | E | WS-01..03 |
| FR-18 | Day closing: absence and missing check-out recorded after shift end + 120 min | M | Not before; no invented times; inactive employees never absent; not on the go-live day | C | ATT-10 |
| FR-19 | Repeated lateness alert at 3 late days in a month (configurable) | S | HR and the department manager notified | B, C | ATT-09 |

### Corrections

| Id | Requirement | Pri. | Acceptance criteria | Stakeholder | Test |
|---|---|---|---|---|---|
| FR-20 | Employee submits a correction request with a reason (≥ 10 characters) | M | Within 60 days, not in the future, one pending request per day | A | COR-02 |
| FR-21 | HR approves (optionally adjusting the times) or rejects with a comment | M | Approval updates the record; rejection needs a comment and changes nothing | C | COR-01, COR-04 |
| FR-22 | Two reviewers cannot process the same request | M | Second decision on the old version: `409 ALREADY_PROCESSED` | C | COR-03 |
| FR-23 | Nobody approves or corrects their own attendance | M | `SELF_APPROVAL_FORBIDDEN`, `SELF_CORRECTION_FORBIDDEN` | D | COR-05 |
| FR-24 | HR corrects a record directly with a mandatory reason; history kept (old/new, who, when, why) | M | Invalid departure and stale version refused; history row added | C, D | COR-06 |
| FR-25 | Employee cancels own pending request | S | Only own requests | A | COR-07 |

### Leave (planned absences)

This block comes from the TD1 SRS template, whose example F1 is *"The system must allow an employee to submit a
leave request using a form"* (remark: *"Must be accessible from mobile devices"*).

| Id | Requirement | Pri. | Acceptance criteria | Stakeholder | Test |
|---|---|---|---|---|---|
| FR-48 | Employee submits a leave request with a form: type (annual, sick, training, unpaid, other), first and last day, reason | M | First day today or later, period ≤ 60 days and ≤ 1 year ahead, at least one working day, reason required for unpaid/other, no overlap with own pending/approved leave | A | LEAVE-01 |
| FR-49 | HR approves or rejects a leave request; the employee and (on approval) their department manager are notified | M | Rejection needs a comment; second decision on the old version `409`; no self-approval; decision audited | C, D | LEAVE-01 |
| FR-50 | An approved leave day is not recorded as an absence; dashboards show "on leave" separately | M | Day close creates no ABSENT record; KPI `onLeave`; attendance rate not reduced | A, C, F | LEAVE-02 |
| FR-51 | Leave visibility follows the roles: own leave for an employee, own department for a manager (read only), all for HR and management | M | Out-of-scope request `403 OUT_OF_SCOPE`; managers cannot decide | B, F | LEAVE-03 |
| FR-52 | Employee cancels a pending request or an approved leave that has not started | S | Started or processed leave cannot be cancelled | A | manual |

### Information, reports and notifications

| Id | Requirement | Pri. | Acceptance criteria | Stakeholder | Test |
|---|---|---|---|---|---|
| FR-30 | Employee dashboard: today's shift, check-in state, month statistics, recent days | M | Matches the database | A | manual |
| FR-31 | HR/management/manager dashboard for any date: present, late, absent, missing check-outs, rates, trend | M | KPIs equal the database counts | B, C, D | REP-02 |
| FR-32 | Attendance list with filters (period, department, employee, status) | M | Scope enforced by role | B, C | PERM-01, PERM-02 |
| FR-33 | Reports: summary, by department, by employee, by weekday, trend, repeated lateness | M | Totals = 5 214 records on the dataset period | C, D | REP-01, REP-04 |
| FR-34 | Export monthly, daily and lateness reports to Excel and PDF | M | Valid `.xlsx` and `.pdf`, export audited | C, D | REP-03 |
| FR-35 | Notifications in the application (bell, list, mark read) and live updates (SSE) | M | Events reach the right roles after commit | A, B, C | ATT-02, COR-01 |
| FR-36 | TCP server on port 5000: authenticated lookup and statistics (TP6) | M | Same accounts and scope rules as the web | C | TCP-01..05 |
| FR-37 | HR TCP client receives events in real time through the Observer pattern (TP7) | M | Check-in seen by the subscribed client | C | TCP-06, OBS-02 |

### Administration and data

| Id | Requirement | Pri. | Acceptance criteria | Stakeholder | Test |
|---|---|---|---|---|---|
| FR-40 | HR manager manages employees (add, edit, deactivate) | M | Deactivation also disables the account | C | AUTH-03 |
| FR-41 | HR manager manages departments, managers and schedules (assign employees) | M | Setting a manager gives the `DEPT_MANAGER` role | C | ATT-08 |
| FR-42 | IT imports the Excel workbook with validation | M | 12 / 4 / 240 / 5 214 imported, blanks kept empty, issues listed | E | IMP-01, IMP-02, IMP-06 |
| FR-43 | The same file cannot be imported twice by mistake | M | `409 DUPLICATE_IMPORT`; forced re-import changes nothing | E | IMP-03 |
| FR-44 | Invalid rows/files are reported, never half-imported | M | FK error reported and row skipped; bad structure rejected | E | IMP-04, IMP-05 |
| FR-45 | Settings (networks, windows, thresholds, working days) editable by IT | S | HR manager reads only; system keys read-only | E | PERM-08 |
| FR-46 | Audit log of logins, check-ins, refusals, corrections, imports, exports, admin actions | M | Append-only, hash chain verifiable | D, E | DB-06 |
| FR-47 | Employee IDs follow the company encoding `E` + 4 digits, generated automatically, never reused (§9.8) | M | New employee gets the next code; malformed ID refused | D | ENC-01 |

## 4.3 Non-functional requirements

| Id | Category | Requirement | Measure / verification |
|---|---|---|---|
| NFR-01 | Security | Passwords and attendance codes stored only as BCrypt hashes | DB-08 (no non-BCrypt value; plain text refused by CHECK) |
| NFR-02 | Security | Personal data (phone, commute, transport) encrypted with AES-256-GCM, decrypted for the HR manager only | UT-09, UT-10, PERM-07 |
| NFR-03 | Security | Session cookie HttpOnly, CSRF token on every state-changing request, CSP headers, session id changed at login | AUTH-06 |
| NFR-04 | Security | Role checks on the server for every endpoint (the UI is not trusted) | PERM-01..08 |
| NFR-05 | Integrity | Records never deleted; times changed only by audited correction; audit log append-only with SHA-256 chain | DB-05, DB-06 |
| NFR-06 | Integrity | Every write that spans several tables is one transaction; failure leaves nothing | DB-07, IMP-05 |
| NFR-07 | Integrity | Concurrent edits detected (optimistic locking) | COR-03, COR-06 |
| NFR-08 | Performance | Dashboard/report requests < 2 s on the full dataset; check-in < 1 s | 82 tests incl. reports run in < 15 s; load test planned (T04) |
| NFR-09 | Capacity | 237 employees checking in within 30 min; TCP server max 50 clients | load test planned (T04) |
| NFR-10 | Usability | French/English-readable UI, clear error messages from the server, responsive layout | user manual, pilot |
| NFR-15 | Compatibility | Usable from a phone on the company network (responsive pages, installable on the home screen as a web app); check-in itself stays limited to registered company PCs | MAN-14, MAN-15 |
| NFR-11 | Availability | Runs on the company server during working hours; daily database backup | installation guide |
| NFR-12 | Maintainability | Layered code (controller / service / repository), schema versioned with Flyway, automated tests | code, `mvn test` |
| NFR-13 | Portability | Windows or Linux server, Java 17+, MySQL 8; browsers Chrome, Edge, Firefox | installation guide |
| NFR-14 | Privacy | No cloud, no external calls, data stays on the company network | architecture |

## 4.4 Constraints

Local hosting only; no additional hardware; free/open-source tools; operational before 1 January 2027;
6 roles as listed; the dataset is synthetic and its `worked_hours` is not used for payroll.

## 4.5 Lateness policy (business rules)

1. Lateness is measured against the **employee's own schedule** (DAY-0800, DAY-0830, SHIFT-0600, SHIFT-1400, or any
   schedule HR creates), to the minute, with the **server clock**.
2. **Grace period: 0 minutes by default**, like the dataset (arriving at 08:31 for 08:30 is 1 minute late). HR can set a
   grace per schedule; beyond the grace, **all** minutes count (08:36 with 5 min grace = 6 min late).
3. Status precedence: `ABSENT` (no arrival) > `MISSING_CHECKOUT` / `IN_PROGRESS` (no departure) > `LATE` > `PRESENT`.
   Lateness is kept in `late_minutes` even when the status is `MISSING_CHECKOUT` (the dataset hides 19 such days).
4. A day is closed (absence or missing check-out) only after the scheduled end + 120 minutes.
5. Unknown times stay empty (NULL); they are never replaced by 0 or invented.

## 4.6 Ambiguities found and resolutions

| Ambiguity / contradiction | Resolution |
|---|---|
| The course speaks of "TP 0-7" but there is no TP3 document | Traceability covers TD0, TD1, TP2, TP4, TP5, TP6, TP7 |
| Mobile phones (QR) vs "no additional hardware" | Main mode = registered office PCs; QR + phone kept as an optional future mode |
| `worked_hours` in the dataset vs payroll | Kept as `legacy_worked_hours` for reference; worked time is recomputed from times; not used for payroll |
| A "Missing departure" day can also be late | Two separate facts: status and `late_minutes` |
| Go-live day: nobody could check in that morning | No absence recorded for the go-live day |
| Grace period not defined | 0 minutes (matches the dataset), configurable per schedule |
| Port 5000 is used by AirPlay Receiver on recent macOS | Port configurable (`APP_SOCKET_PORT`); 5000 on the company server |
| Commute/transport correlate with lateness in the sample | Synthetic data: reported descriptively, never as a cause |
| Direct HR correction with only an arrival time | A correction sets both times: the form shows both current values, an empty field means "no time" |
