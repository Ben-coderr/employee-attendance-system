# 10. UML diagrams

All diagrams are drawn by `docs/_build/diagrams.py` from the implemented code; regenerate them after a change.

## 10.1 Use case diagram

![Use cases](diagrams/use-case.png)

### Actors

| Actor | Description |
|---|---|
| Employee | Checks in and out, consults own attendance, requests corrections |
| Department manager | An employee who also follows their department (dashboard, reports, notifications) |
| HR manager / HR assistant | Review corrections, correct records, manage employees (HR manager), reports, audit |
| Management | Company-wide dashboards and reports |
| IT administrator | Accounts, workstations, Excel import, settings, audit |
| HR TCP client | Java console program that subscribes to live events (TP6/TP7) |
| Clock (system) | Triggers the daily closing of the day |

### Main use cases described

**UC-01 Check in**

| | |
|---|---|
| Actor | Employee |
| Pre-conditions | Signed in; active employee; browser of a registered, active company workstation; company network; working day; inside the check-in window (from 2 h before the shift to its end) |
| Main flow | 1. Employee opens *My day*. 2. Clicks **Check in**. 3. System verifies workstation and network. 4. System records the **server time**, computes lateness against the employee's schedule. 5. System confirms ("Checked in at 08:44, 14 min late"). 6. Manager is notified if late (Observer). |
| Alternatives | 3a. Unregistered / other person's / deactivated PC or outside network → refused, audited, HR notified. 4a. Already checked in → refused (`ALREADY_CHECKED_IN`). |
| Post-condition | One attendance record for the employee and the shift (R7) |
| Requirements / tests | FR-10, FR-11, FR-13, FR-14, FR-16; tests WS-01..04, ATT-01..03 |

**UC-02 Check out**

| | |
|---|---|
| Actor | Employee |
| Pre-conditions | Checked in for the current shift, not yet checked out; registered workstation |
| Main flow | 1. Clicks **Check out**. 2. System records the server time, computes early departure and worked minutes. 3. Status becomes Present / Late. |
| Alternatives | 1a. No check-in → refused. 1b. Employee forgets → 2 h after the shift the day is closed as *Missing check-out*; employee and manager are notified. |
| Requirements / tests | FR-12, FR-13, FR-18; tests ATT-04..07 |

**UC-03 Request a correction**

| | |
|---|---|
| Actor | Employee |
| Pre-conditions | Day within the last 60 days; no other pending request for that day |
| Main flow | 1. Opens *My requests* → **New request**. 2. Chooses the day, enters the correct times and a reason (≥ 10 characters). 3. System stores the request as PENDING and notifies HR. |
| Alternatives | 2a. Missing reason / times not after arrival → form error. 3a. Duplicate pending request → refused. Employee may cancel while PENDING. |
| Requirements / tests | FR-20, FR-25; tests COR-02..04 |

**UC-04 Review a correction request**

| | |
|---|---|
| Actor | HR manager or HR assistant |
| Pre-conditions | Request PENDING; reviewer is not the requester |
| Main flow | 1. Opens *Corrections*. 2. Compares current and requested times. 3. Approves (optionally adjusting times) or rejects with a comment. 4. System updates the record, writes the history row (old/new values, who, why) and the audit entry in one transaction. 5. Employee is notified. |
| Alternatives | 3a. Another reviewer decided first → `409`, page refreshed (optimistic locking). 3b. Own request → refused. |
| Requirements / tests | FR-21..24; tests COR-01, COR-05..07, DB-05 |

**UC-05 Import the Excel dataset**

| | |
|---|---|
| Actor | IT administrator |
| Main flow | 1. Uploads the workbook. 2. System checks the file hash, sheets, columns, IDs, keys, formats and consistency. 3. Writes everything in one transaction. 4. Shows counts and issues. |
| Alternatives | 2a. Same file already imported → refused unless *force*. 2b. Missing sheets → REJECTED, nothing written. |
| Requirements / tests | FR-42..44; tests IMP-01..06 |

**UC-06 Subscribe to live events (TCP)**

| | |
|---|---|
| Actor | HR TCP client |
| Main flow | 1. Connects to port 5000. 2. `AUTH` with an HR/manager/management account. 3. `SUBSCRIBE`. 4. Receives a `NOTIFICATION` line for each event of its scope until `QUIT`. |
| Alternatives | 2a. Wrong password → error, lockout rules apply. 3a. Employee account → `OUT_OF_SCOPE`. |
| Requirements / tests | FR-36, FR-37; tests TCP-01..06 |

### UC-07 Request leave (TD1 template F1)

| | |
|---|---|
| Actors | Employee (primary), HR assistant / HR manager, department manager (informed) |
| Precondition | Signed in with an employee profile |
| Main flow | 1. The employee opens *My leave* and chooses type, first and last day, optional reason. 2. The system checks the rules (future period, ≤ 60 days, working days, no overlap) and stores a PENDING request. 3. HR is notified. 4. An HR user approves or rejects with a comment. 5. The employee is notified; on approval the department manager too. 6. On the leave days the day close records no absence. |
| Alternatives | 2a. Rule broken → clear message, nothing stored. 4a. Same request processed by two HR users → the second gets `409`. 4b. HR user's own leave → refused. 5a. The employee cancels a pending leave or an approved one that has not started. |
| Requirements / tests | FR-48..FR-52; tests LEAVE-01..03 |

## 10.2 Domain class diagram (TP5)

Business view: one class per concept of the problem, with attributes, main operations and the multiplicities that
give the database rules R1-R8.

![Domain classes](diagrams/domain-class-diagram.png)

| Association | Multiplicity | Rule |
|---|---|---|
| Department - Employee | 1 - 0..* | R2 |
| WorkSchedule - Employee | 1 - 0..* | R3 |
| Employee - AttendanceRecord | 1 - 0..* | R4, R5 |
| Employee - UserAccount | 0..1 - 0..1 | one login per employee at most |
| AttendanceRecord - CorrectionRequest | 1 - 0..* | |
| AttendanceRecord - AttendanceCorrection | 1 - 0..* | R8 (each correction has an author) |
| CorrectionRequest - AttendanceCorrection | 0..1 - 0..* | a correction may come from a request or be direct |
| Workstation - AttendanceRecord | 0..1 - 0..* | check-in / check-out place |
| UserAccount - Notification | 1 - 0..* | |

## 10.3 Class diagram (implementation, backend)

![Classes](diagrams/class-diagram.png)

Controllers receive HTTP requests and validate input; services hold the rules and transactions;
`AttendanceCalculator` is a pure function library (easy to unit-test); `AttendanceEventPublisher` is the Subject of the
Observer pattern (see [08](08-observer-pattern.md) for its own class diagram).

## 10.4 Sequence diagrams

### Check-in from a registered workstation

![Check-in](diagrams/seq-checkin.png)

### Correction request and HR approval

![Correction](diagrams/seq-correction.png)

### Excel import

![Import](diagrams/seq-import.png)

## 10.5 Other diagrams

- Entity-relationship diagram: [09](09-database.md)
- Communication diagram: [06](06-architecture.md)
- Observer pattern: [08](08-observer-pattern.md)
