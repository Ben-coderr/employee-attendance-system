# 3. Brainstorming and decision matrix (TP2)

## 3.1 How the session was run

- **Question**: *Why is employee attendance management slow, unreliable and hard to control, and what could fix it?*
- **Roles** (proposed): Abdenour Benkorich - facilitator (keeps the question in focus), Youcef Belkalai - recorder
  (writes every idea on the board), Abderrahman Belkhoudia - timekeeper (2 minutes per speaking turn).
- **Rules**: two rounds of idea generation, one turn per member per round, no criticism or evaluation during
  generation; ideas are then grouped into the four themes of TP2 (People, Process, Technology, Information) and each
  idea is marked as a **cause** of the problem or a possible **solution**.

> The board below assigns each idea to the member who proposed it. This allocation is a reconstruction prepared for
> the report: **each member must confirm or replace "their" ideas** before the report is submitted.

![Brainstorming board](diagrams/brainstorming-board.png)

### 3.1.1 Ideas by team member (two rounds)

| Round | Member | Theme | Cause / solution | Idea |
|---:|---|---|---|---|
| 1 | Abdenour Benkorich | Process | Cause | Paper / Excel sheets consolidated by hand at month end |
| 1 | Abdenour Benkorich | Information | Solution | Dashboards per role (HR, manager, management) |
| 1 | Mohamed Bessafi | Technology | Solution | Web application on the company LAN (3-tier) |
| 1 | Mohamed Bessafi | People | Cause | Proxy check-in: a colleague signs for an absent employee |
| 1 | Youcef Belkalai | People | Solution | Simple one-click check-in / check-out screen |
| 1 | Youcef Belkalai | Information | Cause | Employees cannot see their own attendance |
| 1 | Abdelkrim Fatis | Information | Cause | Missing times recorded as 0 or guessed |
| 1 | Abdelkrim Fatis | Technology | Solution | Central MySQL database with integrity rules |
| 1 | Abderrahman Belkhoudia | Technology | Solution | Real-time notifications to HR (Observer pattern) |
| 1 | Abderrahman Belkhoudia | Process | Cause | Forgotten check-outs discovered weeks later |
| 2 | Abdenour Benkorich | Process | Solution | Written lateness policy: per schedule, configurable grace |
| 2 | Abdenour Benkorich | People | Cause | Managers learn about lateness too late to act |
| 2 | Mohamed Bessafi | Technology | Solution | Check-in only from registered office PCs on the company network |
| 2 | Mohamed Bessafi | Process | Solution | Corrections reviewed by HR, never by the requester |
| 2 | Youcef Belkalai | Technology | Solution | QR code + phone as optional strong mode |
| 2 | Youcef Belkalai | People | Solution | Short training session before go-live |
| 2 | Abdelkrim Fatis | Information | Solution | Excel import with a data-quality report |
| 2 | Abdelkrim Fatis | Process | Cause | Corrections made without any trace |
| 2 | Abderrahman Belkhoudia | Technology | Solution | Biometric / RFID terminal at the entrance |
| 2 | Abderrahman Belkhoudia | Process | Solution | Append-only audit log of every change |

### 3.1.2 Ideas by theme: causes and solutions

| Theme | Causes | Solutions |
|---|---|---|
| People | Managers learn about lateness too late to act<br>Proxy check-in: a colleague signs for an absent employee | Simple one-click check-in / check-out screen<br>Short training session before go-live |
| Process | Paper / Excel sheets consolidated by hand at month end<br>Corrections made without any trace<br>Forgotten check-outs discovered weeks later | Written lateness policy: per schedule, configurable grace<br>Corrections reviewed by HR, never by the requester<br>Append-only audit log of every change |
| Technology | - | Web application on the company LAN (3-tier)<br>Check-in only from registered office PCs on the company network<br>QR code + phone as optional strong mode<br>Central MySQL database with integrity rules<br>Real-time notifications to HR (Observer pattern)<br>Biometric / RFID terminal at the entrance |
| Information | Employees cannot see their own attendance<br>Missing times recorded as 0 or guessed | Dashboards per role (HR, manager, management)<br>Excel import with a data-quality report |

### 3.1.3 Contribution per member

| Member | Ideas | Causes | Solutions |
|---|---:|---:|---:|
| Abdenour Benkorich | 4 | 2 | 2 |
| Mohamed Bessafi | 4 | 1 | 3 |
| Youcef Belkalai | 4 | 1 | 3 |
| Abdelkrim Fatis | 4 | 2 | 2 |
| Abderrahman Belkhoudia | 4 | 1 | 3 |

### 3.1.4 Solutions derived while grouping

Grouping the board produced a few combined solutions that complete the list evaluated below:

| Theme | Derived solution | Comes from |
|---|---|---|
| People | Personal account for every employee, role-based access | proxy check-in + dashboards per role |
| People | Department manager notified of each late arrival | managers learn too late + real-time notifications |
| Process | Automatic closing of the day (absences, missing check-outs) | forgotten check-outs discovered late |
| Information | Monthly reports exported to Excel / PDF | manual month-end consolidation |
| Information | Repeated-lateness alerts | managers learn too late |

## 3.2 Decision matrix (evaluation of the solutions)

Scores 1 (worst) to 5 (best). **Cost** and **Time**: 5 = cheap / fast. Total out of 20.

| Solution | Impact | Cost | Feasibility | Time | Total | Rank | Decision |
|---|---:|---:|---:|---:|---:|---:|---|
| Web application (3-tier) | 5 | 5 | 5 | 4 | **19** | 1 | Kept |
| Centralized SQL database | 5 | 5 | 5 | 4 | **19** | 1 | Kept |
| Employee authentication (roles) | 5 | 5 | 5 | 4 | **19** | 1 | Kept |
| Automatic reports (Excel/PDF) | 4 | 5 | 5 | 4 | **18** | 4 | Kept |
| Correction requests + audit | 5 | 5 | 4 | 4 | **18** | 4 | Kept |
| Check-in from registered office PCs | 4 | 5 | 5 | 4 | **18** | 4 | Kept (main mode) |
| Real-time HR notifications | 4 | 5 | 4 | 4 | **17** | 7 | Kept |
| QR code + phone | 4 | 4 | 3 | 3 | 14 | 8 | Optional strong mode later (prototype in [`prototypes/qr-phone-checkin`](../prototypes/qr-phone-checkin/)) |
| Biometric / RFID terminal | 5 | 1 | 2 | 1 | 9 | 9 | Excluded (extra hardware, budget, delay) |

## 3.3 The three selected solutions

| | 1. Web application + central database (3-tier) | 2. Check-in from registered company PCs | 3. Correction workflow + audit |
|---|---|---|---|
| Why selected | Highest score (19/20); one place for rules and data; no installation on PCs | Proof of place with hardware the company already has; no cost | Errors are normal (forgotten check-outs); they must be fixed without losing trust |
| Problem solved | Manual consolidation, late information, no dashboards | Proxy check-in from home or by a colleague's account on any PC | Invented or untraceable times, disputes between HR and employees |
| Limitations | Needs a server and backups; HTTPS to configure | Proves *where*, not *who* (a password can be shared) | HR workload for reviews; 60-day window |
| Information still needed | Server capacity, IT policies (ports 8080/5000) | List of office PCs and network ranges; shared reception PCs | HR policy: who may approve, deadline for requests |

## 3.4 Justification of the hybrid check-in

- A web check-in from **any** computer would let an employee check in from home: the time would be true, the
  presence would not. Accepting check-in only from **registered company workstations** on the **company network**
  ties the record to the place, with hardware already present.
- Each registered computer receives a random token stored in an HttpOnly cookie; the server keeps only its SHA-256
  hash. A workstation can be assigned to one employee (personal PC) or shared (reception PC), and the IT
  administrator can deactivate it at any time. Every refusal is audited and reported to HR.
- QR code + phone gives stronger proof of presence but needs company-managed phones or personal phones
  (conflict with "no additional hardware" and privacy). It stays an optional mode for a later version.
- Biometrics/RFID are excluded by the constraints (hardware, cost, time before 1 Jan 2027).
