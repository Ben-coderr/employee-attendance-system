# 5. Traceability matrix

Status values: **Implemented & tested** (automated test), **Implemented** (checked by hand), **Documented**,
**Partial** (with reason), **Planned**.

| Source | Requirement / concept | Implementation (class, table, endpoint, page) | Where to demonstrate | Status |
|---|---|---|---|---|
| TD0 | Main problem, symptoms, causes | [02-problem-analysis](02-problem-analysis.md), Ishikawa | Report | Documented |
| TD0 | Stakeholders and needs | [02 §2.4](02-problem-analysis.md), SRS §4.1 | Report | Documented |
| TD0 | SMART objective | [01 §1.2](01-introduction.md) | Report | Documented |
| TD1 | SRS with FR/NFR, priorities, acceptance criteria | [04-requirements-srs](04-requirements-srs.md) | Report | Documented |
| TD1 | Stakeholder forms → roles | `roles` table (V2), `Role` enum, `@PreAuthorize` | Login as each role | Implemented & tested |
| TD1 | Use cases | [10-uml](10-uml.md) use-case diagram + 6 described use cases | Report | Documented |
| TP2 | Brainstorming by theme and by team member, decision matrix, 3 selected solutions | [03](03-brainstorming-decision-matrix.md), `diagrams/brainstorming-board.png` | Report | Documented (member attribution to be confirmed) |
| TD1 template | F1 leave request with a form (planned absences) | `leave_requests` (V3), `LeaveService`, `LeaveCalendar`, `/api/leave`, pages My leave / Leave | Request leave, approve as HR, day close | Implemented & tested (LEAVE-01..03) |
| TD1 template | F1 remark "accessible from mobile devices" | responsive layout, `manifest.json` + icons (add to home screen) | Open on a phone on the LAN | Implemented (MAN-14); home-screen install needs HTTPS on Android (deployment) |
| TP2 | Hybrid check-in (registered PCs) | `WorkstationService`, `workstations`, `/api/workstations`, page Workstations | Check-in without/with registered PC | Implemented & tested (WS-01..04) |
| TP4 | Gantt, tasks, durations, dependencies, critical path | [13](13-project-plan.md), `project/attendance-system.gan`, `diagrams/gantt.png` | GanttProject | Documented |
| TP4 | Resource allocation, workload, conflicts | [13 §13.7](13-project-plan.md), `diagrams/resource-allocation.png` | Report | Documented |
| TP4 | Team roles | [14](14-team-responsibilities.md), [team/](team/PLAN.md) | Report | Documented (proposed allocation) |
| TP5 | Class diagram with multiplicities | `diagrams/domain-class-diagram.png`, [10 §10.2](10-uml.md) | Report | Documented |
| TP5 | Relational schema from the dataset | `V1__schema.sql`, [09](09-database.md), ERD | MySQL Workbench | Implemented & tested |
| TP5 | R1 unique employee id | `employees` PK | DB-02 style test | Implemented & tested |
| TP5 / team | Encoding of employee IDs (`E` + 4 digits) | `EmployeeService.nextId`, `EMPLOYEE_ID_FORMAT`, import warning `ID_FORMAT`, [09 §9.8](09-database.md) | Create an employee without ID | Implemented & tested (ENC-01) |
| TP5 | R2/R3 employee belongs to existing department / schedule | `fk_emp_department`, `fk_emp_schedule`; import check `FOREIGN_KEY` | IMP-04 | Implemented & tested |
| TP5 | R4/R5 attendance of an existing employee | `fk_rec_employee` | DB-01 | Implemented & tested |
| TP5 | R6 departure after arrival | `chk_rec_departure_after_arrival` + service check | DB-03, COR-06 | Implemented & tested |
| TP5 | R7 one record per employee per day/shift | `uq_rec_employee_day_shift` + locked read | DB-02, ATT-03 | Implemented & tested |
| TP5 | R8 every correction records who made it | `attendance_corrections.corrected_by NOT NULL`, append-only trigger | COR-01, DB-06 | Implemented & tested |
| TP5 | Dataset exploration, quality, missing values | [11](11-dataset-analysis.md), [12](12-data-quality-report.md), `ExcelImportService` | Page Data import | Implemented & tested (IMP-01..06) |
| TP5 | SQL queries (rates, by department, lateness) | `ReportService`, `v_attendance`, [09 §9.7](09-database.md) | Page Reports | Implemented & tested (REP-01..04) |
| TP6 | 2-tier vs 3-tier vs microservices | [06](06-architecture.md) | Report | Documented |
| TP6 | TCP vs RMI vs REST | [07](07-communication-protocols.md) | Report | Documented |
| TP6 | Java TCP server, port 5000, connected to the real database | `AttendanceSocketServer` | TCP-01..05, `AttendanceSocketClient` | Implemented & tested |
| TP6 | Java TCP client | `tcp-clients/.../AttendanceSocketClient` | Live demo | Implemented (manual MAN-08) |
| TP7 | Observer pattern: Subject, Observer, update() | `AttendanceSubject`, `AttendanceEventPublisher`, `AttendanceObserver` | OBS-02 | Implemented & tested |
| TP7 | Concrete observers (HR, manager, employee, admin) | `HRObserver`, `DepartmentManagerObserver`, `EmployeeObserver`, `CompanyAdministratorObserver` | Notifications page | Implemented & tested |
| TP7 | HR notification client | `HRNotificationClient` + `SocketSubscriber` | TCP-06, live demo | Implemented & tested |
| Dataset | 240 employees, 5 214 records imported, blanks preserved | Startup import, `import_batches`, `import_issues` | IMP-01, IMP-02 | Implemented & tested |
| Dataset | `attendance_code_demo` never stored in clear | BCrypt in `attendance_code_hash` | DB-08 | Implemented & tested |
| Dataset | `worked_hours` not used for payroll | `legacy_worked_hours` only | [12](12-data-quality-report.md) | Implemented |
| Master prompt | Real authentication, 6 roles, permissions | Spring Security, `AccountStatusFilter`, `@PreAuthorize`, service scopes | AUTH-*, PERM-* | Implemented & tested |
| Master prompt | Functional check-in/out, lateness, missing check-out | `AttendanceService`, `AttendanceCalculator`, `DayCloseService` | ATT-* | Implemented & tested |
| Master prompt | Corrections with history and audit | `CorrectionService`, `attendance_corrections`, `audit_logs` | COR-* | Implemented & tested |
| Master prompt | Dashboards, reports, Excel/PDF export | `DashboardService`, `ReportService`, `ReportExporter` | REP-* | Implemented & tested |
| Master prompt | Notifications (web + live) | `NotificationService`, `SseHub`, `/api/stream` | ATT-02, COR-01 | Implemented & tested |
| Master prompt | Audit logs | `AuditService`, hash chain, `/api/audit/verify` | DB-06 | Implemented & tested |
| Master prompt | AES-256 for sensitive data | `CryptoService` (AES-256-GCM) | UT-09, UT-10, PERM-07 | Implemented & tested |
| Master prompt | Professional React UI | `frontend/` (React + TypeScript + Mantine) | User manual screenshots | Implemented (tested by hand per role, MAN-*, 48 screenshots) |
| Master prompt | Tests and test report | `backend/src/test`, [test report](testing/test-report.md) | `mvn test` | Implemented (79 tests pass) |
| Master prompt | Installation guide, user manual | [15](15-installation-guide.md), [16](16-user-manual.md) | - | Documented |
| Master prompt | Load test, HTTPS in production | - | - | Planned (T04, deployment) |
| Master prompt | QR + phone mode | Prototype only in [`prototypes/qr-phone-checkin`](../prototypes/qr-phone-checkin/) | - | Partial: not in the web app (decision §3.3) |
