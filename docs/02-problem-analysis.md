# 2. Problem analysis (TD0)

## 2.1 Main problem

> **Attendance is recorded manually and can be falsified, so HR cannot trust the data, reports are late and
> decisions about lateness and absence are taken without evidence.**

## 2.2 Symptoms (observed)

| Symptom | Evidence |
|---|---|
| Lateness is frequent and not followed up | 1 030 "Late" days (19.8 %), plus 19 late days hidden under "Missing departure" |
| Employees forget to check out | 86 "Missing departure" days: worked time unknown |
| Absences are discovered late | 133 absence days, known only after manual consolidation |
| Anybody can clock in for a colleague | `attendance_code_demo` is a predictable plain-text code (DEMO-0001...) |
| Nobody knows who changed a record | `is_corrected` is always "No" and there is no change history |
| Reports take days | Spreadsheets consolidated by hand each month |

## 2.3 Possible causes - Ishikawa diagram

![Ishikawa](diagrams/ishikawa.png)

| Branch | Causes | Answer of the system |
|---|---|---|
| People | Forgotten check-outs, shared codes, rules unknown, no manager follow-up | Missing check-out detection, personal accounts, notifications to managers |
| Methods / process | Paper and Excel, manual consolidation, no correction workflow | Central database, correction requests reviewed by HR |
| Technology | No database, no authentication, plain-text codes, no alerts | MySQL, Spring Security, BCrypt, AES-256, Observer notifications |
| Equipment | No terminal, shared PCs, no budget for biometrics | Registered company workstations (no new hardware) |
| Environment | Several shifts, 12 departments; commute/transport *only as a hypothesis* | Lateness per employee schedule; transport shown descriptively, never as a cause |
| Management | No lateness policy, no KPIs, no audit | Written policy (grace 0 min, configurable), dashboards, audit hash chain |

The dataset is synthetic. Differences by transport mode or commute distance (for example 22.6 % late days by
public transport vs 16.2 % by private car) are **hypotheses** to check on real data after go-live, not proven causes.

## 2.4 Stakeholders

| Id | Stakeholder | Need | Influence |
|---|---|---|---|
| A | Employees (237 active) | Fast check-in, see their own record, ask for a correction | High (daily users) |
| B | Department managers (11) | Know who is late/absent in their team, today | Medium |
| C | HR (manager, assistants, officers) | Reliable data, corrections with proof, monthly reports | High |
| D | Company management | Global indicators, trends, exportable reports | High (sponsor) |
| E | IT department | Accounts, security, workstations, backups, no cloud | High (operator) |
| F | Project team (5 students) and the teacher | Deliver on time, defend each part | - |
