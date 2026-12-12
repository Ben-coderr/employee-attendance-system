"""Draws every diagram of the documentation (PNG) with matplotlib only.

Run from the attendance-system folder:  python3 docs/_build/diagrams.py
Output: docs/diagrams/*.png
"""
import os
import datetime as dt
import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.patches import FancyBboxPatch, Ellipse, Rectangle, FancyArrowPatch

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "diagrams")
os.makedirs(OUT, exist_ok=True)

INK = "#1f2937"
BLUE = "#2563eb"
LIGHT = "#eff6ff"
GREEN = "#ecfdf5"
AMBER = "#fffbeb"
ROSE = "#fff1f2"
GRAY = "#f3f4f6"
VIOLET = "#f5f3ff"
plt.rcParams.update({"font.family": "DejaVu Sans", "font.size": 9})


def canvas(w, h, title=None):
    fig, ax = plt.subplots(figsize=(w, h))
    ax.set_xlim(0, w * 10)
    ax.set_ylim(0, h * 10)
    ax.axis("off")
    if title:
        ax.text(w * 5, h * 10 - 2.5, title, ha="center", va="top", fontsize=14, fontweight="bold", color=INK)
    return fig, ax


def save(fig, name):
    fig.savefig(os.path.join(OUT, name), dpi=150, bbox_inches="tight", facecolor="white")
    plt.close(fig)
    print("wrote", name)


def box(ax, x, y, w, h, title, lines=(), fill=LIGHT, edge=BLUE, stereo=None, title_size=9.5, line_size=8, round_=True,
        divider=True):
    """A box (top-left at x, y) with a title band and text lines. Returns its anchor points."""
    style = "round,pad=0.02,rounding_size=0.8" if round_ else "square,pad=0"
    ax.add_patch(FancyBboxPatch((x, y - h), w, h, boxstyle=style, fc=fill, ec=edge, lw=1.3))
    ty = y - 1.6
    if not lines and not stereo:
        ty = y - h / 2 + 0.85
    if stereo:
        ax.text(x + w / 2, ty, stereo, ha="center", va="center", fontsize=7.5, style="italic", color="#4b5563")
        ty -= 1.7
    ax.text(x + w / 2, ty, title, ha="center", va="center", fontsize=title_size, fontweight="bold", color=INK)
    ty -= 1.7
    if lines and divider:
        ax.plot([x, x + w], [ty + 0.3, ty + 0.3], color=edge, lw=0.8)
    ly = ty - 1.3
    for ln in lines:
        if ln == "--":
            ax.plot([x, x + w], [ly + 0.7, ly + 0.7], color=edge, lw=0.6)
            ly -= 0.6
            continue
        ax.text(x + 0.8, ly, ln, ha="left", va="center", fontsize=line_size, color=INK, family="DejaVu Sans Mono")
        ly -= 1.55
    return {"l": (x, y - h / 2), "r": (x + w, y - h / 2), "t": (x + w / 2, y), "b": (x + w / 2, y - h),
            "x": x, "y": y, "w": w, "h": h}


def arrow(ax, p1, p2, label=None, style="-|>", ls="-", color=INK, lw=1.1, rad=0.0, label_pos=0.5, fs=7.5, head=10,
          offset=(0, 0.9)):
    ax.add_patch(FancyArrowPatch(p1, p2, arrowstyle=style, mutation_scale=head, color=color, lw=lw, linestyle=ls,
                                 connectionstyle=f"arc3,rad={rad}", shrinkA=2, shrinkB=2))
    if label:
        lx = p1[0] + (p2[0] - p1[0]) * label_pos + offset[0]
        ly = p1[1] + (p2[1] - p1[1]) * label_pos + offset[1]
        ax.text(lx, ly, label, ha="center", va="center", fontsize=fs, color=color,
                bbox=dict(fc="white", ec="none", pad=0.6, alpha=0.9))


# ----------------------------------------------------------------------------- Ishikawa
def ishikawa():
    fig, ax = canvas(17, 10)
    ax.text(85, 99, "Ishikawa (cause-and-effect) diagram: unreliable attendance tracking", ha="center", fontsize=14,
            fontweight="bold", color=INK)
    spine_y = 47
    ax.annotate("", xy=(136, spine_y), xytext=(20, spine_y), arrowprops=dict(arrowstyle="-|>", lw=2.5, color=INK))
    ax.add_patch(FancyBboxPatch((137, spine_y - 9), 31, 18, boxstyle="round,pad=0.4", fc=ROSE, ec="#e11d48", lw=1.5))
    ax.text(152.5, spine_y, "PROBLEM\nUnreliable attendance\nrecords and late,\nerror-prone reports",
            ha="center", va="center", fontsize=10, fontweight="bold", color="#9f1239")
    branches = [
        ("People", ["Employees forget to check out", "Shared/known codes: buddy punching",
                    "Rules not known (grace, shifts)", "Managers do not follow up"]),
        ("Methods / Process", ["Paper sheets and Excel files", "Manual consolidation by HR",
                               "No formal correction workflow", "Reports produced days later"]),
        ("Technology", ["No central database", "No authentication / roles",
                        "Plain-text reusable attendance codes", "No real-time notifications"]),
        ("Equipment", ["No dedicated clock-in terminal", "Shared office computers",
                       "No budget for biometric / RFID", "Personal phones not company-managed"]),
        ("Environment", ["Several shifts (06:00, 08:00, 08:30, 14:00)", "12 departments, one site",
                         "Commute / transport (hypothesis only,", "synthetic data: not a proven cause)"]),
        ("Management", ["No written lateness policy", "No KPIs (rates, trends)",
                        "No audit trail of changes", "Decisions without data"]),
    ]
    xs = [56, 94, 132]
    for i, (name, causes) in enumerate(branches):
        top = i < 3
        x_end = xs[i % 3]
        y0 = spine_y + (38 if top else -38)
        ax.plot([x_end - 18, x_end], [y0, spine_y], color=BLUE, lw=1.8)
        ax.add_patch(FancyBboxPatch((x_end - 33, y0 + (1 if top else -7)), 30, 6, boxstyle="round,pad=0.3",
                                    fc=LIGHT, ec=BLUE, lw=1.2))
        ax.text(x_end - 18, y0 + (4 if top else -4), name, ha="center", va="center", fontsize=10.5,
                fontweight="bold", color=BLUE)
        for k, c in enumerate(causes if top else list(reversed(causes))):
            frac = 0.2 + 0.2 * k
            cy = y0 + (spine_y - y0) * frac
            cx = (x_end - 18) + 18 * frac
            ax.plot([cx - 3, cx], [cy, cy], color=BLUE, lw=0.8)
            ax.text(cx - 3.5, cy, c, ha="right", va="center", fontsize=8, color=INK)
    save(fig, "ishikawa.png")


# ----------------------------------------------------------------------------- Architecture (3 tiers)
def architecture():
    fig, ax = canvas(15, 7.2, "3-tier architecture on the company network (no cloud)")
    t1 = box(ax, 3, 62, 38, 33, "Tier 1 - Presentation", [
        "Web browser on office PCs",
        "React + TypeScript SPA",
        "(Mantine UI)",
        "--",
        "Login, dashboards, check-in,",
        "corrections, reports, admin",
        "--",
        "Registered workstation:",
        "HttpOnly cookie WS_TOKEN",
        "--",
        "Java console clients (TP6/TP7)",
        "AttendanceSocketClient",
        "HRNotificationClient",
    ], fill=GREEN, edge="#059669", title_size=11, line_size=8.5)
    t2 = box(ax, 55, 62, 42, 33, "Tier 2 - Application server", [
        "Spring Boot 3 (Java 17), one JAR",
        "--",
        "REST API  /api/**   (port 8080)",
        "Spring Security: session, CSRF,",
        "  roles, BCrypt, lockout",
        "Services: attendance rules,",
        "  corrections, reports, import",
        "Observer: AttendanceEventPublisher",
        "SSE  /api/stream (live web alerts)",
        "TCP socket server (port 5000)",
        "Scheduled day-close job",
        "AES-256-GCM personal data",
    ], fill=LIGHT, edge=BLUE, title_size=11, line_size=8.5)
    t3 = box(ax, 111, 62, 36, 33, "Tier 3 - Data", [
        "MySQL 8 (InnoDB)",
        "--",
        "Schema by Flyway migrations",
        "FK / UNIQUE / CHECK = R1-R8",
        "Triggers: append-only audit",
        "  (hash chain), no delete,",
        "  corrections only",
        "View v_attendance",
        "--",
        "Daily backup (mysqldump)",
    ], fill=AMBER, edge="#d97706", title_size=11, line_size=8.5)
    arrow(ax, (41, 52), (55, 52), "HTTPS + JSON\n(REST)", style="<|-|>", fs=8, offset=(0, 4.5))
    arrow(ax, (41, 42), (55, 42), "SSE events", style="<|-", fs=8)
    arrow(ax, (41, 34), (55, 34), "TCP text lines", style="<|-|>", fs=8)
    arrow(ax, (97, 46), (111, 46), "JDBC (pool)\nSQL, transactions", style="<|-|>", fs=8, offset=(0, 4.5))
    ax.text(75, 24, "Each tier can run on its own machine of the LAN; for the course demo all three run on one computer.",
            ha="center", fontsize=9, style="italic", color="#4b5563")
    ax.set_ylim(20, 72)
    save(fig, "architecture.png")


# ----------------------------------------------------------------------------- Communication diagram
def communication():
    fig, ax = canvas(15, 9, "Communication diagram: an employee checks in")
    emp = box(ax, 4, 80, 24, 8, ":Browser (employee)", fill=GREEN, edge="#059669", divider=False)
    ctl = box(ax, 44, 80, 26, 8, ":AttendanceController", divider=False)
    ws = box(ax, 96, 80, 26, 8, ":WorkstationService", divider=False)
    svc = box(ax, 44, 56, 26, 8, ":AttendanceService", divider=False)
    db = box(ax, 96, 56, 26, 8, ":MySQL database", fill=AMBER, edge="#d97706", divider=False)
    pub = box(ax, 44, 32, 30, 8, ":AttendanceEventPublisher", divider=False)
    obs = [("HRObserver", 2), ("DepartmentManagerObserver", 28), ("EmployeeObserver", 60), ("LiveFeedObserver", 88),
           ("SocketSubscriber", 116)]
    pts = []
    for name, x in obs:
        b = box(ax, x, 14, 26, 7, ":" + name, fill=VIOLET, edge="#7c3aed", divider=False, title_size=8.5)
        pts.append(b)
    arrow(ax, emp["r"], ctl["l"], "1: POST /api/attendance/check-in", fs=8, offset=(0, 2.6))
    arrow(ax, ctl["b"], svc["t"], "2: checkIn(request)", fs=8)
    arrow(ax, (70, 56), (96, 76), "3: verifyForCheckIn(cookie, IP)", fs=8)
    arrow(ax, svc["r"], db["l"], "4: INSERT attendance_records\n5: INSERT audit_logs", fs=8)
    arrow(ax, svc["b"], pub["t"], "6: publish(CHECK_IN / LATE_ARRIVAL)", fs=8)
    for b in pts:
        arrow(ax, (59, 24), b["t"], None, color="#7c3aed")
    ax.text(100, 28, "7: update(event) after commit", fontsize=8, color="#7c3aed")
    ax.text(75, 2, "Observers then write notifications (DB), push SSE to open browsers and TCP lines to subscribed HR clients.",
            ha="center", fontsize=8.5, style="italic", color="#4b5563")
    save(fig, "communication.png")


# ----------------------------------------------------------------------------- Observer class diagram
def observer_class():
    fig, ax = canvas(16, 10, "Observer pattern (TP7) - class diagram")
    subj = box(ax, 4, 92, 40, 14, "AttendanceSubject", ["+ attach(o: AttendanceObserver)", "+ detach(o: AttendanceObserver)",
                                                       "+ notifyObservers(e: AttendanceEvent)"], stereo="<<interface>>")
    ev = box(ax, 54, 92, 38, 19, "AttendanceEvent", ["type: AttendanceEventType", "occurredAt: LocalDateTime",
                                                    "employee*, department*", "recordId, requestId, message",
                                                    "+ toSocketLine(): String"], stereo="<<record>>", fill=GRAY, edge="#6b7280")
    obsi = box(ax, 104, 92, 44, 11, "AttendanceObserver", ["+ update(e: AttendanceEvent)", "+ observerName(): String"],
               stereo="<<interface>>")
    pub = box(ax, 4, 66, 40, 17, "AttendanceEventPublisher", ["- observers: CopyOnWriteArrayList", "+ publish(e)  // after commit",
                                                            "+ notifyObservers(e)", "+ observers(): List"])
    src = box(ax, 54, 66, 38, 10, "Event sources", ["AttendanceService, CorrectionService,", "DayCloseService, ExcelImportService"],
              fill=GRAY, edge="#6b7280", title_size=8.5)
    names = ["HRObserver", "DepartmentManager\nObserver", "EmployeeObserver", "CompanyAdministrator\nObserver",
             "LiveFeedObserver", "SocketSubscriber"]
    notes = ["HR roles", "dept manager", "the employee", "IT admins", "SSE: dashboards", "TCP: HR client"]
    centers = []
    for i, (n, note) in enumerate(zip(names, notes)):
        x = 4 + i * 26
        ax.add_patch(FancyBboxPatch((x, 13), 23.5, 12, boxstyle="round,pad=0.02,rounding_size=0.8", fc=VIOLET,
                                    ec="#7c3aed", lw=1.3))
        ax.text(x + 11.75, 21, n, ha="center", va="center", fontsize=8, fontweight="bold", color=INK)
        ax.text(x + 11.75, 15.5, "notifies " + note if i < 4 else note, ha="center", va="center", fontsize=7.2,
                color="#4b5563")
        centers.append(x + 11.75)
        ax.plot([x + 11.75, x + 11.75], [25, 31], color="#7c3aed", ls="--", lw=1.1)
    ax.plot([centers[0], centers[-1]], [31, 31], color="#7c3aed", ls="--", lw=1.1)
    arrow(ax, (140, 31), (140, 81), None, style="-|>", ls="--", color="#7c3aed", head=16)
    ax.text(141.5, 40, "implements", fontsize=8, color="#7c3aed")
    # publisher keeps a list of observers
    ax.plot([44, 120], [52, 52], color=INK, lw=1.1)
    arrow(ax, (120, 52), (120, 81), None, style="-|>", head=12)
    ax.text(100, 54, "0..*  observers", fontsize=8, color=INK)
    arrow(ax, pub["t"], subj["b"], "implements", style="-|>", ls="--", head=16)
    arrow(ax, (44, 64), (70, 73), "creates / sends", style="->", ls="--", fs=7.5, offset=(-4, 2))
    arrow(ax, (54, 61), (44, 61), "publish(event)", style="->", fs=7.5, offset=(0, 1.8))
    ax.text(80, 5, "update() is called on every attached observer only after the database transaction commits.",
            ha="center", fontsize=8.5, style="italic", color="#4b5563")
    save(fig, "observer-class.png")


# ----------------------------------------------------------------------------- ERD
def erd():
    fig, ax = canvas(17, 12, "Entity-relationship diagram (MySQL schema, Flyway V1)")
    T = {}
    T["roles"] = box(ax, 3, 112, 28, 9, "roles", ["PK role_code", "   label"], fill=GRAY, edge="#6b7280", round_=False)
    T["user_accounts"] = box(ax, 3, 96, 30, 25, "user_accounts", ["PK user_id", "   username UQ, email UQ", "   password_hash (BCrypt)",
                                                                "FK role_code", "FK employee_id UQ", "   active, locked_until",
                                                                "   failed_attempts", "   must_change_password", "   version"],
                             round_=False)
    T["departments"] = box(ax, 60, 112, 30, 12, "departments", ["PK department_id", "   name UQ", "FK manager_employee_id"],
                           round_=False)
    T["work_schedules"] = box(ax, 126, 112, 32, 17, "work_schedules", ["PK schedule_id", "   start_time, end_time", "   planned_hours",
                                                                     "   grace_minutes", "   crosses_midnight (gen.)"],
                              round_=False)
    T["employees"] = box(ax, 60, 90, 32, 27, "employees", ["PK employee_id   (R1)", "   full_name, job_title", "FK department_id (R2)",
                                                         "FK schedule_id   (R3)", "   employment_type, status", "   hire_date",
                                                         "   phone_enc (AES-256)", "   commute/transport_enc",
                                                         "   attendance_code_hash", "   source, version"], round_=False)
    T["workstations"] = box(ax, 3, 60, 30, 17, "workstations", ["PK workstation_id", "   name UQ, location", "   token_hash (SHA-256)",
                                                              "FK assigned_employee_id", "FK registered_by", "   active, last_ip"],
                            round_=False)
    T["attendance_records"] = box(ax, 60, 54, 34, 33, "attendance_records", [
        "PK record_id", "FK employee_id   (R4/R5)", "   work_date", "FK schedule_id", "   scheduled_start/end",
        "   arrival_time  NULL", "   departure_time NULL (R6)", "   status (CHECK)", "   late / early / worked min",
        "   legacy_status, legacy_hours", "FK checkin/checkout_workstation", "FK import_batch_id", "   is_corrected, version",
        "UQ (employee_id, work_date, schedule_id) R7"], round_=False, line_size=7.6)
    T["correction_requests"] = box(ax, 126, 80, 32, 22, "correction_requests", ["PK request_id", "FK employee_id", "FK record_id",
                                                                              "   work_date, reason", "   requested arrival/dep.",
                                                                              "   status", "FK submitted_by, reviewed_by",
                                                                              "   version"], round_=False)
    T["attendance_corrections"] = box(ax, 126, 50, 32, 19, "attendance_corrections", ["PK correction_id", "FK record_id",
                                                                                    "FK request_id (optional)", "   old_* / new_* values",
                                                                                    "   reason", "FK corrected_by   (R8)",
                                                                                    "   append-only (trigger)"], round_=False)
    T["import_batches"] = box(ax, 3, 36, 30, 13, "import_batches", ["PK batch_id", "   file_sha256, status", "   counts, forced",
                                                                  "FK imported_by"], round_=False)
    T["import_issues"] = box(ax, 3, 16, 30, 11, "import_issues", ["PK issue_id", "FK batch_id", "   sheet, row_no, field",
                                                                "   severity, code"], round_=False)
    T["notifications"] = box(ax, 126, 26, 36, 14, "notifications", ["PK notification_id", "FK recipient_user_id", "   -> user_accounts (1 - 0..*)",
                                                                  "   type, severity, title", "   is_read"], round_=False)
    T["audit_logs"] = box(ax, 60, 16, 34, 13, "audit_logs", ["PK audit_id", "   occurred_at, actor, action", "   entity, details, ip",
                                                           "   prev_hash, row_hash (chain)"], fill=ROSE, edge="#e11d48",
                          round_=False)
    box(ax, 100, 16, 22, 9, "app_settings", ["PK setting_key", "   value"], fill=GRAY, edge="#6b7280", round_=False)

    def rel(a, b, pa, pb, card, rad=0.0, pos=0.5):
        arrow(ax, pa, pb, card, style="-", rad=rad, fs=7.5, label_pos=pos, color="#374151")

    rel("roles", "user_accounts", (17, 103), (17, 96), "1 - 0..*")
    rel("employees", "user_accounts", (60, 80), (33, 84), "1 - 0..1")
    rel("departments", "employees", (75, 100), (75, 90), "1 - 0..*")
    rel("work_schedules", "employees", (126, 104), (92, 84), "1 - 0..*")
    rel("employees", "attendance_records", (76, 63), (76, 54), "1 - 0..*")
    rel("work_schedules", "attendance_records", (126, 97), (94, 50), "1 - 0..*", pos=0.4)
    rel("attendance_records", "correction_requests", (94, 40), (126, 70), "1 - 0..*", pos=0.6)
    rel("attendance_records", "attendance_corrections", (94, 30), (126, 40), "1 - 0..*", pos=0.6)
    rel("workstations", "attendance_records", (33, 52), (60, 40), "1 - 0..*")
    rel("import_batches", "attendance_records", (33, 30), (60, 28), "1 - 0..*")
    rel("import_batches", "import_issues", (17, 23), (17, 16), "1 - 0..*")
    rel("user_accounts", "workstations", (17, 71), (17, 60), "registers")
    rel("correction_requests", "attendance_corrections", (142, 58), (142, 50), "0..1 - 0..*")
    ax.text(85, 1, "PK primary key - FK foreign key - UQ unique.  R1-R8 = TP5 business rules enforced by the database.",
            ha="center", fontsize=8.5, color="#4b5563", style="italic")
    save(fig, "erd.png")


# ----------------------------------------------------------------------------- Class diagram
def class_diagram():
    fig, ax = canvas(17, 11, "Class diagram - main application classes (backend, package dz.pointage)")
    c = {}
    c["ctl"] = box(ax, 3, 104, 36, 20, "AttendanceController", ["+ checkIn(req): CheckResult", "+ checkOut(req): CheckResult",
                                                               "+ workstationStatus(req)", "+ search(filter): Page",
                                                               "+ get(id): RecordDetails"], stereo="<<RestController>>")
    c["svc"] = box(ax, 3, 76, 36, 22, "AttendanceService", ["- jdbc, tx, clock, directory", "- events: AttendanceEventPublisher", "+ checkIn(req): CheckResult", "+ checkOut(req): CheckResult",
                                                           "- verifyWorkstation(...)", "- shiftForCheckIn(emp, now)"],
                   stereo="<<Service>>")
    c["calc"] = box(ax, 3, 46, 36, 22, "AttendanceCalculator", ["+ shiftFor(day, start, end): Shift", "+ lateMinutes(a, s, grace)",
                                                               "+ earlyLeaveMinutes(d, end)", "+ workedMinutes(a, d)",
                                                               "+ status(a, d, late, closed)", "+ isClosed(shift, delay, now)"],
                    stereo="<<utility>>", fill=GRAY, edge="#6b7280")
    c["ws"] = box(ax, 48, 104, 36, 17, "WorkstationService", ["+ verifyForCheckIn(req, emp): Long", "+ register(...)",
                                                             "+ bindThisBrowser(id, req, res)", "+ browserStatus(req)"],
                  stereo="<<Service>>")
    c["day"] = box(ax, 48, 80, 36, 13, "DayCloseService", ["+ run(): Map  @Scheduled", "- closeDay(day, now, goLive)",
                                                          "  ABSENT / MISSING_CHECKOUT"], stereo="<<Service>>")
    c["cor"] = box(ax, 48, 60, 36, 22, "CorrectionService", ["+ submit(day, arrival, dep, reason)", "+ cancel(id)",
                                                            "+ decide(id, approve, comment, v)", "+ correct(recordId, ..., v)",
                                                            "- applyCorrection(...)  history"], stereo="<<Service>>")
    c["rep"] = box(ax, 48, 31, 36, 18, "ReportService", ["+ summary(period)", "+ byDepartment / byEmployee", "+ repeatedLateness(p, n)",
                                                        "+ trend(p, granularity)"], stereo="<<Service>>")
    c["exp"] = box(ax, 48, 9, 36, 7, "ReportExporter (xlsx / pdf)", [], fill=GRAY, edge="#6b7280", divider=False)
    c["auth"] = box(ax, 93, 104, 36, 17, "AuthService", ["+ authenticate(user, pwd)", "  lockout after 5 failures",
                                                        "+ changePassword(...)", "+ checkPasswordPolicy(pwd, user)"],
                    stereo="<<Service>>")
    c["crypto"] = box(ax, 93, 80, 36, 13, "CryptoService", ["+ encrypt / decrypt (AES-256-GCM)", "+ sha256Hex(value)",
                                                           "+ temporaryPassword()"], stereo="<<Service>>")
    c["imp"] = box(ax, 93, 60, 36, 20, "ExcelImportService", ["+ importWorkbook(bytes, name, force)", "- checkStructure / read*",
                                                             "- write(...)  one transaction", "+ batches(), issues(id)"],
                   stereo="<<Service>>")
    c["pub"] = box(ax, 93, 33, 36, 14, "AttendanceEventPublisher", ["+ attach / detach(observer)", "+ publish(event)",
                                                                   "+ notifyObservers(event)"], stereo="<<Subject>>",
                   fill=VIOLET, edge="#7c3aed")
    c["sock"] = box(ax, 93, 12, 36, 10, "AttendanceSocketServer", ["port 5000, max 50 clients", "AUTH LOOKUP STATS SUBSCRIBE"],
                    stereo="<<SmartLifecycle>>")
    c["audit"] = box(ax, 136, 104, 32, 14, "AuditService", ["+ log(action, entity, id, details)", "+ verifyChain()"],
                     stereo="<<Service>>", fill=ROSE, edge="#e11d48")
    c["set"] = box(ax, 136, 82, 32, 14, "SettingsService", ["+ get / getInt / getBoolean", "+ isWorkingDay(day)",
                                                           "+ isAllowedNetwork(ip)"], stereo="<<Service>>")
    c["dir"] = box(ax, 136, 60, 32, 12, "EmployeeDirectory", ["+ get(id): EmployeeInfo", "+ activeEmployees()"],
                   stereo="<<Repository>>")
    c["notif"] = box(ax, 136, 40, 32, 14, "NotificationService", ["+ notifyUser / notifyRoles", "+ notifyDepartmentManagers",
                                                                 "+ markRead(id)"], stereo="<<Service>>")
    c["sse"] = box(ax, 136, 18, 32, 9, "SseHub", ["+ sendToUser / broadcast"], stereo="<<Component>>")
    d = dict(style="->", ls="--", color="#374151")
    arrow(ax, c["ctl"]["b"], c["svc"]["t"], "uses", **d)
    arrow(ax, c["svc"]["b"], c["calc"]["t"], "uses", **d)
    arrow(ax, (39, 70), (48, 98), "verify", **d)
    arrow(ax, (84, 50), (93, 26), "publish", **d)
    arrow(ax, (84, 75), (93, 28), "publish", **d, label_pos=0.6)
    arrow(ax, c["rep"]["b"], c["exp"]["t"], "rows", **d)
    arrow(ax, (129, 95), (136, 97), None, **d)
    arrow(ax, (129, 26), (136, 33), "observers ->", **d)
    arrow(ax, (129, 74), (136, 75), None, **d)
    arrow(ax, (152, 26), (152, 18), "SSE", **d)
    save(fig, "class-diagram.png")


# ----------------------------------------------------------------------------- Use case diagram
def use_case():
    fig, ax = canvas(17, 11.5, "Use case diagram")
    ax.add_patch(Rectangle((32, 4), 106, 102, fc="white", ec=INK, lw=1.4))
    ax.text(85, 103, "Employee Attendance Management System", ha="center", fontsize=11, fontweight="bold")

    def actor(x, y, name):
        ax.add_patch(plt.Circle((x, y + 4.5), 1.5, fc="white", ec=INK, lw=1.3))
        ax.plot([x, x], [y + 3, y - 1], color=INK, lw=1.3)
        ax.plot([x - 2.4, x + 2.4], [y + 1.8, y + 1.8], color=INK, lw=1.3)
        ax.plot([x, x - 2], [y - 1, y - 4], color=INK, lw=1.3)
        ax.plot([x, x + 2], [y - 1, y - 4], color=INK, lw=1.3)
        ax.text(x, y - 6.5, name, ha="center", va="top", fontsize=8.5, fontweight="bold")
        return (x + 3, y + 1)

    def uc(x, y, text, fill=LIGHT):
        ax.add_patch(Ellipse((x, y), 30, 6.6, fc=fill, ec=BLUE, lw=1.1))
        ax.text(x, y, text, ha="center", va="center", fontsize=8)
        return (x, y)

    A = {
        "emp": actor(12, 88, "Employee"),
        "mgr": actor(12, 60, "Department\nmanager"),
        "mng": actor(12, 30, "Management"),
        "hr": actor(158, 88, "HR manager /\nHR assistant"),
        "it": actor(158, 48, "IT administrator"),
        "hrc": actor(158, 16, "HR TCP client"),
    }
    left = 56
    mid = 85
    right = 114
    U = {
        "login": uc(mid, 95, "Sign in / change password"),
        "in": uc(left, 86, "Check in (registered PC)"),
        "out": uc(left, 78, "Check out"),
        "hist": uc(left, 70, "View own attendance"),
        "req": uc(left, 62, "Request a correction"),
        "dash": uc(left, 48, "View dashboard (scope)"),
        "rep": uc(left, 38, "View reports / export"),
        "notif": uc(left, 28, "Receive notifications"),
        "review": uc(right, 88, "Review correction requests"),
        "corr": uc(right, 80, "Correct a record (history)"),
        "emps": uc(right, 72, "Manage employees, depts,\nschedules"),
        "audit": uc(right, 62, "Consult audit log"),
        "users": uc(right, 52, "Manage user accounts"),
        "ws": uc(right, 44, "Register workstations"),
        "imp": uc(right, 36, "Import Excel dataset"),
        "set": uc(right, 28, "Configure settings"),
        "sub": uc(right, 14, "Subscribe to live events\n(TCP, Observer)"),
        "close": uc(mid, 10, "Close the day (scheduled job)", fill=GRAY),
    }
    line = dict(color="#374151", lw=0.8)

    def link(a, u, side):
        ux, uy = U[u]
        ax.plot([A[a][0], ux + (-15 if side == "l" else 15)], [A[a][1], uy], **line)

    for u in ["login", "in", "out", "hist", "req", "notif"]:
        link("emp", u, "l")
    for u in ["dash", "rep", "notif"]:
        link("mgr", u, "l")
    for u in ["dash", "rep"]:
        link("mng", u, "l")
    hx, hy = A["hr"][0] - 6, A["hr"][1]
    for u in ["review", "corr", "emps", "audit", "dash"]:
        ux, uy = U[u]
        ax.plot([hx, ux + 15], [hy, uy], **line)
    ix, iy = A["it"][0] - 6, A["it"][1]
    for u in ["users", "ws", "imp", "set", "audit"]:
        ux, uy = U[u]
        ax.plot([ix, ux + 15], [iy, uy], **line)
    ax.plot([A["hrc"][0] - 6, U["sub"][0] + 15], [A["hrc"][1], U["sub"][1]], **line)
    arrow(ax, (U["in"][0] + 15, U["in"][1]), (U["login"][0] - 12, U["login"][1] - 2), "<<include>>", style="->", ls="--",
          fs=7)
    arrow(ax, (U["review"][0] - 15, U["review"][1] - 2), (U["corr"][0] - 15, U["corr"][1] + 2), "<<include>>", style="->",
          ls="--", fs=7, rad=0.5, offset=(-6, 0))
    ax.text(85, 1.2, "Every role signs in. Department managers see only their department; HR and management see the whole company.",
            ha="center", fontsize=8, style="italic", color="#4b5563")
    save(fig, "use-case.png")


# ----------------------------------------------------------------------------- Sequence diagrams
def sequence(name, title, parts, msgs, notes=(), height=None):
    n = len(parts)
    rows = len(msgs) + len(notes)
    h = height or (3.0 + 0.62 * rows)
    w = max(12, 2.6 * n)
    fig, ax = canvas(w, h, title)
    top = h * 10 - 9
    xs = [w * 10 * (i + 0.5) / n for i in range(n)]
    for x, p in zip(xs, parts):
        ax.add_patch(FancyBboxPatch((x - 11, top - 3), 22, 5.4, boxstyle="round,pad=0.2", fc=LIGHT, ec=BLUE))
        ax.text(x, top - 0.3, p, ha="center", va="center", fontsize=8, fontweight="bold")
        ax.plot([x, x], [top - 3, 3], color="#9ca3af", ls="--", lw=0.9)
    y = top - 9
    note_map = dict(notes)
    for i, m in enumerate(msgs):
        if i in note_map:
            ax.text(w * 5, y, note_map[i], ha="center", va="center", fontsize=8, style="italic",
                    bbox=dict(fc=AMBER, ec="#d97706", pad=2.5))
            y -= 6.2
        a, b, text = m[0], m[1], m[2]
        reply = len(m) > 3 and m[3] == "r"
        if a == b:
            x = xs[a]
            ax.add_patch(FancyArrowPatch((x, y), (x, y - 3), connectionstyle="arc3,rad=-1.6", arrowstyle="-|>",
                                         mutation_scale=9, color=INK, lw=1))
            ax.text(x + 5.5, y - 1.5, text, ha="left", va="center", fontsize=7.6)
        else:
            ax.add_patch(FancyArrowPatch((xs[a], y), (xs[b], y), arrowstyle="-|>" if not reply else "->",
                                         mutation_scale=10, color=INK if not reply else "#4b5563", lw=1,
                                         linestyle="--" if reply else "-"))
            ax.text((xs[a] + xs[b]) / 2, y + 1.3, text, ha="center", va="center", fontsize=7.6,
                    color=INK if not reply else "#4b5563")
        y -= 6.2
    ax.set_ylim(y - 2, h * 10)
    save(fig, name)


def sequences():
    sequence("seq-checkin.png", "Sequence diagram: check-in from a registered workstation",
             ["Employee\n(browser)", "Spring Security", "AttendanceController", "AttendanceService", "WorkstationService",
              "MySQL", "EventPublisher"],
             [
                 (0, 1, "POST /api/attendance/check-in  (session + CSRF + WS_TOKEN)"),
                 (1, 1, "authenticated? account active?"),
                 (1, 2, "forward"),
                 (2, 3, "checkIn(request)"),
                 (3, 4, "verifyForCheckIn(cookie, IP)"),
                 (4, 5, "SELECT workstation by SHA-256(token)"),
                 (4, 3, "workstation id  (or 403 WORKSTATION_*)", "r"),
                 (3, 3, "shift for now (server clock); working day?"),
                 (3, 5, "BEGIN; SELECT ... FOR UPDATE (employee, day)"),
                 (3, 5, "INSERT attendance_records (arrival, late_minutes)"),
                 (3, 5, "INSERT audit_logs  -> trigger chains hash; COMMIT"),
                 (3, 6, "publish(CHECK_IN, LATE_ARRIVAL)"),
                 (6, 6, "after commit: update() on every observer"),
                 (3, 2, "CheckResult(message, record)", "r"),
                 (2, 0, "200 OK: 'Checked in at 08:47. You are 17 minutes late'", "r"),
             ],
             notes=[(8, "Duplicate check-in -> 409 ALREADY_CHECKED_IN (unique key + locked read)")])
    sequence("seq-correction.png", "Sequence diagram: correction request and HR approval",
             ["Employee", "CorrectionController", "CorrectionService", "MySQL", "EventPublisher", "HR reviewer"],
             [
                 (0, 1, "POST /api/corrections {day, times, reason}"),
                 (1, 2, "submit(...)"),
                 (2, 2, "validate: reason >= 10 chars, <= 60 days, 1 pending/day"),
                 (2, 3, "INSERT correction_requests (PENDING, version 0)"),
                 (2, 4, "publish(CORRECTION_SUBMITTED)"),
                 (4, 5, "notification (web + SSE + TCP)", "r"),
                 (5, 1, "POST /api/corrections/{id}/decision {approve, comment, version}"),
                 (1, 2, "decide(...)"),
                 (2, 2, "not own request? version matches?"),
                 (2, 3, "UPDATE request SET status=APPROVED WHERE version=?"),
                 (2, 3, "SET @correction_allowed=1; UPDATE attendance_records"),
                 (2, 3, "INSERT attendance_corrections (old/new, who, why)"),
                 (2, 3, "INSERT audit_logs (ATTENDANCE_CORRECTED); COMMIT"),
                 (2, 4, "publish(CORRECTION_APPROVED, RECORD_CORRECTED)"),
                 (4, 0, "notification: 'Your request was approved'", "r"),
             ],
             notes=[(9, "A second reviewer with the old version gets 409 ALREADY_PROCESSED")])
    sequence("seq-import.png", "Sequence diagram: Excel import by the IT administrator",
             ["IT admin", "ImportController", "ExcelImportService", "Apache POI", "MySQL"],
             [
                 (0, 1, "POST /api/import (multipart .xlsx, force?)"),
                 (1, 2, "importWorkbook(bytes, name, force)"),
                 (2, 4, "SHA-256 already imported?  -> 409 DUPLICATE_IMPORT"),
                 (2, 3, "open workbook"),
                 (2, 2, "check sheets and columns; read ReadMe, DataDictionary"),
                 (2, 2, "validate Departments, WorkSchedules, Employees, Attendance"),
                 (2, 2, "issues: FK, duplicates, formats, missing values (kept NULL)"),
                 (2, 4, "BEGIN; upsert departments, schedules, employees"),
                 (2, 4, "batch INSERT attendance_records (never overwrite corrected)"),
                 (2, 4, "INSERT import_issues; UPDATE import_batches; COMMIT"),
                 (2, 1, "ImportResult(status, counts, issues)", "r"),
                 (1, 0, "200 OK: 240 employees, 5214 records, 0 errors", "r"),
             ],
             notes=[(7, "Any exception -> ROLLBACK: status FAILED, no data changed")])


# ----------------------------------------------------------------------------- Gantt + resources
TEAM = ["Abdenour Benkorich (PM)", "Mohamed Bessafi", "Youcef Belkalai", "Abdelkrim Fatis", "Abderrahman Belkhoudia"]
TASKS = [
    # id, name, start, end, owner index, phase, dependencies, critical
    ("T01", "Frontend completion & UI review", "2026-12-14", "2026-12-15", 2, "Ownership", "M0", True),
    ("T02", "Backend walkthrough: security, rules, corrections", "2026-12-14", "2026-12-16", 1, "Ownership", "M0", True),
    ("T03", "Database, import & data-quality review", "2026-12-14", "2026-12-15", 3, "Ownership", "M0", False),
    ("T04", "TCP / Observer review, load test", "2026-12-14", "2026-12-16", 4, "Ownership", "M0", False),
    ("T05", "Documentation review, final report", "2026-12-14", "2026-12-18", 0, "Docs", "M0", False),
    ("T06", "Integration test on 2 LAN computers", "2026-12-17", "2026-12-18", 4, "Test", "T01,T02,T03,T04", True),
    ("T07", "Pilot on the company LAN (1 department)", "2026-12-21", "2026-12-24", 3, "Pilot", "T06", True),
    ("T08", "Fixes from the pilot", "2026-12-24", "2026-12-28", 1, "Pilot", "T07", True),
    ("T09", "User training (manual walkthrough)", "2026-12-24", "2026-12-28", 2, "Pilot", "T07", False),
    ("T10", "Presentation rehearsal", "2026-12-28", "2026-12-29", 0, "Close", "T08,T09", True),
    ("T11", "Final presentation & go-live decision", "2026-12-30", "2026-12-30", 0, "Close", "T10", True),
]


def gantt():
    from matplotlib.patches import Patch
    d = lambda s: dt.date.fromisoformat(s)
    start0 = d("2026-12-11")
    fig, ax = plt.subplots(figsize=(15, 6.4))
    colors = ["#2563eb", "#059669", "#d97706", "#7c3aed", "#e11d48"]
    n = len(TASKS)
    for i, t in enumerate(TASKS):
        s_, e = d(t[2]), d(t[3])
        y = n - i
        ax.barh(y, (e - s_).days + 1, left=(s_ - start0).days, height=0.6, color=colors[t[4]],
                edgecolor="black" if t[7] else "none", linewidth=1.8 if t[7] else 0)
        ax.text(-0.3, y, f"{t[0]}  {t[1]}", ha="right", va="center", fontsize=8.5)
        ax.text((e - start0).days + 1.2, y, TEAM[t[4]].split(" (")[0], va="center", fontsize=7.5, color="#374151")
    ax.plot([0.5], [n + 1], marker="D", color=INK, markersize=9)
    ax.text(-0.3, n + 1, "M0  Working prototype + 76 passing tests (11 Dec)", ha="right", va="center", fontsize=8.5,
            fontweight="bold")
    days = (d("2027-01-01") - start0).days
    ax.set_xlim(0, days + 1)
    ax.set_xticks(range(0, days + 1, 2))
    ax.set_xticklabels([(start0 + dt.timedelta(days=k)).strftime("%d %b") for k in range(0, days + 1, 2)], fontsize=8)
    ax.axvline(days, color=INK, lw=1.5)
    ax.text(days - 0.2, n + 1.6, "deadline 1 Jan 2027", ha="right", fontsize=8.5, fontweight="bold")
    for k in range(days):
        if (start0 + dt.timedelta(days=k)).weekday() >= 5:
            ax.axvspan(k, k + 1, color="#f3f4f6", zorder=0)
    ax.set_yticks([])
    ax.set_ylim(0.3, n + 2)
    ax.grid(axis="x", color="#e5e7eb")
    ax.set_title("Remaining work to go-live (Gantt) - black outline = critical path, grey columns = weekends",
                 fontsize=12, fontweight="bold")
    ax.legend(handles=[Patch(color=colors[k], label=TEAM[k]) for k in range(5)], loc="upper center",
              bbox_to_anchor=(0.5, -0.07), ncol=5, fontsize=8, frameon=False, title="Owner (proposed allocation)",
              title_fontsize=8)
    for side in ["top", "right", "left"]:
        ax.spines[side].set_visible(False)
    fig.savefig(os.path.join(OUT, "gantt.png"), dpi=150, bbox_inches="tight", facecolor="white")
    plt.close(fig)
    print("wrote gantt.png")


def resources():
    d = lambda s: dt.date.fromisoformat(s)
    start0, end0 = d("2026-12-14"), d("2026-12-31")
    weeks = []
    w = start0
    while w <= end0:
        weeks.append(w)
        w += dt.timedelta(days=7)
    load = [[0.0] * len(weeks) for _ in TEAM]
    for t in TASKS:
        s, e = d(t[2]), d(t[3])
        day = s
        while day <= e:
            if day.weekday() < 5:
                wi = max(0, min((day - start0).days // 7, len(weeks) - 1))
                load[t[4]][wi] += 1
            day += dt.timedelta(days=1)
    # every member also spends ~1 day/week reviewing the parts they own (task T10 shared)
    fig, ax = plt.subplots(figsize=(11, 5))
    colors = ["#2563eb", "#059669", "#d97706", "#7c3aed", "#e11d48"]
    width = 0.15
    for k, name in enumerate(TEAM):
        ax.bar([i + (k - 2) * width for i in range(len(weeks))], load[k], width=width, color=colors[k], label=name)
    ax.axhline(5, color=INK, ls="--", lw=1)
    ax.text(len(weeks) - 0.5, 5.15, "capacity: 5 working days / week", ha="right", fontsize=8)
    ax.set_xticks(range(len(weeks)))
    ax.set_xticklabels(["Week of " + x.strftime("%d %b") for x in weeks])
    ax.set_ylabel("Assigned task-days")
    ax.set_title("Resource allocation: task-days per member and week (after resolving the conflict of 17 Dec)", fontweight="bold")
    ax.legend(fontsize=8)
    ax.grid(axis="y", color="#e5e7eb")
    for side in ["top", "right"]:
        ax.spines[side].set_visible(False)
    fig.savefig(os.path.join(OUT, "resource-allocation.png"), dpi=150, bbox_inches="tight", facecolor="white")
    plt.close(fig)
    print("wrote resource-allocation.png")
    return weeks, load


def gan_file():
    """GanttProject file with the same tasks, resources and dependencies (open with GanttProject 3)."""
    from xml.sax.saxutils import escape
    d = lambda s: dt.date.fromisoformat(s)

    def workdays(a, b):
        n, x = 0, a
        while x <= b:
            n += x.weekday() < 5
            x += dt.timedelta(days=1)
        return max(n, 1)

    ids = {"M0": 0}
    for i, t in enumerate(TASKS, start=1):
        ids[t[0]] = i
    succ = {k: [] for k in ids}
    for t in TASKS:
        for dep in t[6].split(","):
            succ[dep.strip()].append(t[0])
    colors = ["#2563eb", "#059669", "#d97706", "#7c3aed", "#e11d48"]
    lines = ['<?xml version="1.0" encoding="UTF-8"?>',
             '<project name="Employee Attendance Management System" company="Project Management in Data Science" '
             'webLink="" view-date="2026-12-07" view-index="0" gantt-divider-location="420" resource-divider-location="300" '
             'version="3.2" locale="en_US">',
             '<description><![CDATA[Remaining work from the working prototype (M0, 11 Dec 2026) to the go-live decision '
             '(30 Dec 2026). Deadline: 1 Jan 2027. Allocation of owners is a proposal.]]></description>',
             '<view zooming-state="default:2" id="gantt-chart"/>', '<view id="resource-table"/>',
             '<calendars><day-types><day-type id="0"/><day-type id="1"/>'
             '<default-week id="1" name="default" sun="1" mon="0" tue="0" wed="0" thu="0" fri="0" sat="1"/>'
             '<only-show-weekends value="false"/><overriden-day-types/><days/></day-types></calendars>',
             '<tasks empty-milestones="true">']
    def deps(key):
        return "".join(f'<depend id="{ids[s_]}" type="2" difference="0" hardness="Strong"/>' for s_ in succ[key])
    lines.append(f'<task id="0" name="M0 Working prototype + 76 passing tests" color="#1f2937" meeting="true" '
                 f'start="2026-12-11" duration="0" complete="100" expand="true">{deps("M0")}</task>')
    for t in TASKS:
        a, b = d(t[2]), d(t[3])
        lines.append(f'<task id="{ids[t[0]]}" name="{escape(t[0] + " " + t[1])}" color="{colors[t[4]]}" meeting="false" '
                     f'start="{t[2]}" duration="{workdays(a, b)}" complete="0" expand="true">{deps(t[0])}</task>')
    lines.append('</tasks>')
    lines.append('<resources>')
    for k, name in enumerate(TEAM):
        lines.append(f'<resource id="{k}" name="{escape(name)}" function="Default:0" contacts="" phone=""/>')
    lines.append('</resources>')
    lines.append('<allocations>')
    for t in TASKS:
        lines.append(f'<allocation task-id="{ids[t[0]]}" resource-id="{t[4]}" function="Default:0" responsible="true" load="100.0"/>')
    lines.append('</allocations>')
    lines.append('<vacations/><previous/><roles roleset-name="Default"/>')
    lines.append('</project>')
    out = os.path.join(ROOT, "project")
    os.makedirs(out, exist_ok=True)
    with open(os.path.join(out, "attendance-system.gan"), "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    print("wrote project/attendance-system.gan")


if __name__ == "__main__":
    gan_file()
    ishikawa()
    architecture()
    communication()
    observer_class()
    erd()
    class_diagram()
    use_case()
    sequences()
    gantt()
    resources()
