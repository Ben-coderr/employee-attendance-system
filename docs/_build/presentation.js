// Builds docs/report/Presentation.pptx. Run: cd docs/_build && node presentation.js
const fs = require("fs");
const path = require("path");
const pptxgen = require("pptxgenjs");

const DOCS = path.resolve(__dirname, "..");
const OUT = path.join(DOCS, "report", "Presentation.pptx");
const SKILL_THEME = process.env.APPLY_THEME_JS; // optional path to apply_theme.js

const THEME = {
  name: "Pointage",
  headFontFace: "Cambria",
  bodyFontFace: "Calibri",
  colors: {
    dk1: "1B2631", lt1: "FFFFFF", dk2: "0F3D3E", lt2: "EEF5F4",
    accent1: "0F6E6A", accent2: "F2A541", accent3: "C8553D", accent4: "5B7DB1", accent5: "7A9E7E", accent6: "8E6C8A",
    hlink: "0F6E6A", folHlink: "5B7DB1",
  },
};
const HEX = THEME.colors;

const pres = new pptxgen();
pres.layout = "LAYOUT_16x9"; // 10 x 5.625 in
pres.theme = { headFontFace: THEME.headFontFace, bodyFontFace: THEME.bodyFontFace };
pres.title = "Employee Attendance Management System";
pres.author = "Project team";
const C = pres.SchemeColor;

// ---------------------------------------------------------------- layouts
pres.defineSlideMaster({
  title: "TITLE", background: { color: HEX.dk2 },
  objects: [
    { placeholder: { options: { name: "title", type: "title", x: 0.6, y: 1.35, w: 8.8, h: 1.3, fontSize: 38, bold: true, color: C.background1, fontFace: THEME.headFontFace, valign: "bottom" }, text: "" } },
    { placeholder: { options: { name: "body", type: "body", x: 0.6, y: 2.75, w: 8.8, h: 2.3, fontSize: 16, color: C.background2, valign: "top" }, text: "" } },
  ],
});
pres.defineSlideMaster({
  title: "CONTENT", background: { color: HEX.lt1 },
  margin: [0.5, 0.5, 0.5, 0.5],
  objects: [
    { placeholder: { options: { name: "title", type: "title", x: 0.5, y: 0.25, w: 7.4, h: 0.7, fontSize: 22, bold: true, color: C.text2, fontFace: THEME.headFontFace, valign: "middle", margin: 0 }, text: "" } },
    { placeholder: { options: { name: "speaker", type: "body", x: 7.95, y: 0.38, w: 1.55, h: 0.42, fontSize: 10, color: C.accent1, align: "right", valign: "middle", italic: true, margin: 0 }, text: "" } },
    { text: { text: "Employee Attendance Management System", options: { x: 0.5, y: 5.25, w: 6, h: 0.25, fontSize: 9, color: "7B8794", margin: 0 } } },
  ],
  slideNumber: { x: 9.1, y: 5.25, w: 0.4, h: 0.25, fontSize: 9, color: "7B8794", align: "right" },
});

// ---------------------------------------------------------------- helpers
function png(rel) {
  const file = path.join(DOCS, rel);
  const b = fs.readFileSync(file);
  return { path: file, w: b.readUInt32BE(16), h: b.readUInt32BE(20) };
}
function fitImage(slide, rel, x, y, w, h, name) {
  const im = png(rel);
  const r = Math.min(w / im.w, h / im.h);
  const iw = im.w * r, ih = im.h * r;
  slide.addImage({ path: im.path, x: x + (w - iw) / 2, y: y + (h - ih) / 2, w: iw, h: ih, altText: name, objectName: name });
}
function content(section, title, speaker) {
  const s = pres.addSlide({ masterName: "CONTENT", sectionTitle: section });
  s.addText(title, { placeholder: "title" });
  s.addText(speaker, { placeholder: "speaker" });
  return s;
}
function stat(slide, x, y, w, value, label, color = C.accent1) {
  slide.addShape(pres.shapes.ROUNDED_RECTANGLE, { x, y, w, h: 1.15, fill: { color: C.background2 }, line: { color: C.background2 }, rectRadius: 0.08, objectName: "stat " + label });
  slide.addText(value, { x: x + 0.15, y: y + 0.08, w: w - 0.3, h: 0.6, fontSize: 28, bold: true, color, fontFace: THEME.headFontFace, margin: 0, isTextBox: true });
  slide.addText(label, { x: x + 0.15, y: y + 0.68, w: w - 0.3, h: 0.42, fontSize: 11, color: C.text1, margin: 0, valign: "top", isTextBox: true });
}
function bullets(slide, items, x, y, w, h, size = 14) {
  slide.addText(items.map((t, i) => {
    const runs = typeof t === "string" ? [{ text: t }] : t;
    return runs.map((r, k) => ({ text: r.text, options: { ...(r.options || {}), bullet: k === 0 ? { indent: 14 } : undefined, breakLine: k === runs.length - 1 && i < items.length - 1, paraSpaceAfter: 6 } }));
  }).flat(), { x, y, w, h, fontSize: size, color: C.text1, valign: "top", margin: 0, isTextBox: true });
}
function card(slide, x, y, w, h, head, text, color = C.accent1) {
  slide.addShape(pres.shapes.ROUNDED_RECTANGLE, { x, y, w, h, fill: { color: C.background2 }, line: { color: C.background2 }, rectRadius: 0.08, objectName: "card " + head });
  slide.addShape(pres.shapes.OVAL, { x: x + 0.15, y: y + 0.17, w: 0.3, h: 0.3, fill: { color }, line: { color }, objectName: "dot " + head });
  slide.addText(head, { x: x + 0.55, y: y + 0.12, w: w - 0.7, h: 0.4, fontSize: 14, bold: true, color: C.text2, margin: 0, valign: "middle", isTextBox: true });
  slide.addText(text, { x: x + 0.2, y: y + 0.58, w: w - 0.4, h: h - 0.68, fontSize: 12, color: C.text1, margin: 0, valign: "top", isTextBox: true });
}
const tableOpts = (x, y, w, colW) => ({ x, y, w, colW, fontSize: 11, fontFace: THEME.bodyFontFace, color: HEX.dk1, border: { type: "solid", pt: 0.5, color: "C9D6D5" }, margin: [3, 5, 3, 5], valign: "middle" });
const th = (t) => ({ text: t, options: { bold: true, color: HEX.lt1, fill: { color: HEX.accent1 } } });

// ---------------------------------------------------------------- 1 title
pres.addSection({ title: "Opening" });
let s = pres.addSlide({ masterName: "TITLE", sectionTitle: "Opening" });
s.addText("Employee Attendance Management System", { placeholder: "title" });
s.addText([
  { text: "Système de Gestion de Pointage des Employés", options: { italic: true, breakLine: true } },
  { text: "Project Management in Data Science - final presentation, December 2026", options: { breakLine: true } },
  { text: " ", options: { breakLine: true } },
  { text: "Abdenour Benkorich (PM) · Mohamed Bessafi · Youcef Belkalai · Abdelkrim Fatis · Abderrahman Belkhoudia", options: { fontSize: 13 } },
], { placeholder: "body" });
s.addNotes("Abdenour: introduce the team and the plan of the talk - problem and plan (Abdenour), architecture and rules (Mohamed), interface (Youcef), data (Abdelkrim), communication and tests (Abderrahman), results and next steps (Abdenour). About 20 minutes plus questions.");

// ---------------------------------------------------------------- Abdenour
pres.addSection({ title: "Problem and plan" });
s = content("Problem and plan", "Attendance is tracked by hand and cannot be trusted", "Abdenour");
stat(s, 0.5, 1.2, 2.1, "1 049", "late days in 5 weeks (20.1 %)", C.accent3);
stat(s, 2.75, 1.2, 2.1, "86", "days without check-out: unknown hours", C.accent3);
stat(s, 5.0, 1.2, 2.1, "19", "late days hidden by the status column", C.accent2);
stat(s, 7.25, 1.2, 2.25, "240", "employees, 12 departments, 4 shifts");
bullets(s, [
  "Paper sheets and spreadsheets consolidated by hand at month end",
  "A predictable code lets a colleague clock in for someone else",
  "Corrections leave no trace; managers learn about lateness too late",
], 0.5, 2.7, 5.2, 2.2, 14);
card(s, 6.0, 2.7, 3.5, 2.15, "Objective (SMART)", "Before 1 January 2027, a web application on the company network records check-in/out of all 237 active employees from registered PCs, computes lateness per schedule and gives HR live dashboards and monthly reports.");
s.addNotes("Numbers from the course dataset (synthetic, 5 Oct - 3 Nov 2026). The 19 'Missing departure' days are also late: a single status column hides them.");

s = content("Problem and plan", "Root causes: people, process, technology, data", "Abdenour");
fitImage(s, "diagrams/ishikawa.png", 0.5, 1.05, 6.0, 4.0, "Ishikawa diagram");
card(s, 6.75, 1.1, 2.75, 1.85, "Main causes", "No proof of presence, manual consolidation, no correction workflow, no alerts to managers.");
card(s, 6.75, 3.1, 2.75, 1.85, "Not a cause", "Transport mode and commute distance: the data is synthetic, they stay hypotheses.", C.accent2);
s.addNotes("Ishikawa with six branches. Be explicit that the dataset is synthetic.");

s = content("Problem and plan", "Brainstorming: 20 ideas by theme and by member", "Abdenour");
fitImage(s, "diagrams/brainstorming-board.png", 0.5, 1.05, 5.9, 4.05, "Brainstorming board");
s.addTable([
  [th("Member"), th("Ideas"), th("Causes"), th("Solutions")],
  ["Abdenour (facilitator)", "4", "2", "2"], ["Mohamed", "4", "1", "3"], ["Youcef (recorder)", "4", "1", "3"],
  ["Abdelkrim", "4", "2", "2"], ["Abderrahman (timekeeper)", "4", "1", "3"],
], tableOpts(6.6, 1.15, 2.9, [1.45, 0.45, 0.5, 0.5]));
s.addText("Themes from TP2: People, Process, Technology, Information. Each idea is a cause or a solution.", { x: 6.6, y: 3.6, w: 2.9, h: 1.0, fontSize: 12, color: C.text1, margin: 0, valign: "top", isTextBox: true });
s.addNotes("Explain the rules: two rounds, 2 minutes per turn, no criticism. Each member confirms the ideas attributed to them before the presentation.");

s = content("Problem and plan", "Decision: web app, check-in from company PCs", "Abdenour");
s.addTable([
  [th("Solution"), th("Impact"), th("Cost"), th("Feasib."), th("Time"), th("Total")],
  ["Web application (3-tier)", "5", "5", "5", "4", "19"],
  ["Central SQL database", "5", "5", "5", "4", "19"],
  ["Check-in from registered office PCs", "4", "5", "5", "4", "18"],
  ["Correction requests + audit", "5", "5", "4", "4", "18"],
  ["QR code + phone", "4", "4", "3", "3", "14"],
  ["Biometric / RFID terminal", "5", "1", "2", "1", "9"],
], tableOpts(0.5, 1.15, 5.6, [2.6, 0.6, 0.55, 0.65, 0.55, 0.65]));
card(s, 6.35, 1.15, 3.15, 1.7, "Hybrid check-in", "Accepted only from a registered company PC (secret token, SHA-256) on the company network. No new hardware.");
card(s, 6.35, 3.05, 3.15, 1.8, "Limit we accept", "Proves where, not who. QR + phone stays an optional stronger mode; biometrics excluded (cost, delay).", C.accent2);
s.addNotes("Scores 1-5; for cost and time 5 = cheap / fast.");

s = content("Problem and plan", "Requirements: 52 functional, 15 non-functional", "Abdenour");
fitImage(s, "diagrams/use-case.png", 0.5, 1.05, 5.4, 4.05, "Use case diagram");
bullets(s, [
  "6 roles: employee, department manager, HR manager, HR assistant, management, IT administrator",
  "Each requirement has an acceptance criterion and a test id",
  "Traceability matrix links TD0-TP7 and the dataset to code and tests",
  "6 use cases described (check-in, check-out, request, review, import, TCP)",
], 6.15, 1.2, 3.35, 3.8, 13);
s.addNotes("SRS follows ISO/IEC/IEEE 29148 style. Chapter 4 and 5 of the report.");

s = content("Problem and plan", "Plan: critical path to the decision on 30 Dec", "Abdenour");
fitImage(s, "diagrams/gantt.png", 0.5, 1.0, 6.3, 3.0, "Gantt chart");
stat(s, 7.0, 1.05, 2.5, "66.8 p-d", "PERT expected effort (σ 4.4)");
stat(s, 7.0, 2.35, 2.5, "220 440 DA", "estimated investment, no licence or hardware");
stat(s, 7.0, 3.65, 2.5, "17 months", "payback (assumptions to validate)", C.accent2);
s.addText("Critical path: M0 → T02 backend review → T06 LAN test → T07 pilot → T08 fixes → T10 rehearsal → T11 decision", { x: 0.5, y: 4.2, w: 6.3, h: 0.7, fontSize: 12, color: C.text1, margin: 0, isTextBox: true });
s.addNotes("Show the .gan file in GanttProject if asked. Budget and ROI are estimates with stated assumptions (chapter 13).");

// ---------------------------------------------------------------- Mohamed
pres.addSection({ title: "Architecture and rules" });
s = content("Architecture and rules", "Three tiers on the company network, no cloud", "Mohamed");
fitImage(s, "diagrams/architecture.png", 0.5, 1.0, 6.2, 4.1, "Architecture");
card(s, 6.9, 1.1, 2.6, 1.15, "Presentation", "React + TypeScript, served by the backend");
card(s, 6.9, 2.4, 2.6, 1.15, "Application", "Spring Boot 3: REST, security, rules, TCP");
card(s, 6.9, 3.7, 2.6, 1.15, "Data", "MySQL 8: constraints R1-R8, triggers");
s.addNotes("Why 3-tier: employees never hold DB credentials, rules live in one place, runs on one company server.");

s = content("Architecture and rules", "Check-in: four checks, then the server time", "Mohamed");
const steps = [["1", "Signed-in, active employee"], ["2", "Registered PC (token cookie)"], ["3", "Company network (CIDR)"], ["4", "Working day, shift window"]];
steps.forEach(([n, t], i) => {
  const x = 0.5 + i * 2.3;
  s.addShape(pres.shapes.OVAL, { x, y: 1.2, w: 0.55, h: 0.55, fill: { color: C.accent1 }, line: { color: C.accent1 }, objectName: "step " + n });
  s.addText(n, { x, y: 1.2, w: 0.55, h: 0.55, fontSize: 18, bold: true, color: C.background1, align: "center", valign: "middle", margin: 0, isTextBox: true });
  s.addText(t, { x: x + 0.65, y: 1.15, w: 1.55, h: 0.65, fontSize: 12, color: C.text1, margin: 0, valign: "middle", isTextBox: true });
});
card(s, 0.5, 2.2, 4.4, 2.7, "Lateness rule", "Computed against the employee's own schedule, to the minute, grace 0 by default (configurable).\n08:44 on DAY-0830 → late 14 min.\nNo check-out 2 h after the shift → Missing check-out. Unknown times stay empty, never 0.");
card(s, 5.1, 2.2, 4.4, 2.7, "Security", "BCrypt passwords, lockout after 5 failures, CSRF, role checked on the server for every call, AES-256-GCM for personal data, every refusal audited and reported to HR.", C.accent3);
s.addNotes("Demo: check-in refused from an unregistered browser, accepted after IT registers it.");

s = content("Architecture and rules", "Corrections: traced, reviewed, never silent", "Mohamed");
fitImage(s, "diagrams/seq-correction.png", 0.5, 1.0, 5.6, 4.1, "Correction sequence");
bullets(s, [
  "Employee asks, with a reason; HR approves or rejects",
  "Nobody approves their own request",
  "Old and new values kept (append-only history)",
  "Two reviewers at once: the second gets 409 (optimistic locking)",
  "Database trigger refuses any time change outside a correction",
], 6.35, 1.2, 3.15, 3.8, 13);
s.addNotes("Explain @correction_allowed and the version column.");

// ---------------------------------------------------------------- Youcef
pres.addSection({ title: "User interface" });
s = content("User interface", "One application, a screen for each role", "Youcef");
const shots = [["screenshots/02-employee-dashboard.png", "Employee: My day"], ["screenshots/10-hr-dashboard-2026-10-14.png", "HR: dashboard, 14 Oct"],
  ["screenshots/18-correction-review.png", "HR: review a request"], ["screenshots/20-reports.png", "Management: reports"]];
shots.forEach(([f, cap], i) => {
  const x = 0.5 + (i % 2) * 4.6, y = 1.0 + Math.floor(i / 2) * 2.1;
  fitImage(s, f, x, y, 4.4, 1.7, cap);
  s.addText(cap, { x, y: y + 1.72, w: 4.4, h: 0.3, fontSize: 11, color: C.text2, align: "center", margin: 0, isTextBox: true });
});
s.addNotes("Youcef: React + Mantine, menu built from the role, live updates by Server-Sent Events. Works on a phone (390 px).");

s = content("User interface", "Live demonstration (5 minutes)", "Youcef");
const demo = [["Employee", "Check in late from a registered PC, then request a correction"], ["Department manager", "Sees the late arrival appear live in the team dashboard"],
  ["HR manager", "Approves the request: record corrected, history visible"], ["Management", "Company dashboard and monthly report exported to Excel / PDF"]];
demo.forEach(([who, what], i) => card(s, 0.5 + (i % 2) * 4.6, 1.1 + Math.floor(i / 2) * 1.95, 4.4, 1.75, `${i + 1}. ${who}`, what, i % 2 ? C.accent2 : C.accent1));
s.addNotes("Accounts for the demo: e0001 employee, e0099 manager (Procurement), e0022 HR manager, management. Register the demo PC as admin beforehand.");

// ---------------------------------------------------------------- Abdelkrim
pres.addSection({ title: "Data" });
s = content("Data", "Database: the business rules are in MySQL too", "Abdelkrim");
fitImage(s, "diagrams/erd.png", 0.5, 1.0, 5.4, 4.15, "Entity-relationship diagram");
s.addTable([
  [th("Rule"), th("Constraint")],
  ["R1 unique employee", "primary key"], ["R2/R3 dept, schedule", "NOT NULL + FK"], ["R4/R5 record of employee", "FK"],
  ["R6 departure ≥ arrival", "CHECK"], ["R7 one record / day", "UNIQUE key"], ["R8 who corrected", "NOT NULL + trigger"],
], tableOpts(6.1, 1.1, 3.4, [1.75, 1.65]));
s.addText("Audit log: append-only, SHA-256 hash chain, verifiable from the app.", { x: 6.1, y: 4.1, w: 3.4, h: 0.8, fontSize: 12, color: C.text1, margin: 0, isTextBox: true });
s.addNotes("Demo option: a direct SQL UPDATE of an arrival time is refused by trg_rec_guard_update.");

s = content("Data", "Employee IDs: E + 4 digits, no hidden meaning", "Abdelkrim");
fitImage(s, "diagrams/id-encoding.png", 0.5, 1.0, 9.0, 2.6, "ID encoding");
card(s, 0.5, 3.75, 2.9, 1.25, "Generated", "Next free number when HR adds an employee: E0241");
card(s, 3.55, 3.75, 2.9, 1.25, "Stable", "Never changed or reused; a transfer keeps the ID", C.accent2);
card(s, 6.6, 3.75, 2.9, 1.25, "Validated", "Malformed ID refused; legacy IDs warned at import", C.accent3);
s.addNotes("Why not FIN-2024-017: the department part becomes false after a transfer and a primary key cannot change. Test ENC-01.");

s = content("Data", "Dataset imported with 0 errors, blanks kept", "Abdelkrim");
s.addChart(pres.charts.BAR, [{ name: "Days", labels: ["Present", "Late", "Absent", "Missing departure"], values: [3965, 1030, 133, 86] }], {
  x: 0.5, y: 1.0, w: 5.0, h: 3.9, barDir: "col", showTitle: true, title: "Attendance status (5 214 days)", titleFontSize: 13, titleColor: HEX.dk2,
  titleFontFace: "+mj-lt", showValue: true, dataLabelPosition: "outEnd", dataLabelFontSize: 11, dataLabelColor: HEX.dk1, dataLabelFontFace: "+mn-lt",
  chartColors: [HEX.accent1], catAxisLabelColor: HEX.dk1, valAxisLabelColor: "7B8794", catAxisLabelFontFace: "+mn-lt", valAxisLabelFontFace: "+mn-lt",
  catAxisLabelFontSize: 11, valAxisLabelFontSize: 10, valGridLine: { color: "DDE5E4", size: 0.5 }, catGridLine: { style: "none" }, showLegend: false,
});
stat(s, 5.8, 1.05, 3.7, "240 / 5 214", "employees / records imported, 0 errors, 4 warnings");
stat(s, 5.8, 2.35, 3.7, "133 · 219 · 86", "blank arrivals · departures · hours, kept empty");
card(s, 5.8, 3.65, 3.7, 1.25, "Not for payroll", "worked_hours is kept as legacy data only; 86 days need an HR correction first.", C.accent3);
s.addNotes("Import: SHA-256 duplicate check, structure, keys, formats, consistency, one transaction, issues listed.");

// ---------------------------------------------------------------- Abderrahman
pres.addSection({ title: "Communication and tests" });
s = content("Communication and tests", "TCP server and Observer: HR sees events live", "Abderrahman");
fitImage(s, "diagrams/observer-class.png", 0.5, 1.0, 5.2, 4.1, "Observer class diagram");
s.addText([
  { text: "AUTH|hr|********", options: { breakLine: true } }, { text: "OK|AUTHENTICATED|HR_MANAGER", options: { breakLine: true } },
  { text: "SUBSCRIBE", options: { breakLine: true } }, { text: "OK|SUBSCRIBED|ALL", options: { breakLine: true } },
  { text: "NOTIFICATION|LATE_ARRIVAL|21:32|E0044", options: {} },
], { x: 5.95, y: 1.1, w: 3.55, h: 1.75, fontSize: 11, fontFace: "Courier New", color: C.text1, fill: { color: C.background2 }, margin: 8, valign: "top", isTextBox: true });
bullets(s, [
  "Port 5000, text protocol, same accounts and rights as the web",
  "Subject notifies observers only after the transaction commits",
  "TCP vs RMI vs REST: REST for the web, TCP for TP6/TP7",
], 5.95, 3.05, 3.55, 2.0, 12);
s.addNotes("Demo: start HRNotificationClient, check in late in the browser, the line appears within a second. On macOS use port 5050 (AirPlay uses 5000).");

s = content("Communication and tests", "82 automated tests pass, 16 manual checks", "Abderrahman");
const areas = [["Check-in & workstations", 14], ["Authentication", 9], ["Unit: lateness rules", 8], ["Permissions", 8], ["Database rules", 8],
  ["Corrections", 7], ["TCP & Observer", 7], ["Excel import", 6], ["Unit: security", 5], ["Reports", 4], ["Leave requests", 3], ["Web delivery", 2], ["ID encoding", 1]];
s.addChart(pres.charts.BAR, [{ name: "Tests", labels: areas.map((a) => a[0]).reverse(), values: areas.map((a) => a[1]).reverse() }], {
  x: 0.5, y: 1.0, w: 5.3, h: 4.1, barDir: "bar", showValue: true, dataLabelPosition: "outEnd", dataLabelFontSize: 10, dataLabelColor: HEX.dk1, dataLabelFontFace: "+mn-lt",
  chartColors: [HEX.accent1], catAxisLabelColor: HEX.dk1, catAxisLabelFontSize: 10, catAxisLabelFontFace: "+mn-lt", valAxisHidden: true,
  valGridLine: { style: "none" }, catGridLine: { style: "none" }, showLegend: false,
});
card(s, 6.05, 1.1, 3.45, 1.85, "Real conditions", "Real login and CSRF, MySQL test database rebuilt by Flyway, the real dataset, a controllable clock.");
card(s, 6.05, 3.1, 3.45, 1.85, "Bugs found by testing", "e.g. deactivated user kept a session; built UI not served from the jar; IDs in any format. All fixed with a test.", C.accent3);
s.addNotes("Show 'mvn test' and the generated test report. Not covered yet: load test (planned 14-16 Dec), automated browser tests.");

// ---------------------------------------------------------------- closing
pres.addSection({ title: "Closing" });
s = content("Closing", "Results and honest limits", "Abdenour");
card(s, 0.5, 1.1, 4.4, 3.8, "Delivered", "");
bullets(s, ["Check-in/out from company PCs, lateness per schedule", "Corrections with history and audit chain; leave requests", "Dashboards, reports, Excel / PDF export",
  "Live notifications (web + TCP client)", "240 employees and 5 214 records imported", "82 automated tests, report, manual, guide"], 0.7, 1.7, 4.0, 3.1, 13);
card(s, 5.1, 1.1, 4.4, 3.8, "Limits", "", C.accent2);
bullets(s, ["Proves the place, not the person at the keyboard", "No load test yet; UI tested by hand", "HTTPS and backups set up at deployment",
  "Synthetic data: no conclusion on real employees", "Built with an AI assistant: each member owns and defends a part"], 5.3, 1.7, 4.0, 3.1, 13);
s.addNotes("Be direct about limits: they are in the report too (chapter 17).");

s = pres.addSlide({ masterName: "TITLE", sectionTitle: "Closing" });
s.addText("Next: pilot, then the go-live decision", { placeholder: "title" });
s.addText([
  { text: "14-18 Dec   each member reviews and owns a part; LAN integration test", options: { breakLine: true } },
  { text: "21-24 Dec   pilot with one department on the company network", options: { breakLine: true } },
  { text: "24-28 Dec   fixes from the pilot and user training", options: { breakLine: true } },
  { text: "30 Dec        go-live decision with HR and management - before 1 January 2027", options: { breakLine: true } },
  { text: " ", options: { breakLine: true } },
  { text: "Thank you - questions?", options: { bold: true, fontSize: 20, color: HEX.accent2 } },
], { placeholder: "body" });
s.addNotes("Abdenour closes; each member answers questions on their own part.");

(async () => {
  fs.mkdirSync(path.dirname(OUT), { recursive: true });
  await pres.writeFile({ fileName: OUT });
  if (SKILL_THEME) {
    const { applyTheme } = require(SKILL_THEME);
    await applyTheme(OUT, THEME);
  }
  console.log("wrote", OUT);
})();
