# Team plan - from the prototype to the go-live decision

| Member | Role | Personal file |
|---|---|---|
| **Abdenour Benkorich** | Project manager, requirements, integration, final report | [01_Abdenour_Benkorich_PM.md](01_Abdenour_Benkorich_PM.md) |
| **Mohamed Bessafi** | Backend: security, attendance rules, corrections, REST API | [02_Mohamed_Bessafi_Backend.md](02_Mohamed_Bessafi_Backend.md) |
| **Youcef Belkalai** | Frontend (React), user manual, training | [03_Youcef_Belkalai_Frontend.md](03_Youcef_Belkalai_Frontend.md) |
| **Abdelkrim Fatis** | Database, Excel import, data quality, reports, installation | [04_Abdelkrim_Fatis_Database_Data.md](04_Abdelkrim_Fatis_Database_Data.md) |
| **Abderrahman Belkhoudia** | TCP sockets, Observer, notifications, tests (QA) | [05_Abderrahman_Belkhoudia_Communication_QA.md](05_Abderrahman_Belkhoudia_Communication_QA.md) |

The PM role is decided; the technical split is a **proposal** to confirm at the next team meeting.

## Honest starting point

The whole system already exists and works (backend, database, import, TCP, Observer, 82 passing tests; the frontend
is complete). It was produced with an AI assistant. That is not a finished project for the course: **each of us
must be able to open our files, explain every class, change something and show it working**. The plan below is built
for that.

## Calendar (details in [13-project-plan](../13-project-plan.md))

| Dates | What | Who |
|---|---|---|
| Sat 12 - Sun 13 Dec | Everybody installs the project (installation guide) and runs it | all |
| Mon 14 Dec | Kick-off meeting: confirm the allocation, read the personal file | all, chaired by Abdenour |
| 14 - 16 Dec | Walkthrough of your own part, review checklist, small change + test | each owner |
| 17 - 18 Dec | Integration test on two computers of the LAN | Abderrahman (all join) |
| 18 Dec | Documentation frozen (each owner has reviewed their chapters) | Abdenour |
| 21 - 24 Dec | Pilot with one department | Abdelkrim (all support) |
| 24 - 28 Dec | Fixes from the pilot / user training | Mohamed / Youcef |
| 28 - 29 Dec | Presentation rehearsal: each member presents and answers questions on their part | all |
| 30 Dec | Final presentation and go-live decision | all |

## Rules of the team

1. A part is "owned" when its owner can explain it without notes and has made at least one change with a test.
2. Every change goes through the tests: `cd backend && mvn test` must stay green (82/82 or more).
3. One short stand-up message per day in the group: done yesterday / today / blocked.
4. Problems that touch the critical path (T02, T06, T07, T08, T10) go to Abdenour the same day.

## Presentation split (about 20 minutes)

| Part | Speaker | Demo |
|---|---|---|
| Problem, Ishikawa, decision matrix, SRS, plan | Abdenour | slides, Gantt in GanttProject |
| Architecture, security, attendance rules, corrections | Mohamed | check-in refused / accepted, late arrival, correction approved |
| User interface tour per role | Youcef | employee → manager → HR → management |
| Database, rules R1-R8, import and data quality, reports | Abdelkrim | import page, trigger refusing an UPDATE, Excel/PDF export |
| TCP server and clients, Observer, tests | Abderrahman | HR client receiving a live check-in, `mvn test` |
