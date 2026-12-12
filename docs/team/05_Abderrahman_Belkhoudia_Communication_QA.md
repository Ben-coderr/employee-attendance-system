# Abderrahman Belkhoudia - Communication (TCP, Observer, notifications) and tests

## Mission
Own TP6 and TP7 (TCP server on port 5000, Java clients, Observer pattern, notifications) and the quality of the
whole system: tests, test report, load test, integration test on the LAN (T06).

## You own
- `backend/.../socket/*` (AttendanceSocketServer, SocketSubscriber), `observer/*`, `notification/*`
- `tcp-clients/` (AttendanceSocketClient, HRNotificationClient)
- `backend/src/test/` (79 tests), `docs/testing/test-report.md`, `docs/_build/test_report.py`
- `docs/07-communication-protocols.md`, `docs/08-observer-pattern.md`

## Understand well
- The text protocol (HELP, PING, AUTH, LOOKUP, TODAY, STATS, SUBSCRIBE, QUIT), one thread per client, 50 clients
  max, idle timeout, scope rules.
- Subject / Observer / `update()`: who attaches, who is notified of what (table in chapter 8), and why events are
  delivered only after the transaction commits.
- SSE for the browser vs TCP for the console client; TCP vs RMI vs REST.
- How the integration tests work: Spring context + MySQL test database cleaned by Flyway + real dataset + controllable
  clock (`MutableClock`) + MockMvc with real login and CSRF.

## Tasks
| Id | Task | Dates |
|---|---|---|
| T04 | Read the classes above, run `CommunicationIT`; run both clients against the server | 14-15 Dec |
| T04 | Load test: script 237 check-ins in a few minutes (and 50 TCP clients), measure response times | 15-16 Dec |
| T06 | Integration test on two computers of the LAN: server on one, browser and TCP clients on the other | 17-18 Dec |
| - | Keep the test report up to date after each fix (`mvn test` + `python3 docs/_build/test_report.py`) | until 30 Dec |

## Demo you present
HR client subscribed; an employee checks in late in the browser; the client prints the events within a second.
Then `mvn test`: 82 tests green, and the test report.

## Definition of done
- [ ] Can explain the protocol and the Observer classes without notes
- [ ] Load test done, results added to the test report (NFR-08, NFR-09)
- [ ] Integration test on two machines done
- [ ] Test report regenerated after the last fix
