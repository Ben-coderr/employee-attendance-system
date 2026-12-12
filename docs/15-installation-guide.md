# 15. Installation guide

## 15.1 Prerequisites

| Software | Version | Notes |
|---|---|---|
| Java JDK | 17 or newer | `java -version` |
| Maven | 3.9+ | or the Maven bundled with NetBeans / IntelliJ |
| Node.js | 20+ | only to build the frontend |
| MySQL Server | 8.0+ | Community edition |

Everything runs on the company network; no Internet access is needed at run time.

## 15.2 Database (once, as the MySQL administrator)

1. Edit `database/create_database.sql` and replace `change-me` by a strong password.
2. Run it: `mysql -u root -p < database/create_database.sql`. It creates `attendance_db`, the account
   `attendance_app` with the rights it needs, and enables `log_bin_trust_function_creators` (needed to create the
   triggers when binary logging is on, the MySQL 8 default).
3. Make that option permanent: add `log_bin_trust_function_creators = 1` under `[mysqld]` in `my.cnf` (Linux/macOS)
   or `my.ini` (Windows) and restart MySQL. Without it the first start fails with error 1419.

The tables are **not** created by hand: at start-up the application runs the Flyway migrations.

## 15.3 Configuration

Copy `.env.example` to `.env` (never commit it) and fill in:

| Variable | Meaning |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | Database connection (password of step 15.2) |
| `APP_DATA_KEY` | AES-256 key for personal data: `openssl rand -base64 32`. **Keep a copy in a safe place**: without it the encrypted fields cannot be read |
| `APP_REMEMBER_KEY` | Secret for "remember me" tokens: `openssl rand -hex 32` |
| `APP_ADMIN_PASSWORD` | Password of the first IT administrator `admin` (10+ characters, letters and digits, must not contain "admin") |
| `APP_INITIAL_DATASET` | Workbook imported at the first start when the database is empty (`../data/Attendance_Dataset.xlsx`) |
| `APP_DEMO_ACCOUNTS`, `DEMO_INITIAL_PASSWORD`, `DEMO_FORCE_PASSWORD_CHANGE` | Classroom demo only: one account per employee. In production set `APP_DEMO_ACCOUNTS=false` and create accounts in the Users page |
| `APP_SOCKET_PORT`, `APP_SOCKET_BIND` | TCP server (default 5000 on all interfaces) |
| `APP_ZONE` | Time zone of the company (default `Africa/Algiers`) |
| `APP_SECURE_COOKIES` | `true` when the site is served over HTTPS |

Load the file before starting, e.g. on Linux/macOS: `set -a; . ./.env; set +a`.
On Windows (PowerShell): set each variable with `$env:NAME="value"`; in NetBeans: *Project Properties → Run →
Environment variables*.

## 15.4 Build

```bash
# 1. frontend → copied into the backend as static files
cd frontend && npm ci && npm run build && cd ..
# 2. backend (runs the 82 tests if a MySQL test database is available; add -DskipTests otherwise)
cd backend && mvn -DskipTests package && cd ..
# 3. TCP clients
cd tcp-clients && mvn package && cd ..
```

Result: `backend/target/attendance-system.jar` (the whole web application) and `tcp-clients/target/tcp-clients.jar`.

Tests need the test database: `CREATE DATABASE attendance_test;` with the same `attendance_app` account
(or set `TEST_DB_URL`, `TEST_DB_USER`, `TEST_DB_PASSWORD`). The test run **empties** that database each time; never
point it at the real one.

## 15.5 Run

```bash
cd backend
java -jar target/attendance-system.jar
```

First start: Flyway creates the schema, the dataset is imported (about 10 s), the `admin` account and (demo mode)
the employee accounts are created. Open `http://<server>:8080` and sign in as `admin`.

Development mode with live reload of the UI: run the backend as above, then `cd frontend && npm run dev` and open
`http://localhost:5173` (requests to `/api` are forwarded to port 8080).

## 15.6 First configuration (IT administrator)

1. **Settings**: check `checkin.allowed_networks` (company subnets, CIDR) and the working days.
2. **Workstations**: on each office computer, sign in as `admin`, open *Workstations → Register this computer*, give it
   a name and location (and an employee for a personal PC), then sign out. That browser can now be used for check-in.
3. **Users**: create or check accounts and roles; HR sets the department managers in *Departments*.

## 15.7 TCP clients (TP6 / TP7)

```bash
java -jar tcp-clients/target/tcp-clients.jar <server> 5000                                         # lookups (TP6)
java -cp tcp-clients/target/tcp-clients.jar dz.pointage.client.HRNotificationClient <server> 5000   # live events (TP7)
```

Both ask for a username and password (same accounts as the web). On **macOS 12+ port 5000 is taken by the AirPlay
Receiver**: start the server with `APP_SOCKET_PORT=5050` (and use 5050 in the clients) or disable AirPlay Receiver in
System Settings → General → AirDrop & Handoff.

## 15.8 HTTPS

Put the application behind a reverse proxy (nginx, Apache or IIS) with the company certificate, forward to
`http://localhost:8080`, and set `APP_SECURE_COOKIES=true`. Keep port 8080 closed to the rest of the network.

## 15.9 Backup and restore

```bash
# daily (cron / Task Scheduler)
mysqldump -u root -p --single-transaction --routines --triggers attendance_db > backup-$(date +%F).sql
# restore into an empty database
mysql -u root -p attendance_db < backup-2026-12-31.sql
```

Back up `APP_DATA_KEY` separately: the backup without the key cannot reveal the personal data, and the data cannot
be read back without it.

## 15.10 Troubleshooting

| Symptom | Cause and fix |
|---|---|
| `Error 1419 ... SUPER privilege and binary logging` at first start | Enable `log_bin_trust_function_creators` (15.2), drop and recreate the empty database, start again |
| `APP_DATA_KEY is not set` | Generate and set the key (15.3) |
| `TCP server could not start on port 5000: Address already in use` | Another program uses the port (macOS AirPlay): change `APP_SOCKET_PORT`. The web application still works |
| `APP_ADMIN_PASSWORD rejected` in the log | The password breaks the policy; choose another and restart |
| Check-in refused `WORKSTATION_REQUIRED` | Register the computer (15.6) or, for a test only, set `checkin.require_workstation` to `false` |
| Check-in refused `NETWORK_NOT_ALLOWED` | Add the client subnet to `checkin.allowed_networks` |
| Import refused `DUPLICATE_IMPORT` | The same file was already imported; tick "force re-import" only if needed |
