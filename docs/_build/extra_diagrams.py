"""Extra figures for the report: brainstorming board (TP2), domain class diagram (TP5),
employee ID encoding, WBS. Also writes the brainstorming tables as Markdown (brainstorm_tables.md)
so the document and the board come from the same data."""
import os
from matplotlib.patches import FancyBboxPatch, Rectangle

from diagrams import canvas, save, box, arrow, INK, BLUE, LIGHT, GREEN, AMBER, ROSE, GRAY, VIOLET, ROOT

MEMBERS = ["Abdenour Benkorich", "Mohamed Bessafi", "Youcef Belkalai", "Abdelkrim Fatis", "Abderrahman Belkhoudia"]
MCOL = ["#bfdbfe", "#bbf7d0", "#fed7aa", "#ddd6fe", "#fecdd3"]
THEMES = ["People", "Process", "Technology", "Information"]

# (member index, round, theme, C=cause / S=solution, idea)
IDEAS = [
    (0, 1, "Process", "C", "Paper / Excel sheets consolidated by hand at month end"),
    (0, 1, "Information", "S", "Dashboards per role (HR, manager, management)"),
    (0, 2, "Process", "S", "Written lateness policy: per schedule, configurable grace"),
    (0, 2, "People", "C", "Managers learn about lateness too late to act"),
    (1, 1, "Technology", "S", "Web application on the company LAN (3-tier)"),
    (1, 1, "People", "C", "Proxy check-in: a colleague signs for an absent employee"),
    (1, 2, "Technology", "S", "Check-in only from registered office PCs on the company network"),
    (1, 2, "Process", "S", "Corrections reviewed by HR, never by the requester"),
    (2, 1, "People", "S", "Simple one-click check-in / check-out screen"),
    (2, 1, "Information", "C", "Employees cannot see their own attendance"),
    (2, 2, "Technology", "S", "QR code + phone as optional strong mode"),
    (2, 2, "People", "S", "Short training session before go-live"),
    (3, 1, "Information", "C", "Missing times recorded as 0 or guessed"),
    (3, 1, "Technology", "S", "Central MySQL database with integrity rules"),
    (3, 2, "Information", "S", "Excel import with a data-quality report"),
    (3, 2, "Process", "C", "Corrections made without any trace"),
    (4, 1, "Technology", "S", "Real-time notifications to HR (Observer pattern)"),
    (4, 1, "Process", "C", "Forgotten check-outs discovered weeks later"),
    (4, 2, "Technology", "S", "Biometric / RFID terminal at the entrance"),
    (4, 2, "Process", "S", "Append-only audit log of every change"),
]
ROLES = {0: "facilitator", 2: "recorder", 4: "timekeeper"}


def wrap(text, n):
    words, lines, cur = text.split(), [], ""
    for w in words:
        if len(cur) + len(w) + 1 > n:
            lines.append(cur)
            cur = w
        else:
            cur = (cur + " " + w).strip()
    lines.append(cur)
    return lines


def brainstorming_board():
    fig, ax = canvas(17, 11.5, "Brainstorming board (TP2) - ideas by theme, colour = team member")
    colw, x0, top = 40, 5, 104
    for k, th in enumerate(THEMES):
        x = x0 + k * colw
        ax.add_patch(Rectangle((x, 14), colw - 3, top - 14, fc="#f9fafb", ec="#9ca3af", lw=1))
        ax.text(x + (colw - 3) / 2, top - 3, th, ha="center", va="center", fontsize=13, fontweight="bold", color=INK)
        items = [i for i in IDEAS if i[2] == th]
        y = top - 9
        for m, rnd, _, kind, text in sorted(items, key=lambda i: (i[3], i[1], i[0])):
            lines = wrap(text, 30)
            h = 3.2 + 1.9 * len(lines)
            ax.add_patch(FancyBboxPatch((x + 2, y - h), colw - 7, h, boxstyle="round,pad=0.02,rounding_size=0.6",
                                        fc=MCOL[m], ec="#6b7280", lw=0.6))
            tag = "CAUSE" if kind == "C" else "SOLUTION"
            ax.text(x + 3.2, y - 1.6, f"{tag} · round {rnd}", fontsize=6.8, color="#b91c1c" if kind == "C" else "#065f46",
                    fontweight="bold", va="center")
            for j, ln in enumerate(lines):
                ax.text(x + 3.2, y - 3.6 - 1.9 * j, ln, fontsize=8.2, color=INK, va="center")
            y -= h + 1.6
    # legend
    for m, name in enumerate(MEMBERS):
        lx = 5 + m * 32
        ax.add_patch(FancyBboxPatch((lx, 5), 3.5, 3.5, boxstyle="round,pad=0.02,rounding_size=0.4", fc=MCOL[m], ec="#6b7280", lw=0.6))
        role = f" ({ROLES[m]})" if m in ROLES else ""
        ax.text(lx + 5, 6.8, name + role, fontsize=8.3, va="center", color=INK)
    ax.text(85, 1.2, "Two rounds, one idea-turn per member per round, no criticism during generation. "
            "Allocation of ideas to members is a reconstruction to be confirmed by each member.",
            ha="center", fontsize=7.8, style="italic", color="#4b5563")
    save(fig, "brainstorming-board.png")


def brainstorm_markdown():
    out = ["| Round | Member | Theme | Cause / solution | Idea |", "|---:|---|---|---|---|"]
    for rnd in (1, 2):
        for m in range(5):
            for i in IDEAS:
                if i[0] == m and i[1] == rnd:
                    out.append(f"| {rnd} | {MEMBERS[m]} | {i[2]} | {'Cause' if i[3] == 'C' else 'Solution'} | {i[4]} |")
    out += ["", "| Theme | Causes | Solutions |", "|---|---|---|"]
    for th in THEMES:
        c = "<br>".join(i[4] for i in IDEAS if i[2] == th and i[3] == "C") or "-"
        s = "<br>".join(i[4] for i in IDEAS if i[2] == th and i[3] == "S") or "-"
        out.append(f"| {th} | {c} | {s} |")
    out += ["", "| Member | Ideas | Causes | Solutions |", "|---|---:|---:|---:|"]
    for m, name in enumerate(MEMBERS):
        mine = [i for i in IDEAS if i[0] == m]
        out.append(f"| {name} | {len(mine)} | {sum(i[3] == 'C' for i in mine)} | {sum(i[3] == 'S' for i in mine)} |")
    with open(os.path.join(os.path.dirname(__file__), "brainstorm_tables.md"), "w") as f:
        f.write("\n".join(out) + "\n")
    print("wrote brainstorm_tables.md")


def domain_class_diagram():
    fig, ax = canvas(17, 12.5, "Domain class diagram (TP5) - business classes, associations and multiplicities")
    B = {}
    B["Department"] = box(ax, 4, 117, 34, 15, "Department", ["- departmentId: String", "- name: String", "--",
                                                            "+ getEmployees(): List", "+ getManager(): Employee"])
    B["WorkSchedule"] = box(ax, 128, 117, 38, 19, "WorkSchedule", ["- scheduleId: String", "- startTime, endTime: Time",
                                                                  "- plannedHours: decimal", "- graceMinutes: int", "--",
                                                                  "+ crossesMidnight(): boolean", "+ shiftFor(date): Shift"])
    B["Employee"] = box(ax, 62, 117, 40, 25, "Employee", ["- employeeId: String  {E0001}", "- fullName: String", "- jobTitle: String",
                                                        "- employmentType", "- hireDate: Date", "- status: ACTIVE|INACTIVE",
                                                        "- phone (encrypted)", "--", "+ checkIn(): AttendanceRecord",
                                                        "+ checkOut()", "+ requestCorrection(...)"])
    B["UserAccount"] = box(ax, 4, 86, 34, 19, "UserAccount", ["- username: String", "- passwordHash (BCrypt)", "- role: Role",
                                                            "- active, lockedUntil", "--", "+ authenticate(pwd)",
                                                            "+ changePassword(...)"])
    B["Role"] = box(ax, 4, 52, 34, 15, "Role", ["EMPLOYEE", "DEPT_MANAGER", "HR_MANAGER, HR_ASSISTANT", "IT_ADMIN, MANAGEMENT"],
                    stereo="<<enumeration>>", fill=GRAY, edge="#6b7280")
    B["AttendanceRecord"] = box(ax, 62, 80, 40, 27, "AttendanceRecord", ["- workDate: Date", "- arrivalTime: DateTime [0..1]",
                                                                      "- departureTime: DateTime [0..1]", "- status: Status",
                                                                      "- lateMinutes, earlyLeaveMinutes", "- workedMinutes [0..1]",
                                                                      "- corrected: boolean", "--", "+ computeLateness()",
                                                                      "+ computeStatus()", "+ close()"])
    B["Workstation"] = box(ax, 128, 86, 38, 17, "Workstation", ["- name, location: String", "- tokenHash (SHA-256)",
                                                              "- active: boolean", "--", "+ verify(token, ip): boolean",
                                                              "+ assignTo(e: Employee)"])
    B["CorrectionRequest"] = box(ax, 128, 56, 38, 21, "CorrectionRequest", ["- requestedArrival [0..1]", "- requestedDeparture [0..1]",
                                                                           "- reason: String",
                                                                           "- status: PENDING|APPROVED|", "   REJECTED|CANCELLED", "--",
                                                                           "+ approve(by, comment)", "+ reject(by, comment)"])
    B["AttendanceCorrection"] = box(ax, 62, 40, 40, 19, "AttendanceCorrection", ["- oldArrival, oldDeparture", "- newArrival, newDeparture",
                                                                              "- oldStatus, newStatus", "- reason: String",
                                                                              "- correctedAt: DateTime", "{append-only}"],
                                    fill=AMBER, edge="#d97706")
    B["Notification"] = box(ax, 4, 30, 34, 15, "Notification", ["- type, severity", "- title, message", "- read: boolean", "--",
                                                              "+ markRead()"])
    B["AuditLog"] = box(ax, 128, 28, 38, 17, "AuditLog", ["- occurredAt, action", "- actor: UserAccount", "- entity, details", "- prevHash, rowHash",
                                                        "{append-only, hash chain}"], fill=ROSE, edge="#e11d48")

    def assoc(p1, p2, m1, m2, name=None, pos=0.5, rad=0.0, off=(0, 0.9)):
        arrow(ax, p1, p2, name, style="-", color="#374151", label_pos=pos, rad=rad, fs=7.5, offset=off)
        for (px, py), (qx, qy), m in ((p1, p2, m1), (p2, p1, m2)):
            dx, dy = qx - px, qy - py
            d = (dx * dx + dy * dy) ** 0.5 or 1
            ax.text(px + dx / d * 4.2 + (-dy / d) * 1.6, py + dy / d * 4.2 + (dx / d) * 1.6, m, fontsize=8, color=BLUE,
                    fontweight="bold", ha="center", va="center")

    e, d, s, u, r = B["Employee"], B["Department"], B["WorkSchedule"], B["UserAccount"], B["Role"]
    a, w, cr, ac = B["AttendanceRecord"], B["Workstation"], B["CorrectionRequest"], B["AttendanceCorrection"]
    n, al = B["Notification"], B["AuditLog"]
    assoc((38, 110), (62, 110), "1", "0..*", "belongs to")                       # R2
    assoc((102, 110), (128, 110), "0..*", "1", "follows")                       # R3
    assoc((80, 92), (80, 80), "1", "0..*", "has", off=(-5, 0))                               # R4/R5
    assoc((62, 98), (38, 80), "0..1", "0..1", "has account", pos=0.45)
    assoc((21, 67), (21, 52), "0..*", "1", "has role", off=(-6, 0))
    assoc((128, 78), (102, 70), "0..*", "0..1", "check-in from", pos=0.5)
    assoc((102, 60), (128, 48), "1", "0..*", "concerns", pos=0.45)
    assoc((80, 53), (80, 40), "1", "0..*", "history (R8)", off=(-8, 0))
    assoc((128, 40), (102, 33), "0..1", "0..*", "applied as", pos=0.5)
    # UserAccount 1 - 0..* Notification, routed along the left margin
    ax.plot([4, 1.2, 1.2, 4], [69, 69, 16.5, 16.5], color="#374151", lw=1.1)
    ax.text(2.6, 70.8, "1", fontsize=8, color=BLUE, fontweight="bold", ha="center")
    ax.text(2.2, 13.2, "0..*", fontsize=8, color=BLUE, fontweight="bold", ha="left")
    ax.text(1.2, 47, "receives", fontsize=7.5, color="#374151", rotation=90, ha="center", va="center",
            bbox=dict(fc="white", ec="none", pad=0.6))
    ax.text(85, 6, "Each class maps to one table (chapter 9). R1 = employeeId is the identifier; R2-R8 are shown on the associations.",
            ha="center", fontsize=8, style="italic", color="#4b5563")
    save(fig, "domain-class-diagram.png")


def id_encoding():
    fig, ax = canvas(15, 5.4, "Employee identifier encoding")
    parts = [("E", "Entity prefix", "always 'E' = employee", "#bfdbfe"),
             ("0", "Sequence", "4 digits, zero-padded", "#bbf7d0"), ("0", "", "", "#bbf7d0"),
             ("4", "", "", "#bbf7d0"), ("2", "", "", "#bbf7d0")]
    x = 22
    for k, (ch, _, _, col) in enumerate(parts):
        ax.add_patch(FancyBboxPatch((x + k * 11, 26), 9, 12, boxstyle="round,pad=0.02,rounding_size=0.6", fc=col, ec=INK, lw=1.2))
        ax.text(x + k * 11 + 4.5, 32, ch, ha="center", va="center", fontsize=26, fontweight="bold", family="DejaVu Sans Mono")
    ax.annotate("", xy=(22, 22), xytext=(31, 22), arrowprops=dict(arrowstyle="-", color=INK))
    ax.text(26.5, 18.5, "prefix\n'E' = employee", ha="center", va="top", fontsize=8.5)
    ax.annotate("", xy=(33, 22), xytext=(75, 22), arrowprops=dict(arrowstyle="-", color=INK))
    ax.text(54, 18.5, "sequence number 0001-9999\nassigned once, never reused", ha="center", va="top", fontsize=8.5)
    rows = [("Employee", "E0042", "^E[0-9]{4}$", "primary key, badges, reports"),
            ("Login (demo)", "e0042", "lower-case ID", "derived from the ID"),
            ("Department", "D03", "^D[0-9]{2}$", "D01-D12"),
            ("Schedule", "DAY-0830 / SHIFT-1400", "type-HHMM", "start time inside the code")]
    ax.text(92, 44, "Related codes", fontsize=10, fontweight="bold", color=INK)
    for j, (a, b, c, d) in enumerate(rows):
        y = 38 - j * 7
        ax.text(92, y, a, fontsize=8.5, fontweight="bold", color=INK)
        ax.text(112, y, b, fontsize=8.5, family="DejaVu Sans Mono", color=BLUE)
        ax.text(112, y - 3, c + "  -  " + d, fontsize=7.5, color="#4b5563")
    ax.text(75, 3, "The ID carries no department, year or person: an employee who changes department keeps the same ID.",
            ha="center", fontsize=8.5, style="italic", color="#4b5563")
    save(fig, "id-encoding.png")


def wbs():
    fig, ax = canvas(17, 7.6, "Work breakdown structure - whole project")
    box(ax, 62, 70, 46, 6, "Employee Attendance Management System", fill=VIOLET, edge="#7c3aed", title_size=10)
    groups = [
        ("1 Initiation (TD0)", ["1.1 Problem & symptoms", "1.2 Ishikawa", "1.3 Stakeholders", "1.4 SMART objective"]),
        ("2 Requirements (TD1, TP2)", ["2.1 Stakeholder forms", "2.2 Brainstorming", "2.3 Decision matrix", "2.4 SRS (FR/NFR)",
                                       "2.5 Use cases"]),
        ("3 Planning (TP4)", ["3.1 WBS & estimates", "3.2 Gantt & critical path", "3.3 Resources & RACI", "3.4 Risks & budget"]),
        ("4 Design (TP5, TP6)", ["4.1 Architecture 3-tier", "4.2 Class & sequence UML", "4.3 Database & ERD", "4.4 ID encoding",
                                 "4.5 Protocols (TCP/REST)"]),
        ("5 Build", ["5.1 Backend & security", "5.2 Frontend (React)", "5.3 Excel import", "5.4 TCP server & clients",
                     "5.5 Observer (TP7)"]),
        ("6 Test", ["6.1 Unit tests", "6.2 Integration tests", "6.3 Manual UI tests", "6.4 Load test", "6.5 LAN test"]),
        ("7 Deploy & close", ["7.1 Pilot", "7.2 Training", "7.3 Report", "7.4 Presentation", "7.5 Go-live decision"]),
    ]
    gw = 22.5
    for k, (g, items) in enumerate(groups):
        x = 3 + k * (gw + 1.6)
        box(ax, x, 58, gw, 6, g, fill=LIGHT, edge=BLUE, title_size=7.6)
        arrow(ax, (85, 64), (x + gw / 2, 58), style="-", color="#9ca3af", lw=0.8)
        for j, it in enumerate(items):
            todo = k == 6 or it[:3] in ("6.4", "6.5")
            box(ax, x + 1.5, 49.5 - j * 8, gw - 3, 6, it, fill=AMBER if todo else GREEN,
                edge="#d97706" if todo else "#059669", title_size=7.6)
    ax.text(85, 4, "Green = done by the prototype milestone (11 Dec 2026); amber = remaining until 30 Dec 2026.",
            ha="center", fontsize=8, style="italic", color="#4b5563")
    save(fig, "wbs.png")


if __name__ == "__main__":
    brainstorming_board()
    brainstorm_markdown()
    domain_class_diagram()
    id_encoding()
    wbs()
