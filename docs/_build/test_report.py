"""Builds docs/testing/test-report.md from the JUnit (surefire) XML results.

Run after `mvn test` in backend/:  python3 docs/_build/test_report.py
"""
import datetime, glob, os, re, xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
REPORTS = os.path.join(ROOT, "backend", "target", "surefire-reports")
OUT = os.path.join(ROOT, "docs", "testing", "test-report.md")

AREAS = {
    "AttendanceCalculatorTest": "Unit: lateness / attendance rules",
    "SecurityUnitTest": "Unit: security (AES-256-GCM, passwords, roles)",
    "AuthIT": "Authentication & sessions",
    "AttendanceIT": "Check-in / check-out & workstation rules",
    "PermissionIT": "Role-based permissions",
    "CorrectionIT": "Correction workflow",
    "DatabaseIT": "Database rules (FK, unique, check, triggers, transactions)",
    "ImportIT": "Excel import",
    "CommunicationIT": "TCP socket server & Observer pattern",
    "ReportIT": "Dashboards, reports & exports",
    "OrganizationIT": "Employee ID encoding",
    "WebIT": "Web application delivery (React build)",
    "LeaveIT": "Leave requests",
}
ORDER = list(AREAS)

def source_names(cls):
    """DisplayName of each test method, read from the test source."""
    path = glob.glob(os.path.join(ROOT, "backend", "src", "test", "java", "**", cls + ".java"), recursive=True)
    names = {}
    if path:
        src = open(path[0], encoding="utf-8").read()
        for m in re.finditer(r'@DisplayName\("((?:[^"\\]|\\.)*)"\)\s*(?:@\w+\s*)*void (\w+)\(', src):
            names[m.group(2)] = m.group(1).replace('\\"', '"')
    return names

rows, total, failed, seconds = [], 0, 0, 0.0
for f in sorted(glob.glob(os.path.join(REPORTS, "TEST-*.xml"))):
    suite = ET.parse(f).getroot()
    cls = suite.get("name").split(".")[-1]
    names = source_names(cls)
    for case in suite.findall("testcase"):
        method = case.get("name").split("(")[0]
        label = names.get(method, method)
        m = re.match(r"([A-Z]+-\d+(?: / [A-Z]+-\d+)?) (.*)", label)
        tid, expected = (m.group(1), m.group(2)) if m else (method, label)
        bad = case.find("failure") is not None or case.find("error") is not None
        actual = "As expected" if not bad else (case.find("failure") if case.find("failure") is not None else case.find("error")).get("message", "failed")[:160]
        rows.append((ORDER.index(cls) if cls in ORDER else 99, cls, tid, expected, actual, "FAIL" if bad else "PASS", float(case.get("time", 0))))
        total += 1; failed += bad; seconds += float(case.get("time", 0))

rows.sort(key=lambda r: (r[0], r[2]))
now = datetime.datetime.now().strftime("%Y-%m-%d %H:%M")
out = [f"# Test report\n",
       f"Generated {now} from the JUnit results of `mvn test` (backend). "
       f"**{total} automated tests, {total - failed} passed, {failed} failed.** Total test time {seconds:.1f} s.\n",
       "The integration tests run the complete application (REST API, Spring Security with real login, sessions and CSRF, "
       "services, MySQL 8 test database created by the real Flyway migrations, the real `Attendance_Dataset.xlsx` imported at start-up, "
       "the TCP server on a random port) with a controllable server clock. The test database is emptied and rebuilt at each run; "
       "the production database is never used.\n",
       "Regenerate: `cd backend && mvn test && cd .. && python3 docs/_build/test_report.py`.\n",
       "## Summary by area\n", "| Area | Tests | Passed | Failed |", "|---|---:|---:|---:|"]
for cls in ORDER:
    rs = [r for r in rows if r[1] == cls]
    if rs:
        out.append(f"| {AREAS[cls]} | {len(rs)} | {sum(r[5]=='PASS' for r in rs)} | {sum(r[5]=='FAIL' for r in rs)} |")
out += ["", "## Test cases\n", "Expected result = what the test asserts; actual result = outcome of the last run.\n"]
for cls in ORDER:
    rs = [r for r in rows if r[1] == cls]
    if not rs: continue
    out += [f"### {AREAS[cls]} (`{cls}`)\n", "| ID | Test case / expected result | Actual result | Status |", "|---|---|---|---|"]
    for r in rs:
        out.append(f"| {r[2]} | {r[3]} | {r[4]} | {'✅ PASS' if r[5]=='PASS' else '❌ FAIL'} |")
    out.append("")
out.append(open(os.path.join(os.path.dirname(__file__), "manual_tests.md"), encoding="utf-8").read()
           if os.path.exists(os.path.join(os.path.dirname(__file__), "manual_tests.md")) else "")
open(OUT, "w", encoding="utf-8").write("\n".join(out))
print(f"{OUT}: {total} tests, {failed} failed")
