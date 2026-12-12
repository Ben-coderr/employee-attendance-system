# 7. Communication protocols (TP6)

## 7.1 TCP sockets vs Java RMI vs HTTP/REST

| Criterion | TCP sockets | Java RMI | HTTP / REST (JSON) |
|---|---|---|---|
| Level | Low: byte/text stream, we define the protocol | High: remote Java method calls | High: resources + HTTP verbs |
| Clients | Any language | Java only | Any (browser, mobile, scripts) |
| Through firewalls / proxies | Needs an open port | Difficult (registry, dynamic ports) | Easy (80/443) |
| Security | To build ourselves | Java serialization risks | HTTPS, cookies, CSRF, standard tooling |
| Server push | Natural (open connection) | Callbacks, complex | Needs SSE or WebSocket |
| Use in this project | **TP6/TP7 console clients, live HR feed (port 5000)** | Not used | **Main API of the web application** |

REST is used for the web application because browsers speak HTTP and Spring Security protects it. The TCP server
shows the TP6/TP7 concepts and serves the HR console client; it uses the **same accounts, permissions and database**
as the web application, so it is not a separate toy. Live updates in the browser use **Server-Sent Events** (SSE,
`/api/stream`): one-way push over HTTP.

## 7.2 TCP protocol (port 5000)

One UTF-8 text line per message, fields separated by `|`.

| Command | Answer |
|---|---|
| `HELP` | list of commands |
| `PING` | `PONG|server time` |
| `AUTH|username|password` | `OK|AUTHENTICATED|ROLE|name` or `ERROR|...` (lockout and audit as on the web) |
| `LOOKUP|employee|yyyy-MM-dd` | `RESULT|id|name|department|date|status|scheduled=..|arrival=..|departure=..|late_minutes=..|text` |
| `TODAY|employee` | same, for today |
| `STATS|yyyy-MM-dd` | `STATS|date|scope|records=..|present=..|late=..|absent=..|missing_checkout=..|attendance_rate=..%` |
| `SUBSCRIBE` | `OK|SUBSCRIBED|scope`, then `NOTIFICATION|TYPE|time|employee|department|message` lines in real time |
| `QUIT` | `BYE`, connection closed |
| errors | `ERROR|CODE|message` (`AUTH_REQUIRED`, `OUT_OF_SCOPE`, `NOT_FOUND`, `BUSY`...) |

Scope: an employee may look up only themselves, a department manager only their department; HR and management see
everybody. `SUBSCRIBE` is for HR, managers and management. At most 50 clients; idle connections are closed after
10 minutes.

Example session (real output, 11 Dec 2026):

```text
WELCOME|Employee Attendance Server|Type HELP for the list of commands
AUTH|management|********
OK|AUTHENTICATED|MANAGEMENT|management
LOOKUP|E0001|2026-10-14
RESULT|E0001|Employee_001|Procurement|2026-10-14|LATE|scheduled=08:30-16:30|arrival=08:44|departure=16:45|late_minutes=14|Present, late by 14 min
STATS|2026-10-14
STATS|2026-10-14|ALL|records=237|present=230|late=48|absent=7|missing_checkout=3|attendance_rate=97.0%
QUIT
BYE|Connection closed
```

Clients: `tcp-clients/` (plain Java, no dependency) - `AttendanceSocketClient` (TP6, interactive lookups) and
`HRNotificationClient` (TP7, live events).

## 7.3 REST API

All endpoints are under `/api`, exchange JSON, need a session (except login, CSRF and health) and a CSRF header for
POST/PUT. "Scoped" means the service limits the data to what the role may see.

| Method and path | Roles |
|---|---|
| `GET /api/health`, `GET /api/auth/csrf`, `POST /api/auth/login` | public |
| `GET /api/auth/me`, `POST /api/auth/change-password`, `POST /api/auth/logout` | signed in |
| `POST /api/attendance/check-in`, `POST /api/attendance/check-out`, `GET /api/attendance/workstation-status` | users with an employee profile |
| `GET /api/attendance`, `GET /api/attendance/{id}` | all (scoped) |
| `PUT /api/attendance/{id}/correction` | HR_MANAGER, HR_ASSISTANT |
| `POST /api/corrections`, `GET /api/corrections/mine`, `GET /api/corrections/{id}`, `POST /api/corrections/{id}/cancel` | signed in (own requests; HR/manager scoped) |
| `GET /api/corrections` | HR_MANAGER, HR_ASSISTANT, DEPT_MANAGER (scoped) |
| `GET /api/corrections/counts`, `POST /api/corrections/{id}/decision` | HR_MANAGER, HR_ASSISTANT |
| `GET /api/dashboard/me` | users with an employee profile |
| `GET /api/dashboard/overview` | DEPT_MANAGER (own dept), HR, MANAGEMENT |
| `GET /api/reports/range, overview, employees, employees/{id}, lateness, daily, export` | DEPT_MANAGER (own dept), HR, MANAGEMENT |
| `GET /api/employees`, `/api/employees/{id}`, `/api/employees/job-titles`, `/api/departments`, `/api/schedules` | managers, HR, management (scoped) |
| `POST/PUT /api/employees...`, `POST /api/employees/{id}/(de)activate`, `POST/PUT /api/departments...`, `POST/PUT /api/schedules...`, `POST /api/schedules/{id}/assign` | HR_MANAGER |
| `GET /api/notifications`, `/unread-count`, `POST /{id}/read`, `POST /read-all`, `GET /api/stream` (SSE) | signed in (own) |
| `GET/POST/PUT /api/users...`, `POST /api/users/{id}/(de)activate, unlock, reset-password`, `GET /api/system/activity` | IT_ADMIN |
| `GET /api/roles` | IT_ADMIN, HR_MANAGER |
| `GET/POST/PUT /api/workstations...`, `POST /api/workstations/{id}/bind-this-browser` | IT_ADMIN |
| `POST /api/import`, `GET /api/import/batches`, `/batches/{id}`, `/batches/{id}/issues` | IT_ADMIN |
| `GET /api/audit`, `GET /api/audit/actions` | IT_ADMIN, HR_MANAGER, HR_ASSISTANT |
| `GET /api/audit/verify` | IT_ADMIN, HR_MANAGER |
| `GET /api/settings` / `PUT /api/settings/{key}` | IT_ADMIN, HR_MANAGER / IT_ADMIN |

Errors always have the same shape: `{"status":409,"code":"ALREADY_CHECKED_IN","message":"You already checked in today at 07:50"}`.
