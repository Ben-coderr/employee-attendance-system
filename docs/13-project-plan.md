# 13. Project plan (TP4)

## 13.1 Where we are

**Milestone M0 (11 December 2026): working prototype.** Backend, database, Excel import, TCP server and clients,
Observer notifications and 76 automated tests (82 since 12 Dec, with leave requests) are in place; the React frontend covers every page for the six roles. The code was
produced with the help of an AI assistant, so the remaining plan is about **ownership** (each member understands,
tests and can defend a part), a **pilot on the company network**, and the **go-live decision** before the deadline of
**1 January 2027**.

## 13.2 Governance: project owner and project team

| Side | Who | Role |
|---|---|---|
| **MOA** - project owner (*maîtrise d'ouvrage*) | Company management and the HR manager | Express the need, decide the attendance policy (grace, correction rules), validate the SRS, accept the system at the go-live decision |
| **MOE** - project team (*maîtrise d'œuvre*) | The 5-member team, project manager Abdenour Benkorich | Analyse, design, build, test, deploy, document |
| Key users | Department managers, HR assistants, IT administrator, one pilot department | Test during the pilot, give feedback, receive training |
| Academic reviewer | Course teacher | Evaluates the report, the application and the presentation |

**Project vs operation**: the project (temporary, unique) delivers the system, its data migration and the trained
users before 1 January 2027. The operation (continuous) starts after go-live: daily check-ins, HR reviews, monthly
reports, backups - run by HR and IT, not by the project team.

## 13.3 Work breakdown structure

![WBS](diagrams/wbs.png)

Work packages of the whole project (whole-project view; the dated plan in 13.6 covers only the remaining packages
after the prototype milestone):

| WBS | Package | Main deliverables | Status |
|---|---|---|---|
| 1 | Initiation (TD0) | Problem, Ishikawa, stakeholders, SMART objective | Done |
| 2 | Requirements (TD1, TP2) | Stakeholder forms, brainstorming, decision matrix, SRS, use cases | Done |
| 3 | Planning (TP4) | WBS, estimates, Gantt, resources, risks, budget | Done |
| 4 | Design (TP5, TP6) | Architecture, UML, database, ID encoding, protocols | Done |
| 5 | Build | Backend, frontend, import, TCP server/clients, Observer | Done (prototype) |
| 6 | Test | Unit, integration, manual UI tests done; load test and LAN test remaining | In progress |
| 7 | Deploy and close | Pilot, training, report, presentation, go-live decision | Remaining |

## 13.4 Effort estimation (PERT)

Three-point estimates per work package, in person-days: O optimistic, M most likely, P pessimistic;
expected E = (O + 4M + P) / 6, standard deviation σ = (P - O) / 6. These are **estimates made by the team**, not
measured times (effort before the prototype milestone was not tracked).

| WBS | Package | O | M | P | E | σ |
|---|---|---:|---:|---:|---:|---:|
| 1 | Initiation | 2 | 3 | 5 | 3.2 | 0.50 |
| 2 | Requirements | 4 | 6 | 9 | 6.2 | 0.83 |
| 3 | Planning | 2 | 3 | 5 | 3.2 | 0.50 |
| 4 | Design | 5 | 7 | 11 | 7.3 | 1.00 |
| 5 | Build | 18 | 25 | 40 | 26.3 | 3.67 |
| 6 | Test | 6 | 9 | 14 | 9.3 | 1.33 |
| 7 | Deploy and close | 8 | 11 | 16 | 11.3 | 1.33 |
| | **Total** | 45 | 64 | 100 | **66.8** | **4.38** |

Total σ = √(Σσ²) = √19.2 ≈ 4.4 person-days. With 90 % confidence the project needs at most
E + 1.28σ ≈ 72 person-days, i.e. about 14.5 working days for 5 people.

## 13.5 Budget and return on investment

**Costs** (assumption: internal cost of 3 000 DA per person-day for the team; to be replaced by the company's rate):

| Item | Amount (DA) | Note |
|---|---:|---|
| Team effort, 66.8 person-days × 3 000 | 200 400 | PERT expected effort |
| Contingency 10 % | 20 040 | covers the pessimistic side of the estimate |
| Server hardware | 0 | an existing company PC/server is reused |
| Software licences | 0 | Java, Spring Boot, React, MySQL Community, GanttProject: free and open source |
| Cloud / hosting | 0 | local hosting on the company network (constraint) |
| **Total investment** | **220 440** | |

**Yearly benefits and running costs** (assumptions to be validated with HR):

| Item | Amount (DA / year) | Assumption |
|---|---:|---|
| HR time saved on month-end consolidation | 144 000 | 24 h/month at 500 DA/h |
| HR and managers' time saved on disputes and corrections | 48 000 | 8 h/month at 500 DA/h |
| IT maintenance and backups | - 36 000 | 1 person-day/month at 3 000 DA |
| **Net yearly benefit** | **156 000** | |

Payback period = 220 440 / 156 000 ≈ **1.4 years (about 17 months)**.
Return on investment over 2 years = (2 × 156 000 - 220 440) / 220 440 ≈ **42 %**.
Benefits that are not counted because they are hard to price: fewer proxy check-ins, reliable data for payroll,
faster decisions by managers.

## 13.6 Task list and Gantt chart (remaining work)

| Id | Task | Start | Finish | Working days | Depends on | Owner (proposed) | Phase | Critical |
|---|---|---|---|---:|---|---|---|:-:|
| M0 | Working prototype + 76 passing tests | 11 Dec | 11 Dec | 0 | - | whole team | Build | ✓ |
| T01 | Frontend completion and UI review | 14 Dec | 15 Dec | 2 | M0 | Youcef Belkalai | Ownership | ✓ |
| T02 | Backend walkthrough: security, rules, corrections | 14 Dec | 16 Dec | 3 | M0 | Mohamed Bessafi | Ownership | ✓ |
| T03 | Database, import and data-quality review | 14 Dec | 15 Dec | 2 | M0 | Abdelkrim Fatis | Ownership | |
| T04 | TCP / Observer review, load test | 14 Dec | 16 Dec | 3 | M0 | Abderrahman Belkhoudia | Ownership | |
| T05 | Documentation review, final report | 14 Dec | 18 Dec | 5 | M0 | Abdenour Benkorich | Docs | |
| T06 | Integration test on two LAN computers | 17 Dec | 18 Dec | 2 | T01-T04 | Abderrahman Belkhoudia | Test | ✓ |
| T07 | Pilot on the company LAN (one department) | 21 Dec | 24 Dec | 4 | T06 | Abdelkrim Fatis (all help) | Pilot | ✓ |
| T08 | Fixes from the pilot | 24 Dec | 28 Dec | 3 | T07 | Mohamed Bessafi | Pilot | ✓ |
| T09 | User training (manual walkthrough) | 24 Dec | 28 Dec | 3 | T07 | Youcef Belkalai | Pilot | |
| T10 | Presentation rehearsal | 28 Dec | 29 Dec | 2 | T08, T09 | Abdenour Benkorich | Close | ✓ |
| T11 | Final presentation and go-live decision | 30 Dec | 30 Dec | 1 | T10 | Abdenour Benkorich | Close | ✓ |

![Gantt](diagrams/gantt.png)

The same plan is in GanttProject format: [`project/attendance-system.gan`](project/attendance-system.gan) (open it with
GanttProject 3; weekends are non-working days).

**Critical path**: M0 → T02 (3 days, the longest of the parallel reviews) → T06 → T07 → T08 → T10 → T11.
A delay on any of these tasks delays the go-live decision. Free float: T01, T03 and T04 (1 day before T06), T05
(until T10), T09 (none in practice: training must end before the rehearsal). Margin before the deadline: 31 December
(1 working day).

## 13.7 Resource allocation, workload and conflicts

![Resources](diagrams/resource-allocation.png)

| Member | Week of 14 Dec | Week of 21 Dec | Week of 28 Dec | Total task-days |
|---|---:|---:|---:|---:|
| Abdenour Benkorich (PM) | 5 | 0 (+ pilot support) | 3 | 8 |
| Mohamed Bessafi | 3 | 2 | 1 | 6 |
| Youcef Belkalai | 2 | 2 | 1 | 5 |
| Abdelkrim Fatis | 2 | 4 | 0 | 6 |
| Abderrahman Belkhoudia | 5 | 0 (+ pilot support) | 0 | 5 |

Conflicts found and how they were resolved:

| Conflict | Resolution |
|---|---|
| First draft: Abderrahman owned T04 (until 17 Dec) and T06 (17-18 Dec) → 6 task-days in a 5-day week, and T06 would start before T04 ends | T04 shortened to 14-16 Dec (load test scripted first); T06 starts 17 Dec |
| The pilot (T07) needs everyone on 21-24 Dec, but only Abdelkrim is the owner | Owner coordinates; others support half-days (PM and Abderrahman have no other task that week) |
| T08 fixes and T09 training in parallel, both depend on Mohamed's and Youcef's knowledge | Different owners; fixes frozen on 28 Dec so training uses the final version |
| PM has the highest load in week 1 (documentation) | Each member writes the documentation of their own part; PM only assembles |

## 13.8 Monitoring with earned value (EVM)

Budget at completion of the remaining work (BAC) = 30 task-days × 3 000 DA = 90 000 DA. Every Friday
(18 Dec, 24 Dec, 29 Dec) the project manager records for each task its percentage complete and the days actually
spent, then computes:

| Indicator | Formula | Meaning | Action if |
|---|---|---|---|
| PV (planned value) | budget of the work planned up to the status date (from the Gantt) | what should be done | - |
| EV (earned value) | Σ (% complete × task budget) | what is done | - |
| AC (actual cost) | days actually spent × 3 000 DA | what it cost | - |
| SV = EV - PV, SPI = EV / PV | schedule variance / index | ahead (> 1) or late (< 1) | SPI < 0.9: re-plan, move help to the critical path |
| CV = EV - AC, CPI = EV / AC | cost variance / index | efficient (> 1) or over budget (< 1) | CPI < 0.9: reduce scope of non-critical tasks |
| EAC = BAC / CPI | estimate at completion | expected final cost | EAC > BAC + 10 %: inform the MOA |

First status point (12 Dec 2026): milestone M0 reached; the remaining tasks start on 14 Dec, so PV = EV = AC = 0.

## 13.9 Risk register

| Risk | Probability | Impact | Mitigation | Owner |
|---|---|---|---|---|
| A member cannot explain their part at the presentation | Medium | High | T01-T05 walkthroughs, review checklist per member, rehearsal T10 | PM |
| Frontend not finished in time | Low | High | Backend complete and testable through the API; pages prioritised (check-in, dashboards, corrections first) | Youcef |
| Company network/firewall blocks port 8080 or 5000 | Medium | Medium | Ports configurable; reverse proxy on 443; ask IT early (T06) | Abderrahman |
| MySQL refuses triggers (binary logging) | Medium | High | `log_bin_trust_function_creators=1` documented in the installation guide | Abdelkrim |
| Employees check in from a non-registered PC | High (first days) | Low | Clear refusal message, HR alerted, IT registers PCs before the pilot | Abdelkrim |
| Data loss | Low | High | Daily `mysqldump`, records never deleted, audit chain | Abdelkrim |
| Personal data disclosure | Low | High | AES-256-GCM, HR-manager-only access, no cloud, audit | Mohamed |
| Deadline 1 Jan 2027 missed | Low | High | 1-day margin, critical path followed daily by the PM | PM |
