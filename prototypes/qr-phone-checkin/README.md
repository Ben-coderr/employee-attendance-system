> **Earlier prototype, kept for reference.** Before the team chose check-in from registered company PCs
> (see `docs/03-brainstorming-decision-matrix.md` §3.3), this standalone Java project explored a QR code + phone
> check-in and the TP6/TP7 console exercises. It is **not** part of the final application in `backend/` and `frontend/`.

# pointage-system: Java prototype (TP6, TP7, QR protocol)

A Maven project for Java 17+. Open it in NetBeans with **File → Open Project**; NetBeans recognises Maven projects automatically.

```bash
mvn package                       # compiles, runs the 13 JUnit tests, builds target/pointage-system.jar
J=target/pointage-system.jar
```

`data/Attendance_Dataset.xlsx` is the workbook read by the servers. Runtime state (devices, ledger, audit log) is written to `data/runtime/`.

## TP6 Part 1: chat between Student A and Student B
```bash
java -cp $J dz.pointage.tp6.ChatServer 5000                 # Student B
java -cp $J dz.pointage.tp6.ChatClient 192.168.1.20 5000    # Student A (B's IP); type "exit" to stop
```

## TP6 Part 2: "is this employee present / late?" (Excel on Student B's PC)
```bash
java -cp $J dz.pointage.tp6.AttendanceLookupServer 5000 data/Attendance_Dataset.xlsx
java -cp $J dz.pointage.tp6.AttendanceLookupClient localhost 5000
#   Employee_001 + 2026-10-14  ->  PRESENT, LATE by 14 min (arrival 08:44, scheduled 08:30, departure 16:45)
```

## TP7: Observer pattern (HR notified of every check-in)
```bash
java -cp $J dz.pointage.server.AttendanceServer            # Subject, port 5000 (--grace 5 --ttl 15)
java -cp $J dz.pointage.client.HRClient                    # observer: ROLE|HR
java -cp $J dz.pointage.client.ManagerClient --dept D12    # observer filtered to one department
java -cp $J dz.pointage.client.EmployeeClient              # CHECKIN|E0001|08:44 (TP7 protocol)
```
Lateness uses each employee's own shift from the workbook (08:00, 08:30, 06:00 or 14:00) and a grace period.

## Full QR protocol (dossier Phase VI)
```bash
java -cp $J dz.pointage.client.WorkstationClient --pc PC-001 --qr-file data/runtime/current_qr.txt
java -cp $J dz.pointage.client.PhoneSimulator enroll E0001 --hr E0022      # HR (E0022) enrols E0001's phone
java -cp $J dz.pointage.client.PhoneSimulator scan E0001 IN               # "camera" = the qr-file
java -cp $J dz.pointage.client.PhoneSimulator scan E0001 OUT              # run it twice quickly: replay refused
java -cp $J dz.pointage.client.PhoneSimulator scan E0002 IN               # no enrolled phone: refused + HR alert
```

- `WorkstationClient` hides the QR and alerts HR if AnyDesk, TeamViewer, VNC or an RDP session is detected.
- Add `--no-remote-check` only for classroom demos on a machine where such a tool is installed.

## Protocol (one text line per request, port 5000)

| Request | Response |
|---|---|
| `ROLE\|HR` · `ROLE\|MANAGER\|D06` | stays open, receives `NOTIFICATION\|...` lines |
| `CHECKIN\|E0001\|08:44` | `RESULT\|...` / `ERROR\|...` (TP7 demo mode, client time) |
| `NONCE\|PC-001` | `QR\|PTG1\|PC-001\|<nonce>\|<expires>\|15` |
| `SCAN\|E0001\|IN\|<signature>\|<qr payload>` | `RESULT\|...` or `ERROR\|UNREGISTERED_DEVICE / BAD_SIGNATURE / QR_EXPIRED / QR_UNKNOWN_OR_REUSED / R6 / R7` |
| `ENROLL\|<hrId>\|<empId>\|<label>\|<publicKey>` · `REVOKE\|<hrId>\|<empId>\|<reason>` | `OK\|...` or `ERROR\|403 Forbidden ...` |
| `ALERT\|PC-001\|<reason>` | `OK\|Alert recorded` |

## Packages

| Package | Content |
|---|---|
| `model` | Employee, WorkShift, DailyRecord, AttendanceEvent, EventType, Role, Category |
| `data` | `ExcelAttendanceRepository` (Apache POI) |
| `core` | `AttendanceService`: lateness and grace, R6/R7, CSV ledger |
| `observer` | `AttendanceObserver`/`AttendanceSubject`, `HRObserver`, `DepartmentManagerObserver`, `AuditLogObserver` (SHA-256 chain) |
| `security` | `NonceService`, `CryptoUtil` (ECDSA P-256), `DeviceRegistry`, `RemoteSessionDetector` |
| `server` | `AttendanceServer` (Subject, thread per client) |
| `client` | Workstation (Swing + ZXing), PhoneSimulator, Employee/HR/Manager clients |
| `tp6` | Chat server/client, Excel lookup server/client |

## Tests (`mvn test`): 13 tests, all passing

| Test class | Tests | What it covers |
|---|---|---|
| `ExcelRepositoryTest` | 4 | workbook loading, TP6 lookup answers |
| `AttendanceServiceTest` | 3 | shifts and grace, R6/R7, unknown/inactive employees |
| `SecurityTest` | 4 | nonce single-use/expiry/PC binding, signatures, audit chain tamper detection, remote-tool names |
| `server.AttendanceServerTest` | 2 | end to end over real sockets: observers, 403, replay, rogue phone, expired QR, revoke, TP7 mode |
