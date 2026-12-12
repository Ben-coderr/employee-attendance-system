# 14. Team responsibilities (proposed allocation)

Abdenour Benkorich is the project manager (confirmed). The allocation of the technical parts below is a
**proposal** to be confirmed by the team. Detailed instructions per member: [team/](team/PLAN.md).

## 14.1 Ownership by folder

| Member | Part | Main folders / files | Course work defended |
|---|---|---|---|
| Abdenour Benkorich | Project management, requirements, integration, final report | `docs/01..05`, `docs/13`, `docs/14`, `docs/project/` | TD0, TD1, TP2, TP4 |
| Mohamed Bessafi | Backend: security, attendance rules, corrections, REST API | `backend/.../security`, `attendance`, `correction`, `config`, `common` | TD1 (requirements → code) |
| Youcef Belkalai | Frontend: all pages, design, user manual | `frontend/`, `docs/16-user-manual.md` | UI, usability |
| Abdelkrim Fatis | Database, Excel import, data quality, reports | `backend/src/main/resources/db/migration`, `importer`, `report`, `dashboard`, `database/`, `docs/09`, `docs/11`, `docs/12` | TP5 |
| Abderrahman Belkhoudia | Communication: TCP server and clients, Observer, notifications; testing (QA lead) | `backend/.../socket`, `observer`, `notification`, `tcp-clients/`, `backend/src/test`, `docs/07`, `docs/08`, `docs/testing` | TP6, TP7 |

## 14.2 RACI

R = responsible, A = accountable, C = consulted, I = informed.

| Activity | Abdenour | Mohamed | Youcef | Abdelkrim | Abderrahman |
|---|:-:|:-:|:-:|:-:|:-:|
| Requirements and traceability | A/R | C | C | C | C |
| Planning, risks, follow-up | A/R | I | I | I | I |
| Security and attendance rules | A | R | C | C | C |
| User interface | A | C | R | I | C |
| Database, import, reports | A | C | C | R | I |
| TCP, Observer, notifications | A | C | I | I | R |
| Tests and test report | A | C | C | C | R |
| Installation on the LAN | A | C | I | R | C |
| User training | A | I | R | C | I |
| Final presentation | A/R | R | R | R | R |
