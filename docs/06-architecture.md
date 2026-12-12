# 6. Architecture (TP6)

## 6.1 Comparison

| Criterion | 2-tier (client ↔ database) | 3-tier (client ↔ application server ↔ database) | Microservices |
|---|---|---|---|
| Where business rules live | In every client | Once, in the application server | Split across many services |
| Security | Clients hold database credentials | Only the server talks to the database | Good, but many surfaces to secure |
| Consistency of rules (lateness, permissions) | Each client may differ | Single implementation | Needs coordination between services |
| Deployment | Install on each PC | One server + browsers | Containers, orchestration, gateway |
| Scalability | Limited | Enough for 237 users; server can be duplicated | Very high |
| Cost / skills for a 5-person team | Low but fragile | Moderate | High |
| Fit for "local hosting, no cloud, < 3 weeks" | No (security) | **Yes** | No (complexity) |

**Decision: 3-tier.** Employees must never hold database credentials, the lateness and permission rules must be in
one place, and the whole system must run on the company's own server.

## 6.2 The three tiers

![Architecture](diagrams/architecture.png)

| Tier | Technology | Responsibilities |
|---|---|---|
| Presentation | React 19 + TypeScript + Mantine 9, served by the backend; Java console clients | Screens per role, forms, charts, calls to the REST API, live updates |
| Application | Spring Boot 3 (Java 17): REST controllers, services, Spring Security, scheduler, TCP server | Authentication, permissions, attendance rules, corrections, reports, import, notifications |
| Data | MySQL 8 (InnoDB), schema by Flyway | Storage, constraints R1-R8, triggers (audit chain, no delete, guarded updates), view |

Inside the application tier the code is layered: **controller** (HTTP, validation) → **service** (rules,
transactions) → **JDBC** (SQL with `JdbcTemplate`). The packages follow the functions: `attendance`, `correction`,
`report`, `dashboard`, `importer`, `organization`, `security`, `audit`, `notification`, `observer`, `socket`, `settings`.

## 6.3 Deployment on the company LAN

- One server (Windows or Linux) runs `attendance-system.jar` (port 8080, and 5000 for TCP) and MySQL 8, or MySQL on a
  second machine. Office PCs use a browser: no installation.
- Only the company networks configured in `checkin.allowed_networks` may check in; the IT administrator registers
  the office computers.
- HTTPS: put the server behind a reverse proxy with the company certificate (or a self-signed one) and set
  `APP_SECURE_COOKIES=true`.
- Daily `mysqldump` backup (see the installation guide).

## 6.4 Communication diagram

![Communication](diagrams/communication.png)
