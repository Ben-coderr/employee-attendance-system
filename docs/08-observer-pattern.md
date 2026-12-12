# 8. Observer pattern and notifications (TP7)

## 8.1 Roles in the pattern

| Pattern role | Class | Responsibility |
|---|---|---|
| Subject (interface) | `observer.AttendanceSubject` | `attach`, `detach`, `notifyObservers` |
| Concrete subject | `observer.AttendanceEventPublisher` | Keeps the observers (thread-safe list); `publish(event)` delivers **after the database transaction commits** |
| Observer (interface) | `observer.AttendanceObserver` | `update(AttendanceEvent)` |
| Concrete observers | `HRObserver` | Notifies HR: missing check-outs, repeated lateness, correction and leave requests, refused check-ins |
| | `DepartmentManagerObserver` | Notifies the manager of the employee's department: late arrival, early departure, absence, missing check-out, approved leave |
| | `EmployeeObserver` | Notifies the employee: decisions on their requests, direct corrections of their records, their missing check-out |
| | `CompanyAdministratorObserver` | Company-level events: day closed (management, HR manager), import completed (management, IT, HR manager) |
| | `LiveFeedObserver` | Pushes attendance activity to open dashboards (SSE, `/api/stream`) |
| | `socket.SocketSubscriber` | One per TCP client that sent `SUBSCRIBE`; attached at runtime, detached on disconnect |
| Event (message) | `observer.AttendanceEvent` | Type, time, employee, department, record/request ids, message |

Event types: `CHECK_IN`, `LATE_ARRIVAL`, `CHECK_OUT`, `EARLY_DEPARTURE`, `MISSING_CHECKOUT`, `ABSENCE`,
`REPEATED_LATENESS`, `CHECKIN_REJECTED`, `CORRECTION_SUBMITTED`, `CORRECTION_APPROVED`, `CORRECTION_REJECTED`,
`RECORD_CORRECTED`, `LEAVE_SUBMITTED`, `LEAVE_APPROVED`, `LEAVE_REJECTED`, `DAY_CLOSED`, `IMPORT_COMPLETED`.

![Observer class diagram](diagrams/observer-class.png)

## 8.2 Why "after commit"

If a check-in fails (for example a duplicate), its transaction rolls back. Sending "Employee X checked in" before the
commit would announce something that never happened. `publish()` therefore registers the delivery with Spring's
`TransactionSynchronization.afterCommit`; outside a transaction it delivers immediately. Test OBS-02 checks both
cases: nothing is delivered after a rollback, and the event is delivered once, after the commit.

## 8.3 Who is told what

| Event | Employee | Dept manager | HR | Management / IT | Dashboards (SSE) | TCP HR client |
|---|:-:|:-:|:-:|:-:|:-:|:-:|
| Check-in / check-out | | | | | ✓ | ✓ |
| Late arrival / early departure | | ✓ | | | ✓ | ✓ |
| Absence | | ✓ | | | ✓ | ✓ |
| Missing check-out | ✓ | ✓ | ✓ | | ✓ | ✓ |
| Repeated lateness (3 in a month) | | ✓ | ✓ | | | ✓ |
| Correction submitted | | | ✓ | | | ✓ |
| Correction approved / rejected | ✓ | | | | | ✓ |
| Record corrected directly by HR | ✓ | | | | ✓ | ✓ |
| Check-in refused (workstation/network) | | | ✓ | | ✓ | ✓ |
| Day closed | | | HR manager | management | | ✓ |
| Import completed | | | HR manager | management, IT | | ✓ |
| Leave request submitted | | | ✓ | | | ✓ |
| Leave approved | ✓ | ✓ | | | | ✓ |
| Leave rejected | ✓ | | | | | ✓ |

A TCP subscriber receives every event of its scope (all departments for HR and management, its own department for
a department manager).

HR is not notified of each single late arrival (about 50 a day in the dataset): the department manager is, and HR
receives the repeated-lateness alerts. This avoids notification fatigue.

## 8.4 Demonstration

1. Start `HRNotificationClient` and sign in with an HR account; it sends `SUBSCRIBE`.
2. An employee checks in late from a registered workstation in the web application.
3. The client prints, within a second:

```text
[2026-12-11 21:32] CHECK_IN           E0044 Employee_044 (Information Technology)
    Checked in at 21:32 (452 min late)
[2026-12-11 21:32] LATE_ARRIVAL       E0044 Employee_044 (Information Technology)
    Arrived at 21:32, 452 min after the scheduled 14:00
```
