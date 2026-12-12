# 9. Database design (TP5)

MySQL 8 (InnoDB, utf8mb4). The schema is created by Flyway from
`backend/src/main/resources/db/migration/V1__schema.sql` (tables, constraints, triggers, view) and `V2__reference_data.sql`
(6 roles, default settings). Nobody creates tables by hand: the application migrates the database at start-up.

## 9.1 Entity-relationship diagram

![ERD](diagrams/erd.png)

## 9.2 Entities

| Table | Content | Key points |
|---|---|---|
| `roles` | The 6 roles | PK `role_code` |
| `departments` | 12 departments | `manager_employee_id` → employees (nullable) |
| `work_schedules` | Shifts | start/end time, planned hours, `grace_minutes`, generated `crosses_midnight` |
| `employees` | 240 employees | FK department and schedule; personal fields `*_enc` (AES-256-GCM); `attendance_code_hash` (BCrypt); `source` APP / EXCEL_IMPORT; `version` |
| `user_accounts` | Logins | BCrypt hash (CHECK on the format), role, one account per employee at most, lockout fields |
| `persistent_logins` | "Remember me" tokens | Spring Security standard table |
| `workstations` | Registered company computers | SHA-256 of the browser token, optional assigned employee, active flag |
| `attendance_records` | One row per employee, day and shift | NULL for unknown times; late/early/worked minutes; legacy columns from Excel; `is_corrected`; `version` |
| `correction_requests` | Employee requests | status PENDING / APPROVED / REJECTED / CANCELLED, reviewer, `version` |
| `leave_requests` | Planned leave (V3 migration) | type ANNUAL / SICK / TRAINING / UNPAID / OTHER, first and last day (CHECK end ≥ start), status PENDING / APPROVED / REJECTED / CANCELLED, reviewer, `version`; an approved day is never recorded ABSENT |
| `attendance_corrections` | History of every change | old and new values, reason, who (R8); append-only |
| `notifications` | Messages per user | type, severity, link, read flag |
| `audit_logs` | Every sensitive action | append-only; `prev_hash` / `row_hash` chain |
| `audit_chain_head` | Last hash of the chain | one row; its row lock orders concurrent audit inserts |
| `import_batches`, `import_issues` | Each Excel import and its findings | SHA-256 of the file (duplicate detection), counts, issues with sheet/row/field |
| `app_settings` | Configurable rules | networks, windows, thresholds, working days, go-live date |

Cardinalities: a department has 0..* employees; a schedule 0..* employees and 0..* records; an employee 0..* records
and 0..1 account; a record 0..* requests and 0..* corrections; a request 0..* corrections (normally 1); an employee 0..* leave requests; a user 0..*
notifications.

## 9.3 Business rules R1-R8 in the database

| Rule | Constraint |
|---|---|
| R1 unique employee ID | `employees` primary key |
| R2 one department per employee | `employees.department_id NOT NULL` + `fk_emp_department` |
| R3 one schedule per employee | `employees.schedule_id NOT NULL` + `fk_emp_schedule` |
| R4 many attendance rows per employee | `fk_rec_employee` (1 - 0..*) |
| R5 each record belongs to one employee | `attendance_records.employee_id NOT NULL` |
| R6 departure not before arrival | `chk_rec_departure_after_arrival` |
| R7 no duplicate check-in per employee/date/shift | `uq_rec_employee_day_shift (employee_id, work_date, schedule_id)` |
| R8 every correction records who made it | `attendance_corrections.corrected_by NOT NULL` + FK |

Other CHECK constraints: allowed status values; an absence has no times; a present/late record has an arrival;
`IN_PROGRESS`/`MISSING_CHECKOUT` have no departure; minutes ≥ 0; scheduled end after start; allowed sources;
BCrypt hash format for passwords; notification severities.

## 9.4 Triggers

| Trigger | Effect |
|---|---|
| `trg_audit_chain` | Before each audit insert: reads the last hash (locked), computes `row_hash = SHA-256(prev_hash, time, actor, action, entity, details)` |
| `trg_audit_no_update`, `trg_audit_no_delete` | `AUDIT_APPEND_ONLY`: the audit log cannot be changed |
| `trg_corr_no_update`, `trg_corr_no_delete` | `CORRECTION_HISTORY_APPEND_ONLY` |
| `trg_rec_no_delete` | `ATTENDANCE_NO_DELETE`: records are never deleted |
| `trg_rec_guard_update` | Times can change only if the session variable `@correction_allowed = 1` (set by `CorrectionService` inside the correction transaction); increments `version` |

So even a person with direct SQL access through the application account cannot silently edit a time or erase the
history, and `GET /api/audit/verify` detects any modified, deleted or inserted audit row (test DB-06).

## 9.5 View

`v_attendance` joins records with employees, departments and schedules and adds `late_flag`, `early_flag`,
`worked_hours` - used for ad-hoc SQL reports.

## 9.6 Transactions and concurrency

- Check-in: one transaction with `SELECT ... FOR UPDATE` on (employee, day) + the unique key, so two clicks cannot create two records.
- Correction: request update, record update, history insert and audit insert in one transaction; optimistic locking
  (`version`) refuses a decision taken on an outdated screen.
- Excel import: all tables written in one transaction; any error rolls everything back (`FAILED`, no data changed).
- Day closing: one small transaction per employee, so a problem with one employee does not block the others.

## 9.7 Sample SQL queries

```sql
-- Attendance, lateness and absence rates per department for October 2026
SELECT d.name,
       COUNT(*)                                             AS records,
       ROUND(100 * AVG(r.status <> 'ABSENT'), 1)            AS attendance_rate,
       ROUND(100 * AVG(COALESCE(r.late_minutes, 0) > 0), 1) AS late_rate,
       ROUND(100 * AVG(r.status = 'ABSENT'), 1)             AS absence_rate
FROM attendance_records r
JOIN employees e   ON e.employee_id = r.employee_id
JOIN departments d ON d.department_id = e.department_id
WHERE r.work_date BETWEEN '2026-10-01' AND '2026-10-31'
GROUP BY d.name ORDER BY late_rate DESC;

-- Employees late on at least 3 days in the period (repeated lateness)
SELECT r.employee_id, e.full_name, COUNT(*) AS late_days, SUM(r.late_minutes) AS total_minutes
FROM attendance_records r JOIN employees e ON e.employee_id = r.employee_id
WHERE r.late_minutes > 0 AND r.work_date BETWEEN '2026-10-05' AND '2026-11-03'
GROUP BY r.employee_id, e.full_name HAVING late_days >= 3 ORDER BY late_days DESC;

-- Days without check-out that still need a correction before any payroll use
SELECT employee_id, work_date, arrival_time FROM attendance_records
WHERE status = 'MISSING_CHECKOUT' AND is_corrected = FALSE ORDER BY work_date;

-- History of one record
SELECT c.corrected_at, u.username, c.old_arrival, c.new_arrival, c.old_departure, c.new_departure, c.reason
FROM attendance_corrections c JOIN user_accounts u ON u.user_id = c.corrected_by
WHERE c.record_id = 591 ORDER BY c.corrected_at;
```

## 9.8 Encoding of employee identifiers

![ID encoding](diagrams/id-encoding.png)

| Element | Rule |
|---|---|
| Format | `E` + 4-digit sequence, zero-padded: `E0001` ... `E9999` (regular expression `^E[0-9]{4}$`) |
| Prefix `E` | Type of entity (employee). Departments use `D` + 2 digits (`D01`-`D12`); schedules use type + start time (`DAY-0830`, `SHIFT-1400`) |
| Sequence | Next free number (`MAX + 1`), assigned automatically when HR creates an employee without an ID |
| Stability | Assigned once, never changed and never reused, even after the employee leaves (records and history keep pointing to it) |
| No meaning inside | No department, year, name or birth date in the ID: a transfer to another department or a name change does not change the ID, and the ID reveals no personal data |
| Capacity | 9 999 employees (the company has 240). When full, the system refuses with `ID_SPACE_FULL`; the encoding would then move to 5 digits |
| Case | Stored in upper case; the demo login is the lower-case ID (`e0042`) |
| Validation | Creation through the application: a malformed ID is refused (`BAD_EMPLOYEE_ID`, test ENC-01). Excel import: IDs not following the encoding are accepted as legacy IDs with a warning `ID_FORMAT`, so historical files can still be loaded |
| Storage | `employees.employee_id VARCHAR(10)` primary key (R1), referenced by every attendance record, account and request |

**Why not a "meaningful" code** such as `FIN-2024-017` (department-year-number)? It looks informative, but the
department part becomes false as soon as the employee moves, and changing a primary key would have to be propagated
to thousands of attendance rows and the audit history. Department and hiring year are kept as ordinary columns.

**In data analysis** (chapter 11) the ID is a *nominal* identifier: it is used to join tables and count distinct
employees, never as a number (no average, no sorting meaning beyond creation order) and never one-hot encoded as a
feature.

**Related codes kept out of the clear**: the dataset's `attendance_code_demo` (a short code an employee could type) is
never stored as such - only its BCrypt hash; workstation tokens are stored as SHA-256 hashes; phone, commute distance
and transport mode are encrypted with AES-256-GCM.
