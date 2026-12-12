## Manual end-to-end checks (running server, real dataset)

Performed on 11 December 2026 against the packaged application (`attendance-system.jar`) and a local MySQL 8 server,
with the demo accounts, using `curl` and the two TCP client programs.

| ID | Check | Expected | Actual | Status |
|---|---|---|---|---|
| MAN-01 | First start on an empty database | Flyway creates the schema, the dataset is imported, accounts are created | 12 departments, 4 schedules, 240 employees, 5214 records; 0 errors, 4 warnings (undocumented columns); 239 accounts | ✅ PASS |
| MAN-02 | Employee check-in without a registered workstation | Refused, audited, HR alerted | `403 WORKSTATION_REQUIRED`, audit `CHECKIN_REJECTED`, HR notification | ✅ PASS |
| MAN-03 | IT registers the computer, employee checks in/out | Record created with server time, lateness and early departure computed | Check-in 452 min late (14:00 shift), check-out 33 min early | ✅ PASS |
| MAN-04 | Correction request → HR approval | Record corrected, history kept, employee notified; second reviewer refused | `APPROVED`, history old/new values, `409 ALREADY_PROCESSED` for the second reviewer | ✅ PASS |
| MAN-05 | Direct `UPDATE` of times / audit rows in MySQL | Refused by triggers | `CORRECTION_REQUIRED`, `AUDIT_APPEND_ONLY` | ✅ PASS |
| MAN-06 | Monthly report export | Valid Excel and PDF files | 30 KB `.xlsx` (OOXML), 10-page PDF | ✅ PASS |
| MAN-07 | Re-import of the same workbook | Refused unless forced; forced re-import changes nothing | `409 DUPLICATE_IMPORT`; forced: 0 new, 5213 unchanged | ✅ PASS |
| MAN-08 | `AttendanceSocketClient` (TP6) | Lookup by ID or name, statistics, errors | Correct results from the database, `NOT_FOUND` for E9999 | ✅ PASS |
| MAN-09 | `HRNotificationClient` (TP7) | Receives check-in, late arrival and correction events live | 3 notifications received within a second | ✅ PASS |
| MAN-10 | Web UI as employee (e0001) | Dashboard explains why check-in is blocked; correction request form; 403/404 pages; bell shows HR decision | As expected (screenshots 02-08, 46) | ✅ PASS |
| MAN-11 | Web UI as HR manager | Dashboard 14 Oct = present 230, late 48, absent 7, missing 3; Late filter = 48 rows; approval corrects the record with history; .xlsx export; audit verify intact; settings read-only | As expected (screenshots 09-27) | ✅ PASS |
| MAN-12 | Web UI as IT admin | Create user (temporary password shown once), forced password change at first login, workstations, import history and issues, edit a setting | As expected (screenshots 28-36) | ✅ PASS |
| MAN-13 | Web UI as department manager, HR assistant, management | Manager sees only their department, corrections read-only, audit 403; assistant settings 403; management reports | As expected (screenshots 37-45) | ✅ PASS |
| MAN-14 | Web UI on a phone (390 px) | Menu and dashboard usable | As expected (screenshots 47-48) | ✅ PASS |
| MAN-15 | Leave from the UI: employee fills the form (type, range picker, reason), HR lists and reviews it | Request saved as PENDING, HR sees it with a badge count and gets a notification | As expected (screenshots 49-52) | ✅ PASS |
| MAN-16 | Phone install files: `/manifest.json` and icons served, linked from the page | 200 with the right content types | As expected; install on a real phone **not tested** (needs HTTPS on Android) | ✅ PASS (partial) |

## Defects found by testing and fixed

| Defect | Found by | Fix |
|---|---|---|
| Audit trigger locked its own table (MySQL error 1442), first import failed | First start | Chain head kept in a separate one-row table `audit_chain_head` |
| Import crashed on absent rows (null worked time) | First start | Null check; import is transactional, so nothing had been written |
| Weak `APP_ADMIN_PASSWORD` stopped the whole server | First start | Rejected password is logged and the account is not created |
| Absences would be recorded for the go-live morning | Manual review | No absence on the go-live day |
| A deactivated user's open session could still call `/api/auth/me` | AUTH-08 | Account status checked on every API call except login/CSRF/logout |
| Company overview without a period returned 500 (SQL text block without a space) | PERM-06 / REP-04 | Fixed query; regression test added |
| Rates shown as `5081.0` instead of `5081` | Manual check | Whole numbers returned as integers |
| Unit test UT-10 failed about 1 run in 4: it changed a Base64 character that only held padding bits | Repeated test runs | Test now flips a real byte of the ciphertext (the encryption itself was correct) |
| The built UI did not load from the jar: `/assets/*.js` and `.css` were answered with index.html (wrong MIME type) | First use in a browser on port 8080 | Page-route rule no longer matches `/assets/...`; tests WEB-01/02 added |
| Employee IDs could be created in any form (e.g. `X12`), contrary to the documented encoding | Report review | Creation enforces `E` + 4 digits; import warns `ID_FORMAT`; test ENC-01 |
| Paged responses lacked `totalPages` | UI testing | Field serialized |
| "My day" showed a shift time on a weekend | UI testing | No shift returned on a day off without a record |
| About 1 page reload in 6 stalled up to 60 s (live-update connection kept open) | UI testing | Connection closed when the page unloads; 16 reloads without stall |
| Status badges cut, chart labels overlapping, mobile buttons cut, 2 console errors | UI testing | Layout fixes; no console error left |

## Not covered yet (honest status)

- Load/performance test with many simultaneous users (planned before go-live).
- Browser (UI) tests are manual; see the user manual screenshots.
- HTTPS and the production network rules are configured at deployment, not in the test environment.
