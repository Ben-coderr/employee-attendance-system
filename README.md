# Pointage: Employee Attendance Management System

*Système de Gestion de Pointage des Employés.* A university project for the course **Project Management in Data Science**.

![Java 17](https://img.shields.io/badge/Java-17-orange)
![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F)
![React 19](https://img.shields.io/badge/React-19-61DAFB)
![MySQL 8](https://img.shields.io/badge/MySQL-8-4479A1)
![Tests](https://img.shields.io/badge/tests-82%20passing-brightgreen)

This is a 3-tier web application that runs on the company network, with no cloud.

- Employees **check in and out from registered company computers**. The server uses its own clock.
- Lateness is computed against **each employee's own schedule**.
- HR reviews **correction requests** and **leave requests**, and the full history of every change is kept.
- Managers and management get **live dashboards** and **Excel/PDF reports**.
- A Java **TCP server** and an **Observer-based** notification system cover course labs TP6 and TP7.

![HR dashboard](docs/screenshots/10-hr-dashboard-2026-10-14.png)

## Deliverables

| | |
|---|---|
| **Project report** | [`docs/report/Project_Report.docx`](docs/report/Project_Report.docx) · [PDF](docs/report/Project_Report.pdf) (92 pages) |
| **Presentation** | [`docs/report/Presentation.pptx`](docs/report/Presentation.pptx) (19 slides, with speaker notes) |
| **Application** | This repository. See [Quick start](#quick-start) below. |
| **Documentation** | [`docs/`](docs/README.md): SRS, traceability matrix, brainstorming, UML, database, dataset analysis, plan, user manual and test report |

## Features by role

Each of the six stakeholder roles from TD1 has its own screens. The server enforces the same permissions on every request.

| Role | What they can do |
|---|---|
| **Employee** | Check in and out from a registered PC; see their own day, history and lateness; request corrections; **request leave**; receive notifications |
| **Department manager** | Dashboard, attendance, reports and leave for **their own department only**; alerts for late arrivals, absences and approved leave |
| **HR assistant** | Every attendance record; review correction and leave requests; correct records (with a reason, history kept); audit log |
| **HR manager** | Everything HR assistants do, plus manage employees, departments and schedules, and read decrypted personal data |
| **Management** | Company-wide dashboard, trends, monthly reports, leave overview (read only) |
| **IT administrator** | User accounts and roles, registered workstations, Excel import, settings, audit log with hash-chain check |

<table>
<tr>
<td><img src="docs/screenshots/02-employee-dashboard.png" alt="Employee: My day"></td>
<td><img src="docs/screenshots/52-hr-leave-review.png" alt="HR: leave review"></td>
</tr>
<tr>
<td align="center">Employee: <i>My day</i></td>
<td align="center">HR: leave review</td>
</tr>
<tr>
<td><img src="docs/screenshots/20-reports.png" alt="Reports"></td>
<td><img src="docs/screenshots/30-it-workstations.png" alt="IT: registered workstations"></td>
</tr>
<tr>
<td align="center">Reports with Excel / PDF export</td>
<td align="center">IT: registered workstations</td>
</tr>
</table>

### Key rules

- **Hybrid check-in.** A check-in is accepted only from a registered company PC (a secret browser token, stored as a SHA-256 hash) on the company network (CIDR). No extra hardware is needed.
- **No invented data.** Unknown times stay empty, and an absence is recorded only after the shift ends plus 120 minutes.
- **Traceability.** Records are never deleted. Times change only through an audited correction, and database triggers block any other change. The audit log is append-only and protected by a SHA-256 hash chain.
- **Leave.** An approved leave day is not counted as an absence. This comes from TD1 SRS template example F1: "submit a leave request using a form".
- **Security.** Passwords are stored as BCrypt hashes, accounts lock after repeated failures, and requests are protected against CSRF. Personal data is encrypted with AES-256-GCM, and roles are checked on the server.
- **Phones.** The layout adapts to phones, and the app can be added to a phone's home screen. Check-in still requires a company PC.

## Architecture

![Architecture](docs/diagrams/architecture.png)

| Tier | Technology |
|---|---|
| Presentation | React 19 + TypeScript + Mantine, built into the backend as static files |
| Application | Spring Boot 3.5 (Java 17): REST API, Spring Security, JdbcTemplate, Flyway, Observer, TCP server (port 5000), Server-Sent Events |
| Data | MySQL 8: constraints for business rules R1–R8, triggers, versioned migrations |

## Repository layout

```
attendance-system/
├── backend/        Spring Boot application, SQL migrations (src/main/resources/db/migration), 82 tests
├── frontend/       React single-page application (npm run build → backend/src/main/resources/static)
├── tcp-clients/    Java console clients: AttendanceSocketClient (TP6), HRNotificationClient (TP7)
├── database/       create_database.sql (run once as the MySQL administrator)
├── data/           Attendance_Dataset.xlsx, the course dataset imported at first start
├── docs/           Chapters 01–17, diagrams/, screenshots/, testing/, team/, project/ (GanttProject)
│   ├── report/     Final report (.docx, .pdf) and presentation (.pptx)
│   └── _build/     Scripts that generate the diagrams, the report, the slides and the test report
└── prototypes/
    └── qr-phone-checkin/   Earlier standalone Java prototype (QR + phone design, not used in the final app)
```

## Quick start

You need Java 17+, Maven 3.9+, MySQL 8, and Node 20+ (only to rebuild the UI; the built UI is already committed).

```bash
# 1. database, once: edit the password in the file first
mysql -u root -p < database/create_database.sql

# 2. configuration: fill in the secrets (see the comments in the file)
cp .env.example .env
set -a; . ./.env; set +a

# 3. build and run
cd backend && mvn -DskipTests package && java -jar target/attendance-system.jar
```

Then open <http://localhost:8080>.

- On the first start, Flyway creates the schema and the dataset is imported: 240 employees and 5 214 records.
- With `APP_DEMO_ACCOUNTS=true`, every employee gets an account. The username is the employee ID in lower case (`e0001`), and the password is `DEMO_INITIAL_PASSWORD`.
- The IT administrator is `admin`.

Full guide: [docs/15-installation-guide.md](docs/15-installation-guide.md). User manual: [docs/16-user-manual.md](docs/16-user-manual.md).

### Tests

```bash
mysql -u root -p -e "CREATE DATABASE attendance_test; GRANT ALL ON attendance_test.* TO 'attendance_app'@'localhost';"
cd backend && mvn test
```

The tests are mostly integration tests. They use a real MySQL test database built by the Flyway migrations, import the real dataset, and use a controllable clock. The test run empties `attendance_test` each time. Results are in [docs/testing/test-report.md](docs/testing/test-report.md).

## Online demo

A demo copy runs at **https://pointage-attendance.vercel.app**. The website is on Vercel, and the Java server and MySQL are on Railway. The server image is built from the [Dockerfile](Dockerfile), and [frontend/vercel.json](frontend/vercel.json) sends `/api` calls to it.

- It is for the presentation only. The real installation is on the company server, because constraint C1 says no cloud hosting.
- Its passwords are not the local ones and are not published here. Ask the team for them.
- Some features are turned off. The TCP server can't be reached, and the office network and workstation rules are off so visitors can try a check-in.

## Course coverage

| Course work | Where |
|---|---|
| TD0: problem analysis, Ishikawa diagram | [docs/02](docs/02-problem-analysis.md) |
| TD1: stakeholders, SRS (52 functional + 15 non-functional requirements), use cases | [docs/04](docs/04-requirements-srs.md), [docs/10](docs/10-uml.md) |
| TP2: brainstorming by theme and by member, decision matrix | [docs/03](docs/03-brainstorming-decision-matrix.md) |
| TP4: WBS, PERT, budget/ROI, Gantt, resources, EVM, risks | [docs/13](docs/13-project-plan.md), [GanttProject file](docs/project/attendance-system.gan) |
| TP5: class diagram, relational schema, employee ID encoding, dataset quality | [docs/09](docs/09-database.md), [docs/11](docs/11-dataset-analysis.md), [docs/12](docs/12-data-quality-report.md) |
| TP6: TCP sockets vs RMI vs REST | [docs/07](docs/07-communication-protocols.md), `tcp-clients/` |
| TP7: Observer pattern | [docs/08](docs/08-observer-pattern.md) |
| All of the above | [Traceability matrix](docs/05-traceability-matrix.md) |

## Team

| Member | Part (proposed allocation) |
|---|---|
| **Abdenour Benkorich**, project manager | Planning, requirements, integration, final report |
| Mohamed Bessafi | Backend: security, attendance rules, corrections, REST API |
| Youcef Belkalai | Frontend: all pages, design, user manual |
| Abdelkrim Fatis | Database, Excel import, data quality, reports |
| Abderrahman Belkhoudia | TCP server and clients, Observer, notifications, tests (QA) |

Details are in [docs/14-team-responsibilities.md](docs/14-team-responsibilities.md) and [docs/team/](docs/team/PLAN.md).

## Notes

- **Synthetic data.** The dataset is synthetic course data. The indicators illustrate how the system works and say nothing about real employees.
- **AI assistance.** The source code, tests and documents were produced with the help of an AI assistant (Claude). Each team member reviews, tests and defends their own part.
- **Known limits.** These are listed in [docs/17-conclusion.md](docs/17-conclusion.md): no load test yet, HTTPS and backups are configured at deployment, and a check-in proves which computer was used, not who was at the keyboard.
