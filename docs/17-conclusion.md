# 17. Conclusion

## 17.1 Results against the objectives

| Objective | Result |
|---|---|
| Reliable capture with server time, from company computers only | Done: check-in/out with workstation and network checks, refusals audited (WS-01..04) |
| Lateness per employee schedule, missing check-outs, absences | Done: to-the-minute rules, overnight shifts, day closing after shift + 120 min (ATT-01..10) |
| Planned leave (TD1 template F1) | Done: leave requests with HR approval; approved days are not absences (LEAVE-01..03) |
| Traced corrections | Done: requests, HR review, history of old/new values, append-only audit with hash chain (COR-*, DB-05/06) |
| Dashboards and reports, Excel/PDF | Done: company/department/employee indicators, exports (REP-*) |
| Real-time information | Done: web notifications, live dashboards (SSE), TCP HR client through the Observer pattern (TCP-06, OBS-02) |
| Use of the course dataset | Done: 240 employees and 5 214 records imported with 0 errors; blanks preserved; hidden lateness made visible |
| Security and privacy | Done: BCrypt, lockout, CSRF, role checks on the server, AES-256-GCM for personal data, no cloud |
| Before 1 January 2027 | On track: prototype 11 Dec, pilot 21-24 Dec, go-live decision 30 Dec |

## 17.2 Limitations (honest)

- The browser screens are tested by hand only (no automated UI tests). Time fields use the browser's own time picker, which may show 12-hour AM/PM on some systems.
- No load test yet with 237 simultaneous users (planned as T04).
- HTTPS and backups must be configured on the company server at deployment.
- The registered-workstation model proves *where* the check-in was made, not *who* sat at the keyboard: an employee
  could still give their password to a colleague. Personal accounts, audit and manager follow-up reduce this risk;
  the optional QR + phone mode or biometrics would remove it, at the cost of extra devices.
- One site and one time zone; no leave balances (days left per year), public-holiday calendar or payroll interface.
- The dataset is synthetic: the indicators illustrate the system, they say nothing about real employees, and
  transport/commute differences are not causes.

## 17.3 Future work

1. Optional QR code + phone check-in for sites without shared PCs (prototype in [`prototypes/qr-phone-checkin`](../prototypes/qr-phone-checkin/)).
2. Public-holiday calendar and leave balances per employee (leave requests themselves are done).
3. Payroll export once missing check-outs are corrected.
4. Automated browser tests and a load test in the continuous integration.
5. Multi-site support (several networks and time zones).

## 17.4 What the team learned

Requirements written as testable acceptance criteria made it possible to prove each feature with an automated
test; putting the business rules in the database (constraints, triggers) as well as in the code protects the data
even from mistakes outside the application; and a schedule with an explicit critical path shows that the remaining
risk is not the code but the people: each member owning and defending a part, and the pilot on the real network.
