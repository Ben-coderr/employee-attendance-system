// Builds docs/report/Project_Report.docx from the Markdown chapters in docs/.
// Run: cd docs/_build && npm install && node report.js
const fs = require("fs");
const path = require("path");
const {
  Document, Packer, Paragraph, TextRun, HeadingLevel, AlignmentType, Table, TableRow, TableCell, WidthType,
  ShadingType, BorderStyle, ImageRun, PageBreak, TableOfContents, Footer, Header, PageNumber, LevelFormat,
  TabStopType,
} = require("docx");

const DOCS = path.resolve(__dirname, "..");
const OUT = path.join(DOCS, "report", "Project_Report.docx");
const FONT = "Calibri";
const MONO = "Consolas";
const ACCENT = "1F3A93";
const PAGE_W = 11906, MARGIN = 1134; // A4, 2 cm margins
const CONTENT_W = PAGE_W - 2 * MARGIN; // twips (9638)
const CONTENT_PX = Math.floor(CONTENT_W / 1440 * 96); // ≈ 642 px

const TEAM = [
  ["Abdenour Benkorich", "Project manager - requirements, planning, integration"],
  ["Mohamed Bessafi", "Backend - security, attendance rules, corrections (proposed)"],
  ["Youcef Belkalai", "Frontend - React interface, user manual (proposed)"],
  ["Abdelkrim Fatis", "Database, Excel import, data quality, reports (proposed)"],
  ["Abderrahman Belkhoudia", "TCP / Observer, notifications, tests (proposed)"],
];

// chapter files in report order (the test report comes before installation)
const CHAPTERS = [
  "01-introduction.md", "02-problem-analysis.md", "03-brainstorming-decision-matrix.md", "04-requirements-srs.md",
  "05-traceability-matrix.md", "06-architecture.md", "07-communication-protocols.md", "08-observer-pattern.md",
  "09-database.md", "10-uml.md", "11-dataset-analysis.md", "12-data-quality-report.md", "13-project-plan.md",
  "14-team-responsibilities.md", "testing/test-report.md", "15-installation-guide.md", "16-user-manual.md",
  "17-conclusion.md",
];

let figureNo = 0;
let listInstance = 0;

function pngSize(file) {
  const b = fs.readFileSync(file);
  return { w: b.readUInt32BE(16), h: b.readUInt32BE(20), data: b };
}

// ---------------------------------------------------------------- inline Markdown → TextRuns
function inline(text, base = {}) {
  const runs = [];
  text = text.replace(/\[([^\]]+)\]\([^)]+\)/g, "$1"); // links → their text
  const re = /(\*\*[^*]+\*\*|`[^`]+`|(?<![.\w])\*[^*\s][^*]*\*|<br>)/g;
  let last = 0, m;
  const push = (t, o = {}) => { if (t) runs.push(new TextRun({ text: t, font: FONT, ...base, ...o })); };
  while ((m = re.exec(text))) {
    push(text.slice(last, m.index));
    const t = m[0];
    if (t === "<br>") runs.push(new TextRun({ break: 1, font: FONT, ...base }));
    else if (t.startsWith("**")) push(t.slice(2, -2), { bold: true });
    else if (t.startsWith("`")) push(t.slice(1, -1), { font: MONO, size: (base.size || 21) - 2, color: "8B1E3F" });
    else push(t.slice(1, -1), { italics: true });
    last = m.index + t.length;
  }
  push(text.slice(last));
  return runs.length ? runs : [new TextRun({ text: "", font: FONT, ...base })];
}

// ---------------------------------------------------------------- blocks
const border = { style: BorderStyle.SINGLE, size: 4, color: "B8C2D6" };
const borders = { top: border, bottom: border, left: border, right: border };

function table(rows, aligns) {
  const n = rows[0].length;
  // column widths proportional to content length (bounded)
  const len = Array(n).fill(0);
  rows.forEach((r) => r.forEach((c, i) => {
    const longest = Math.max(...c.replace(/\*\*|`/g, "").split("<br>").map((x) => x.length));
    len[i] = Math.max(len[i], Math.min(Math.max(longest, 3), 60));
  }));
  const tot = len.reduce((a, b) => a + b, 0);
  let widths = len.map((l) => Math.max(700, Math.round(CONTENT_W * l / tot)));
  const scale = CONTENT_W / widths.reduce((a, b) => a + b, 0);
  widths = widths.map((w) => Math.floor(w * scale));
  widths[n - 1] += CONTENT_W - widths.reduce((a, b) => a + b, 0);
  const size = n >= 5 ? 16 : 18;
  return new Table({
    width: { size: CONTENT_W, type: WidthType.DXA },
    columnWidths: widths,
    rows: rows.map((r, ri) => new TableRow({
      tableHeader: ri === 0,
      cantSplit: true,
      children: r.map((c, ci) => new TableCell({
        borders,
        width: { size: widths[ci], type: WidthType.DXA },
        shading: ri === 0 ? { fill: ACCENT, type: ShadingType.CLEAR, color: "auto" }
          : (ri % 2 === 0 ? { fill: "F2F5FB", type: ShadingType.CLEAR, color: "auto" } : undefined),
        margins: { top: 50, bottom: 50, left: 90, right: 90 },
        children: [new Paragraph({
          alignment: aligns[ci] === "right" ? AlignmentType.RIGHT : aligns[ci] === "center" ? AlignmentType.CENTER : AlignmentType.LEFT,
          spacing: { before: 0, after: 0 },
          children: inline(c, ri === 0 ? { bold: true, color: "FFFFFF", size } : { size }),
        })],
      })),
    })),
  });
}

function image(rel, alt, baseDir, maxWidthPx = CONTENT_PX) {
  const file = path.resolve(baseDir, rel);
  if (!fs.existsSync(file)) return [new Paragraph({ children: [new TextRun({ text: `[missing image ${rel}]`, color: "C00000" })] })];
  const { w, h, data } = pngSize(file);
  let width = Math.min(maxWidthPx, w);
  let height = Math.round(h * width / w);
  const maxH = 820; // keep figures on one page
  if (height > maxH) { width = Math.round(width * maxH / height); height = maxH; }
  figureNo += 1;
  return [
    new Paragraph({ alignment: AlignmentType.CENTER, keepNext: true, spacing: { before: 120, after: 40 },
      children: [new ImageRun({ type: "png", data, transformation: { width, height }, altText: { title: alt, description: alt, name: alt } })] }),
    new Paragraph({ style: "Caption", alignment: AlignmentType.CENTER, children: [new TextRun({ text: `Figure ${figureNo}: ${alt}` })] }),
  ];
}

// split a Markdown table row on "|" except inside `code` spans or after a backslash
function splitRow(line) {
  const t = line.trim().replace(/^\|/, "").replace(/\|$/, "");
  const cells = [];
  let cur = "", code = false;
  for (let k = 0; k < t.length; k++) {
    const ch = t[k];
    if (ch === "\\" && t[k + 1] === "|") { cur += "|"; k++; continue; }
    if (ch === "`") code = !code;
    if (ch === "|" && !code) { cells.push(cur.trim()); cur = ""; continue; }
    cur += ch;
  }
  cells.push(cur.trim());
  return cells;
}

function parse(md, baseDir, opts = {}) {
  const out = [];
  const lines = md.replace(/\r/g, "").split("\n");
  let i = 0, para = [];
  const flush = () => {
    if (para.length) { out.push(new Paragraph({ children: inline(para.join(" ")), spacing: { after: 120 } })); para = []; }
  };
  while (i < lines.length) {
    const line = lines[i];
    const h = line.match(/^(#{1,4})\s+(.*)$/);
    if (h) {
      flush();
      const level = h[1].length;
      let text = h[2].trim();
      if (level === 1 && opts.title) text = opts.title;
      const H = [HeadingLevel.HEADING_1, HeadingLevel.HEADING_2, HeadingLevel.HEADING_3, HeadingLevel.HEADING_4][level - 1];
      out.push(new Paragraph({ heading: H, pageBreakBefore: level === 1, children: [new TextRun(text.replace(/\[([^\]]+)\]\([^)]+\)/g, "$1").replace(/`/g, ""))] }));
      i++; continue;
    }
    const img = line.match(/^!\[([^\]]*)\]\(([^)]+)\)\s*$/);
    if (img) { flush(); out.push(...image(img[2], img[1], baseDir, opts.screens && img[2].includes("screenshots") ? 560 : CONTENT_PX)); i++; continue; }
    if (line.startsWith("```")) {
      flush(); i++;
      const code = [];
      while (i < lines.length && !lines[i].startsWith("```")) code.push(lines[i++]);
      i++;
      code.forEach((c, k) => out.push(new Paragraph({
        shading: { fill: "F3F4F6", type: ShadingType.CLEAR, color: "auto" },
        spacing: { before: k === 0 ? 80 : 0, after: k === code.length - 1 ? 120 : 0 },
        children: [new TextRun({ text: c || " ", font: MONO, size: 16 })],
      })));
      continue;
    }
    if (line.startsWith("|")) {
      flush();
      const rows = [];
      let aligns = [];
      while (i < lines.length && lines[i].startsWith("|")) {
        const cells = splitRow(lines[i]);
        if (cells.every((c) => /^:?-+:?$/.test(c))) aligns = cells.map((c) => c.endsWith(":") ? (c.startsWith(":") ? "center" : "right") : "left");
        else rows.push(cells);
        i++;
      }
      const n = Math.max(...rows.map((r) => r.length));
      rows.forEach((r) => { while (r.length < n) r.push(""); });
      out.push(table(rows, aligns));
      out.push(new Paragraph({ spacing: { after: 80 }, children: [] }));
      continue;
    }
    if (line.startsWith(">")) {
      flush();
      const q = [];
      while (i < lines.length && lines[i].startsWith(">")) q.push(lines[i++].replace(/^>\s?/, ""));
      out.push(new Paragraph({
        indent: { left: 360 }, spacing: { after: 120 },
        border: { left: { style: BorderStyle.SINGLE, size: 18, color: "D97706", space: 8 } },
        shading: { fill: "FFFBEB", type: ShadingType.CLEAR, color: "auto" },
        children: inline(q.join(" "), { italics: true }),
      }));
      continue;
    }
    const li = line.match(/^(\s*)([-*]|\d+\.)\s+(.*)$/);
    if (li) {
      flush();
      const ordered = /\d/.test(li[2]);
      const inst = ++listInstance;
      while (i < lines.length) {
        const m = lines[i].match(/^(\s*)([-*]|\d+\.)\s+(.*)$/);
        if (!m) break;
        let text = m[3];
        const level = Math.min(Math.floor(m[1].length / 2), 1);
        i++;
        while (i < lines.length && /^\s{2,}\S/.test(lines[i]) && !/^\s*([-*]|\d+\.)\s/.test(lines[i])) text += " " + lines[i++].trim();
        out.push(new Paragraph({
          numbering: { reference: ordered ? "numbers" : "bullets", level, instance: ordered ? inst : undefined },
          spacing: { after: 60 }, children: inline(text),
        }));
      }
      continue;
    }
    if (line.trim() === "") { flush(); i++; continue; }
    para.push(line.trim());
    i++;
  }
  flush();
  return out;
}

// ---------------------------------------------------------------- cover, preface
function cover() {
  const c = [];
  const p = (text, o = {}, pp = {}) => c.push(new Paragraph({ alignment: AlignmentType.CENTER, ...pp, children: [new TextRun({ text, font: FONT, ...o })] }));
  p("Project Management in Data Science", { size: 26, color: "555555" }, { spacing: { before: 1200, after: 120 } });
  p("Course project - TD0, TD1, TP2, TP4, TP5, TP6, TP7", { size: 22, color: "555555" }, { spacing: { after: 900 } });
  p("Employee Attendance Management System", { size: 52, bold: true, color: ACCENT }, { spacing: { after: 160 } });
  p("Système de Gestion de Pointage des Employés", { size: 32, italics: true, color: ACCENT }, { spacing: { after: 500 } });
  p("Project report", { size: 30, bold: true }, { spacing: { after: 900 },
    border: { bottom: { style: BorderStyle.SINGLE, size: 8, color: ACCENT, space: 6 } } });
  p("Team", { size: 26, bold: true }, { spacing: { after: 160 } });
  TEAM.forEach(([n, r]) => c.push(new Paragraph({ alignment: AlignmentType.CENTER, spacing: { after: 60 },
    children: [new TextRun({ text: n, bold: true, size: 24, font: FONT }), new TextRun({ text: "  -  " + r, size: 20, color: "555555", font: FONT })] })));
  p("December 2026", { size: 24 }, { spacing: { before: 900 } });
  return c;
}

function preface() {
  return [
    new Paragraph({ heading: HeadingLevel.HEADING_1, pageBreakBefore: true, children: [new TextRun("About this report")] }),
    ...parse(`This report documents the Employee Attendance Management System built by the team for the course
*Project Management in Data Science*: the analysis (TD0, TD1, TP2), the plan (TP4), the design and the dataset work
(TP5), the communication layer (TP6, TP7), the application itself, its tests and its installation.

Three deliverables go together:

1. **This report** (also available chapter by chapter in \`attendance-system/docs/\`).
2. **The application** in \`attendance-system/\`: Spring Boot backend, React frontend, MySQL database, Java TCP clients.
3. **The presentation** \`docs/report/Presentation.pptx\`.

**Honesty notes.** The software and this documentation were produced with the help of an AI assistant; every member
reviews and defends their part (chapter 14). The dataset is synthetic. Figures marked as estimates or assumptions
(effort, budget, return on investment) must be validated with the company. The allocation of technical parts and the
attribution of brainstorming ideas to members are proposals to be confirmed by the team. Features are described as
working only when a test or a manual check proves it (chapter 15, test report).`, DOCS),
  ];
}

// ---------------------------------------------------------------- document
async function main() {
  const body = [...cover(), ...preface(),
    new Paragraph({ heading: HeadingLevel.HEADING_1, pageBreakBefore: true, children: [new TextRun("Contents")] }),
    new TableOfContents("Contents", { hyperlink: true, headingStyleRange: "1-2" })];
  for (const f of CHAPTERS) {
    const file = path.join(DOCS, f);
    let md = fs.readFileSync(file, "utf8");
    const opts = { screens: f.startsWith("16") };
    if (f === "testing/test-report.md") opts.title = "Testing and test report";
    body.push(...parse(md, path.dirname(file), opts));
  }
  const team = fs.readFileSync(path.join(DOCS, "team", "PLAN.md"), "utf8").replace(/^# .*$/m, "# Appendix A. Team plan");
  body.push(...parse(team, path.join(DOCS, "team")));

  const heading = (size, before, after, color = ACCENT) => ({
    run: { font: FONT, size, bold: true, color }, paragraph: { spacing: { before, after }, keepNext: true, keepLines: true },
  });
  const doc = new Document({
    creator: "Project team",
    title: "Employee Attendance Management System - Project report",
    features: { updateFields: true },
    styles: {
      default: { document: { run: { font: FONT, size: 21 }, paragraph: { spacing: { line: 276 } } } },
      paragraphStyles: [
        { id: "Heading1", name: "Heading 1", basedOn: "Normal", next: "Normal", quickFormat: true, ...heading(36, 0, 240), paragraph: { ...heading(36, 0, 240).paragraph, outlineLevel: 0 } },
        { id: "Heading2", name: "Heading 2", basedOn: "Normal", next: "Normal", quickFormat: true, ...heading(28, 300, 120), paragraph: { ...heading(28, 300, 120).paragraph, outlineLevel: 1 } },
        { id: "Heading3", name: "Heading 3", basedOn: "Normal", next: "Normal", quickFormat: true, ...heading(24, 220, 100, "2F3B52"), paragraph: { ...heading(24, 220, 100).paragraph, outlineLevel: 2 } },
        { id: "Heading4", name: "Heading 4", basedOn: "Normal", next: "Normal", quickFormat: true, ...heading(22, 180, 80, "2F3B52"), paragraph: { ...heading(22, 180, 80).paragraph, outlineLevel: 3 } },
        { id: "Caption", name: "Caption", basedOn: "Normal", next: "Normal", run: { font: FONT, size: 18, italics: true, color: "555555" }, paragraph: { spacing: { before: 0, after: 200 } } },
      ],
    },
    numbering: { config: [
      { reference: "bullets", levels: [
        { level: 0, format: LevelFormat.BULLET, text: "•", alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 540, hanging: 270 } } } },
        { level: 1, format: LevelFormat.BULLET, text: "–", alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 1080, hanging: 270 } } } }] },
      { reference: "numbers", levels: [
        { level: 0, format: LevelFormat.DECIMAL, text: "%1.", alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 540, hanging: 300 } } } },
        { level: 1, format: LevelFormat.LOWER_LETTER, text: "%2)", alignment: AlignmentType.LEFT, style: { paragraph: { indent: { left: 1080, hanging: 300 } } } }] },
    ] },
    sections: [{
      properties: { page: { size: { width: PAGE_W, height: 16838 }, margin: { top: MARGIN, bottom: MARGIN, left: MARGIN, right: MARGIN } },
        titlePage: true },
      headers: { default: new Header({ children: [new Paragraph({ alignment: AlignmentType.RIGHT,
        children: [new TextRun({ text: "Employee Attendance Management System - Project report", size: 16, color: "888888", font: FONT })] })] }) },
      footers: { default: new Footer({ children: [new Paragraph({ alignment: AlignmentType.CENTER,
        children: [new TextRun({ children: [PageNumber.CURRENT], size: 18, font: FONT, color: "555555" })] })] }) },
      children: body,
    }],
  });
  fs.mkdirSync(path.dirname(OUT), { recursive: true });
  fs.writeFileSync(OUT, await Packer.toBuffer(doc));
  console.log("wrote", OUT, figureNo, "figures");
}
main().catch((e) => { console.error(e); process.exit(1); });
