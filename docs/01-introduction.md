# 1. Introduction

## 1.1 Context

The company records the arrival and departure of its employees with paper sheets, spreadsheets and a reusable
"attendance code" per employee. HR consolidates the data by hand, reports arrive days late, nobody can prove who
changed a time, and anyone who knows a colleague's code can clock in for them. The course dataset
`Attendance_Dataset.xlsx` (240 employees, 12 departments, 4 work schedules, 5 214 daily records from 5 October to
3 November 2026) is a synthetic sample of that situation.

## 1.2 Objective (SMART)

> Deliver, **before 1 January 2027**, a web application hosted **on the company's own network** that records
> check-in and check-out of all 237 active employees from registered company computers, computes lateness against
> each employee's own schedule, lets HR correct records through a traced workflow, and gives HR, managers and
> management live dashboards and monthly reports exportable to Excel and PDF.

| | |
|---|---|
| Specific | One system for attendance capture, corrections, reports and notifications, 6 roles |
| Measurable | 100 % of check-ins stored with server time; reports available instantly instead of days; every change audited |
| Achievable | Free open-source stack (Java/Spring Boot, React, MySQL) and the hardware already present (office PCs, LAN) |
| Relevant | Removes the root causes of the Ishikawa analysis (manual process, shared codes, no audit, no KPIs) |
| Time-bound | Pilot on 21-24 Dec 2026, go-live decision on 30 Dec 2026, deadline 1 Jan 2027 |

## 1.3 Scope

In scope:

- authentication with 6 roles (employee, department manager, HR assistant, HR manager, IT administrator, management);
- check-in / check-out from registered company workstations (hybrid model, see the decision matrix);
- lateness, early departure, worked time, absences and missing check-outs, per employee schedule (overnight shifts included);
- correction requests and authorized corrections, with history and audit log;
- dashboards, statistics and monthly/daily/lateness reports, Excel and PDF export;
- real-time notifications (web, and a Java TCP client for HR on port 5000 - TP6/TP7);
- import of the Excel dataset with validation and a data-quality report;
- employees, departments, schedules, user accounts, workstations and settings administration.

Out of scope: payroll, leave management, biometric or RFID terminals, mobile application, cloud hosting.

## 1.4 Constraints

| Constraint | How it is respected |
|---|---|
| Local hosting, no cloud | One JAR + MySQL on a company server; no external service is called |
| No additional hardware | Office PCs and the existing LAN; no badge reader, no biometrics |
| Free / open-source software | Java 17, Spring Boot, React, Mantine, MySQL Community, Apache POI, OpenPDF |
| Operational before 1 Jan 2027 | Prototype complete with 76 passing tests on 11 Dec 2026; pilot and go-live plan in [13](13-project-plan.md) |
| Personal data protection | AES-256-GCM encryption of phone and commute data; passwords and codes as BCrypt hashes only |
| Integrity of records | Records cannot be deleted; times change only through an audited correction (database triggers) |
| Honest data use | `worked_hours` of the dataset is kept for reference only (not for payroll); commute/transport are not treated as causes (synthetic data) |

## 1.5 Honest status (12 December 2026)

| Item | Status |
|---|---|
| Backend (REST API, security, rules, corrections, reports, import, TCP server, Observer) | Implemented and tested: 79 automated tests pass ([test report](testing/test-report.md)) |
| TCP clients (TP6/TP7) | Implemented, tested by hand against the running server |
| React frontend | Being finished (see the user manual for the pages) |
| Pilot on the company LAN, user training | Planned 21-28 Dec 2026 |
| HTTPS certificate, production backups | To configure at deployment ([installation guide](15-installation-guide.md)) |
