# Test report

Generated 2026-12-12 22:50 from the JUnit results of `mvn test` (backend). **82 automated tests, 82 passed, 0 failed.** Total test time 13.1 s.

The integration tests run the complete application (REST API, Spring Security with real login, sessions and CSRF, services, MySQL 8 test database created by the real Flyway migrations, the real `Attendance_Dataset.xlsx` imported at start-up, the TCP server on a random port) with a controllable server clock. The test database is emptied and rebuilt at each run; the production database is never used.

Regenerate: `cd backend && mvn test && cd .. && python3 docs/_build/test_report.py`.

## Summary by area

| Area | Tests | Passed | Failed |
|---|---:|---:|---:|
| Unit: lateness / attendance rules | 8 | 8 | 0 |
| Unit: security (AES-256-GCM, passwords, roles) | 5 | 5 | 0 |
| Authentication & sessions | 9 | 9 | 0 |
| Check-in / check-out & workstation rules | 14 | 14 | 0 |
| Role-based permissions | 8 | 8 | 0 |
| Correction workflow | 7 | 7 | 0 |
| Database rules (FK, unique, check, triggers, transactions) | 8 | 8 | 0 |
| Excel import | 6 | 6 | 0 |
| TCP socket server & Observer pattern | 7 | 7 | 0 |
| Dashboards, reports & exports | 4 | 4 | 0 |
| Employee ID encoding | 1 | 1 | 0 |
| Web application delivery (React build) | 2 | 2 | 0 |
| Leave requests | 3 | 3 | 0 |

## Test cases

Expected result = what the test asserts; actual result = outcome of the last run.

### Unit: lateness / attendance rules (`AttendanceCalculatorTest`)

| ID | Test case / expected result | Actual result | Status |
|---|---|---|---|
| UT-01 | on time: arrival at the exact start is not late | As expected | ✅ PASS |
| UT-02 | late: one minute after the start counts as 1 minute late | As expected | ✅ PASS |
| UT-03 | grace period: within grace is on time, beyond grace counts all minutes | As expected | ✅ PASS |
| UT-04 | schedules: each employee is compared with their own shift | As expected | ✅ PASS |
| UT-05 | overnight shift ends on the next day | As expected | ✅ PASS |
| UT-06 | early departure and worked time | As expected | ✅ PASS |
| UT-07 | status precedence: ABSENT > MISSING_CHECKOUT/IN_PROGRESS > LATE > PRESENT | As expected | ✅ PASS |
| UT-08 | a day is closed only after the scheduled end plus the closing delay | As expected | ✅ PASS |

### Unit: security (AES-256-GCM, passwords, roles) (`SecurityUnitTest`)

| ID | Test case / expected result | Actual result | Status |
|---|---|---|---|
| UT-09 | AES-256-GCM: encrypted personal data decrypts back, never stored in clear | As expected | ✅ PASS |
| UT-10 | AES-256-GCM: a modified ciphertext is rejected (GCM authentication tag) | As expected | ✅ PASS |
| UT-11 | password policy: 10+ characters, letters and digits, not the username | As expected | ✅ PASS |
| UT-12 | role mapping from the dataset job titles | As expected | ✅ PASS |
| UT-13 | tokens are hashed with SHA-256 | As expected | ✅ PASS |

### Authentication & sessions (`AuthIT`)

| ID | Test case / expected result | Actual result | Status |
|---|---|---|---|
| AUTH-01 | valid login returns the user, role and department | As expected | ✅ PASS |
| AUTH-02 | wrong password and unknown user give the same generic error | As expected | ✅ PASS |
| AUTH-03 | deactivated employee cannot sign in | As expected | ✅ PASS |
| AUTH-04 | account locked after 5 failed attempts, even with the right password | As expected | ✅ PASS |
| AUTH-05 | protected API without a session returns 401 | As expected | ✅ PASS |
| AUTH-06 | state-changing request without CSRF token is refused | As expected | ✅ PASS |
| AUTH-07 | password change: policy enforced, old password stops working | As expected | ✅ PASS |
| AUTH-08 | a deactivated account loses its open session immediately | As expected | ✅ PASS |
| AUTH-09 | forced password change blocks the API until the password is changed | As expected | ✅ PASS |

### Check-in / check-out & workstation rules (`AttendanceIT`)

| ID | Test case / expected result | Actual result | Status |
|---|---|---|---|
| ATT-01 | on-time check-in is recorded with the server time, not late | As expected | ✅ PASS |
| ATT-02 | late check-in: minutes after the employee's own start, department manager notified | As expected | ✅ PASS |
| ATT-03 | duplicate check-in is refused | As expected | ✅ PASS |
| ATT-04 | check-out without check-in is refused | As expected | ✅ PASS |
| ATT-05 | check-out: early departure and worked time computed, then a second check-out is refused | As expected | ✅ PASS |
| ATT-06 | check-in too early, after the shift and on a non-working day are refused | As expected | ✅ PASS |
| ATT-07 | different schedules: the same clock time is late for one shift and on time for another | As expected | ✅ PASS |
| ATT-08 | overnight schedule: check-in at night, check-out the next morning on the same record | As expected | ✅ PASS |
| ATT-09 | repeated lateness: HR and the manager are alerted at the threshold (3 in a month) | As expected | ✅ PASS |
| ATT-10 | day close: missing check-out and absence are recorded only after shift end + 120 min | As expected | ✅ PASS |
| WS-01 | check-in from a computer that is not a registered workstation is refused and audited | As expected | ✅ PASS |
| WS-02 | a workstation assigned to one employee cannot be used by another | As expected | ✅ PASS |
| WS-03 | a deactivated workstation is refused | As expected | ✅ PASS |
| WS-04 | requests from outside the company network are refused | As expected | ✅ PASS |

### Role-based permissions (`PermissionIT`)

| ID | Test case / expected result | Actual result | Status |
|---|---|---|---|
| PERM-01 | an employee sees only their own attendance | As expected | ✅ PASS |
| PERM-02 | a department manager sees only their department | As expected | ✅ PASS |
| PERM-03 | only HR can correct attendance (not the manager, management or the employee) | As expected | ✅ PASS |
| PERM-04 | only the IT administrator manages user accounts | As expected | ✅ PASS |
| PERM-05 | only the IT administrator imports Excel data | As expected | ✅ PASS |
| PERM-06 | employees cannot open company reports, audit or settings | As expected | ✅ PASS |
| PERM-07 | personal data (phone, commute) is decrypted for the HR manager only | As expected | ✅ PASS |
| PERM-08 | only the IT administrator changes system settings | As expected | ✅ PASS |

### Correction workflow (`CorrectionIT`)

| ID | Test case / expected result | Actual result | Status |
|---|---|---|---|
| COR-01 | approved request corrects the record, keeps the history and notifies the employee | As expected | ✅ PASS |
| COR-02 | validation: reason length, dates, one pending request per day | As expected | ✅ PASS |
| COR-03 | two reviewers: the second decision on the same version is refused (optimistic locking) | As expected | ✅ PASS |
| COR-04 | a rejection needs a comment and leaves the record unchanged | As expected | ✅ PASS |
| COR-05 | HR staff cannot approve their own request or correct their own attendance | As expected | ✅ PASS |
| COR-06 | direct HR correction: invalid departure refused, stale version refused, history kept | As expected | ✅ PASS |
| COR-07 | an employee can cancel their own pending request, not someone else's | As expected | ✅ PASS |

### Database rules (FK, unique, check, triggers, transactions) (`DatabaseIT`)

| ID | Test case / expected result | Actual result | Status |
|---|---|---|---|
| DB-01 | foreign key: a record for an unknown employee is refused (R5) | As expected | ✅ PASS |
| DB-02 | unique: one record per employee, day and shift (R7) | As expected | ✅ PASS |
| DB-03 | check: departure before arrival is refused (R6) | As expected | ✅ PASS |
| DB-04 | check: an absence cannot carry times, a status must be known | As expected | ✅ PASS |
| DB-05 | triggers: records cannot be deleted, times cannot change without an authorized correction | As expected | ✅ PASS |
| DB-06 | triggers: audit log and correction history are append-only; the hash chain verifies | As expected | ✅ PASS |
| DB-07 | transaction rollback: a failure in the middle leaves nothing behind | As expected | ✅ PASS |
| DB-08 | passwords and attendance codes are stored only as BCrypt hashes | As expected | ✅ PASS |

### Excel import (`ImportIT`)

| ID | Test case / expected result | Actual result | Status |
|---|---|---|---|
| IMP-01 | the import matches the workbook: 12 departments, 4 schedules, 240 employees, 5214 records | As expected | ✅ PASS |
| IMP-02 | missing values are kept empty, never replaced by 0 or invented times | As expected | ✅ PASS |
| IMP-03 | the same file cannot be imported twice; a forced re-import changes nothing | As expected | ✅ PASS |
| IMP-04 | foreign-key validation: an attendance row for an unknown employee is reported and not imported | As expected | ✅ PASS |
| IMP-05 | a workbook without the required sheets is rejected without changing data | As expected | ✅ PASS |
| IMP-06 | the import history and its issues are visible to the IT administrator | As expected | ✅ PASS |

### TCP socket server & Observer pattern (`CommunicationIT`)

| ID | Test case / expected result | Actual result | Status |
|---|---|---|---|
| OBS-02 | the Subject notifies every attached observer once, only after the transaction commits | As expected | ✅ PASS |
| TCP-01 | connection, greeting, PING and HELP | As expected | ✅ PASS |
| TCP-02 | authentication is required and uses the application accounts | As expected | ✅ PASS |
| TCP-03 | several requests on one connection return data from the database | As expected | ✅ PASS |
| TCP-04 | scope rules: an employee can only look up themselves | As expected | ✅ PASS |
| TCP-05 | QUIT and disconnection: the server closes cleanly and keeps serving others | As expected | ✅ PASS |
| TCP-06 / OBS-01 | an HR client subscribed over TCP receives a real check-in in real time | As expected | ✅ PASS |

### Dashboards, reports & exports (`ReportIT`)

| ID | Test case / expected result | Actual result | Status |
|---|---|---|---|
| REP-01 | the company overview covers all 5214 records of the dataset period | As expected | ✅ PASS |
| REP-02 | the dashboard KPIs for a dataset day match the database | As expected | ✅ PASS |
| REP-03 | monthly report exported to Excel and PDF (real files) | As expected | ✅ PASS |
| REP-04 | repeated lateness and per-employee statistics | As expected | ✅ PASS |

### Employee ID encoding (`OrganizationIT`)

| ID | Test case / expected result | Actual result | Status |
|---|---|---|---|
| ENC-01 | A new employee without an ID receives the next code E + 4 digits; a malformed ID is refused | As expected | ✅ PASS |

### Web application delivery (React build) (`WebIT`)

| ID | Test case / expected result | Actual result | Status |
|---|---|---|---|
| WEB-01 | Client-side routes (one or two levels) are forwarded to index.html | As expected | ✅ PASS |
| WEB-02 | Built JavaScript/CSS files are served as themselves, never as index.html | As expected | ✅ PASS |

### Leave requests (`LeaveIT`)

| ID | Test case / expected result | Actual result | Status |
|---|---|---|---|
| LEAVE-01 | an employee requests leave in advance; rules are enforced and HR approves with an audit trail | As expected | ✅ PASS |
| LEAVE-02 | the day close records no absence on an approved leave day; dashboards count it as leave | As expected | ✅ PASS |
| LEAVE-03 | scope: employees only see their own leave, a department manager only their department | As expected | ✅ PASS |

## Manual end-to-end checks (running server, real dataset)

Performed on 11 December 2026 against the packaged application (`attendance-system.jar`) and a local MySQL 8 server,
with the demo accounts, using `curl` and the two TCP client programs.

| ID | Check | Expected | Actual | Status |
|---|---|---|---|---|
| MAN-01 | First start on an empty database | Flyway creates the schema, the dataset is imported, accounts are created | 12 departments, 4 schedules, 240 employees, 5214 records; 0 errors, 4 warnings (undocumented columns); 239 accounts | ✅ PASS |
| MAN-02 | Employee check-in without a registered workstation | Refused, audited, HR alerted | `403 WORKSTATION_REQUIRED`, audit `CHECKIN_REJECTED`, HR notification | ✅ PASS |
| MAN-03 | IT registers the computer, employee checks in/out | Record created with server time, lateness and early departure computed | Check-in 452 min late (14:00 shift), check-out 33 min early | ✅ PASS |
| MAN-04 | Correction request → HR approval | Record corrected, history kept, employee notified; second reviewer refused | `APPROVED`, history old/new values, `409 ALREADY_PROCESSED` for the second reviewer | ✅ PASS |
| MAN-05 | Direct `UPDATE` of times / audit rows in MySQL | Refused by triggers | `CORRECTION_REQUIRED`, `AUDIT_APPEND_ONLY` | ✅ PASS |
| MAN-06 | Monthly report export | Valid Excel and PDF files | 30 KB `.xlsx` (OOXML), 10-page PDF | ✅ PASS |
| MAN-07 | Re-import of the same workbook | Refused unless forced; forced re-import changes nothing | `409 DUPLICATE_IMPORT`; forced: 0 new, 5213 unchanged | ✅ PASS |
| MAN-08 | `AttendanceSocketClient` (TP6) | Lookup by ID or name, statistics, errors | Correct results from the database, `NOT_FOUND` for E9999 | ✅ PASS |
| MAN-09 | `HRNotificationClient` (TP7) | Receives check-in, late arrival and correction events live | 3 notifications received within a second | ✅ PASS |
| MAN-10 | Web UI as employee (e0001) | Dashboard explains why check-in is blocked; correction request form; 403/404 pages; bell shows HR decision | As expected (screenshots 02-08, 46) | ✅ PASS |
| MAN-11 | Web UI as HR manager | Dashboard 14 Oct = present 230, late 48, absent 7, missing 3; Late filter = 48 rows; approval corrects the record with history; .xlsx export; audit verify intact; settings read-only | As expected (screenshots 09-27) | ✅ PASS |
| MAN-12 | Web UI as IT admin | Create user (temporary password shown once), forced password change at first login, workstations, import history and issues, edit a setting | As expected (screenshots 28-36) | ✅ PASS |
| MAN-13 | Web UI as department manager, HR assistant, management | Manager sees only their department, corrections read-only, audit 403; assistant settings 403; management reports | As expected (screenshots 37-45) | ✅ PASS |
| MAN-14 | Web UI on a phone (390 px) | Menu and dashboard usable | As expected (screenshots 47-48) | ✅ PASS |
| MAN-15 | Leave from the UI: employee fills the form (type, range picker, reason), HR lists and reviews it | Request saved as PENDING, HR sees it with a badge count and gets a notification | As expected (screenshots 49-52) | ✅ PASS |
| MAN-16 | Phone install files: `/manifest.json` and icons served, linked from the page | 200 with the right content types | As expected; install on a real phone **not tested** (needs HTTPS on Android) | ✅ PASS (partial) |

## Defects found by testing and fixed

| Defect | Found by | Fix |
|---|---|---|
| Audit trigger locked its own table (MySQL error 1442), first import failed | First start | Chain head kept in a separate one-row table `audit_chain_head` |
| Import crashed on absent rows (null worked time) | First start | Null check; import is transactional, so nothing had been written |
| Weak `APP_ADMIN_PASSWORD` stopped the whole server | First start | Rejected password is logged and the account is not created |
| Absences would be recorded for the go-live morning | Manual review | No absence on the go-live day |
| A deactivated user's open session could still call `/api/auth/me` | AUTH-08 | Account status checked on every API call except login/CSRF/logout |
| Company overview without a period returned 500 (SQL text block without a space) | PERM-06 / REP-04 | Fixed query; regression test added |
| Rates shown as `5081.0` instead of `5081` | Manual check | Whole numbers returned as integers |
| Unit test UT-10 failed about 1 run in 4: it changed a Base64 character that only held padding bits | Repeated test runs | Test now flips a real byte of the ciphertext (the encryption itself was correct) |
| The built UI did not load from the jar: `/assets/*.js` and `.css` were answered with index.html (wrong MIME type) | First use in a browser on port 8080 | Page-route rule no longer matches `/assets/...`; tests WEB-01/02 added |
| Employee IDs could be created in any form (e.g. `X12`), contrary to the documented encoding | Report review | Creation enforces `E` + 4 digits; import warns `ID_FORMAT`; test ENC-01 |
| Paged responses lacked `totalPages` | UI testing | Field serialized |
| "My day" showed a shift time on a weekend | UI testing | No shift returned on a day off without a record |
| About 1 page reload in 6 stalled up to 60 s (live-update connection kept open) | UI testing | Connection closed when the page unloads; 16 reloads without stall |
| Status badges cut, chart labels overlapping, mobile buttons cut, 2 console errors | UI testing | Layout fixes; no console error left |

## Not covered yet (honest status)

- Load/performance test with many simultaneous users (planned before go-live).
- Browser (UI) tests are manual; see the user manual screenshots.
- HTTPS and the production network rules are configured at deployment, not in the test environment.
