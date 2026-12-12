package dz.pointage.importer;

import dz.pointage.attendance.AttendanceCalculator;
import dz.pointage.attendance.AttendanceCalculator.Shift;
import dz.pointage.audit.AuditService;
import dz.pointage.common.ApiException;
import dz.pointage.common.PageResponse;
import dz.pointage.observer.AttendanceEvent;
import dz.pointage.observer.AttendanceEventPublisher;
import dz.pointage.observer.AttendanceEventType;
import dz.pointage.security.AppUserDetails;
import dz.pointage.security.CryptoService;
import dz.pointage.security.CurrentUser;
import dz.pointage.settings.SettingsService;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Imports the official workbook (sheets ReadMe, Employees, Attendance, Departments, WorkSchedules,
 * DataDictionary) into the central database.
 *
 * <ul>
 *   <li>Validates primary keys, foreign keys, formats and the consistency of every row; invalid rows are
 *       reported (sheet, row, field, message) and skipped, never "fixed" silently.</li>
 *   <li>Missing values stay missing: no arrival or departure time is ever invented, blanks are not zeros.</li>
 *   <li>The same file (same SHA-256) cannot be imported twice unless an administrator forces a re-import;
 *       a re-import is an upsert by business key and never overwrites a record corrected in the application.</li>
 *   <li>All data of one import is written in a single transaction (all or nothing).</li>
 *   <li>attendance_code_demo is stored only as a BCrypt hash; worked_hours is kept for reference but
 *       never used for payroll (worked time is recomputed from the timestamps).</li>
 * </ul>
 */
@Service
public class ExcelImportService {
    private static final Logger log = LoggerFactory.getLogger(ExcelImportService.class);
    private static final List<String> REQUIRED_SHEETS = List.of("Employees", "Attendance", "Departments", "WorkSchedules");
    private static final Map<String, List<String>> REQUIRED_COLUMNS = Map.of(
            "Departments", List.of("department_id", "department_name"),
            "WorkSchedules", List.of("work_schedule_id", "schedule_name", "scheduled_start", "scheduled_end", "planned_hours"),
            "Employees", List.of("employee_id", "employee_label", "department_id", "job_title", "employment_type",
                    "work_schedule_id", "hire_date", "employment_status"),
            "Attendance", List.of("attendance_id", "employee_id", "attendance_date", "actual_arrival", "actual_departure",
                    "attendance_status"));
    private static final Map<String, String> STATUS_MAP = Map.of(
            "present", "PRESENT", "late", "LATE", "absent", "ABSENT", "missing departure", "MISSING_CHECKOUT");

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final PasswordEncoder encoder;
    private final CryptoService crypto;
    private final SettingsService settings;
    private final AuditService audit;
    private final AttendanceEventPublisher events;
    private final Clock clock;

    public ExcelImportService(JdbcTemplate jdbc, TransactionTemplate tx, PasswordEncoder encoder, CryptoService crypto,
                              SettingsService settings, AuditService audit, AttendanceEventPublisher events, Clock clock) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.encoder = encoder;
        this.crypto = crypto;
        this.settings = settings;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ model

    public record Issue(String sheet, Integer rowNumber, String field, String severity, String code, String message,
                        String rawValue) {}

    record Dept(String id, String name, int row) {}

    record Sched(String id, String name, LocalTime start, LocalTime end, BigDecimal hours, int row) {}

    record Emp(String id, String name, String deptId, String job, String type, String schedId, LocalDate hire, String status,
               String commute, String transport, String code, int row) {}

    record Att(String legacyId, String empId, LocalDate date, String schedId, LocalDateTime start, LocalDateTime end,
               LocalDateTime arrival, LocalDateTime departure, String status, Integer late, Integer early, Integer worked,
               String legacyStatus, BigDecimal legacyWorked, int row) {}

    public record ImportResult(long batchId, String status, String fileName, Map<String, Object> counts,
                               Map<String, Long> issuesBySeverity, List<Map<String, Object>> missingValues, List<Issue> sampleIssues,
                               String message) {}

    private static final class Ctx {
        final List<Issue> issues = new ArrayList<>();
        final Map<String, Map<String, Integer>> blanks = new LinkedHashMap<>();
        final Map<String, Integer> info = new TreeMap<>();

        void add(String sheet, Integer row, String field, String sev, String code, String msg, Object raw) {
            issues.add(new Issue(sheet, row, field, sev, code, msg, raw == null ? null : abbreviate(raw.toString())));
        }

        void blank(String sheet, String field) {
            blanks.computeIfAbsent(sheet, k -> new LinkedHashMap<>()).merge(field, 1, Integer::sum);
        }

        long count(String sev) {
            return issues.stream().filter(i -> i.severity().equals(sev)).count();
        }
    }

    // ------------------------------------------------------------------ entry point

    public ImportResult importWorkbook(byte[] bytes, String fileName, boolean force) {
        AppUserDetails user = CurrentUser.find().orElse(null);
        String hash = sha256(bytes);
        Long previous = jdbc.query("SELECT batch_id FROM import_batches WHERE file_sha256 = ? AND status = 'COMPLETED' ORDER BY batch_id DESC LIMIT 1",
                rs -> rs.next() ? rs.getLong(1) : null, hash);
        if (previous != null && !force) {
            long rejected = createBatch(fileName, hash, false, user, "REJECTED");
            finishBatch(rejected, "REJECTED", Map.of(), new Ctx(), "Duplicate import: this exact file was already imported (batch #"
                    + previous + "). An administrator can force a re-import.");
            audit.log("DATA_IMPORT_REJECTED", "IMPORT", rejected, fileName + ": duplicate of batch #" + previous);
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_IMPORT", "This file was already imported (batch #" + previous
                    + "). Use 'force re-import' to import it again safely.");
        }
        long batchId = createBatch(fileName, hash, force, user, "RUNNING");
        Ctx ctx = new Ctx();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            if (!checkStructure(wb, ctx)) {
                finishBatch(batchId, "REJECTED", Map.of(), ctx, "The workbook structure is not valid (missing sheet or column)");
                audit.log("DATA_IMPORT_REJECTED", "IMPORT", batchId, fileName + ": invalid structure");
                return result(batchId, ctx);
            }
            readDocumentation(wb, ctx);
            List<Dept> depts = readDepartments(wb.getSheet("Departments"), ctx);
            List<Sched> scheds = readSchedules(wb.getSheet("WorkSchedules"), ctx);
            List<Emp> emps = readEmployees(wb.getSheet("Employees"), depts, scheds, ctx);
            List<Att> atts = readAttendance(wb.getSheet("Attendance"), emps, scheds, ctx);

            Map<String, Object> counts = tx.execute(s -> write(batchId, depts, scheds, emps, atts, ctx));
            String summary = String.format("%d departments, %d schedules, %d employees, %d attendance records imported "
                            + "(%s new, %s updated, %s unchanged, %s skipped). %d errors, %d warnings.",
                    depts.size(), scheds.size(), emps.size(), atts.size(), counts.get("recordsInserted"), counts.get("recordsUpdated"),
                    counts.get("recordsUnchanged"), counts.get("recordsSkipped"), ctx.count("ERROR"), ctx.count("WARNING"));
            finishBatch(batchId, "COMPLETED", counts, ctx, summary);
            audit.log(force ? "DATA_REIMPORT" : "DATA_IMPORT", "IMPORT", batchId, fileName + ": " + summary);
            events.publish(AttendanceEvent.of(AttendanceEventType.IMPORT_COMPLETED, LocalDateTime.now(clock))
                    .message(fileName + ": " + summary).data(Map.of("batchId", batchId)).build());
            return result(batchId, ctx);
        } catch (IOException | RuntimeException e) {
            log.error("Import failed", e);
            ctx.add("-", null, null, "ERROR", "IMPORT_FAILED", "Import failed and was rolled back: " + rootMessage(e), null);
            finishBatch(batchId, "FAILED", Map.of(), ctx, "Import failed; no data was changed. " + rootMessage(e));
            audit.log("DATA_IMPORT_FAILED", "IMPORT", batchId, fileName + ": " + rootMessage(e));
            return result(batchId, ctx);
        }
    }

    // ------------------------------------------------------------------ reading & validation

    private boolean checkStructure(Workbook wb, Ctx ctx) {
        boolean ok = true;
        for (String s : REQUIRED_SHEETS) {
            Sheet sheet = wb.getSheet(s);
            if (sheet == null) {
                ctx.add(s, null, null, "ERROR", "MISSING_SHEET", "Required sheet '" + s + "' is missing", null);
                ok = false;
                continue;
            }
            Map<String, Integer> h = WorkbookReader.headers(sheet);
            for (String col : REQUIRED_COLUMNS.get(s)) {
                if (!h.containsKey(col)) {
                    ctx.add(s, 1, col, "ERROR", "MISSING_COLUMN", "Required column '" + col + "' is missing", null);
                    ok = false;
                }
            }
        }
        for (String s : List.of("ReadMe", "DataDictionary")) {
            if (wb.getSheet(s) == null) ctx.add(s, null, null, "WARNING", "MISSING_SHEET", "Documentation sheet '" + s + "' is missing", null);
        }
        return ok;
    }

    /** ReadMe and DataDictionary are documentation: checked, summarised, not stored as data. */
    private void readDocumentation(Workbook wb, Ctx ctx) {
        Sheet dict = wb.getSheet("DataDictionary");
        if (dict != null) {
            Map<String, Integer> h = WorkbookReader.headers(dict);
            Set<String> documented = new HashSet<>();
            for (int i = dict.getFirstRowNum() + 1; i <= dict.getLastRowNum(); i++) {
                String f = WorkbookReader.text(dict.getRow(i), h.get("field_name"));
                if (f != null) documented.add(f.toLowerCase(Locale.ROOT));
            }
            ctx.add("DataDictionary", null, null, "INFO", "DICTIONARY_READ", documented.size() + " fields documented", null);
            for (String s : List.of("Employees", "Attendance")) {
                for (String col : WorkbookReader.headers(wb.getSheet(s)).keySet()) {
                    if (!documented.contains(col)) {
                        ctx.add("DataDictionary", null, col, "WARNING", "UNDOCUMENTED_FIELD",
                                "Column '" + col + "' of sheet " + s + " is not described in the DataDictionary", null);
                    }
                }
            }
        }
        Sheet readme = wb.getSheet("ReadMe");
        if (readme != null) {
            ctx.add("ReadMe", null, null, "INFO", "README_READ", (readme.getLastRowNum() - readme.getFirstRowNum())
                    + " lines of dataset description read (synthetic data notice acknowledged)", null);
        }
    }

    private List<Dept> readDepartments(Sheet sheet, Ctx ctx) {
        Map<String, Integer> h = WorkbookReader.headers(sheet);
        List<Dept> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = sheet.getFirstRowNum() + 1; i <= sheet.getLastRowNum(); i++) {
            Row r = sheet.getRow(i);
            if (WorkbookReader.isBlankRow(r)) continue;
            int rowNo = i + 1;
            String id = upper(WorkbookReader.text(r, h.get("department_id")));
            String name = WorkbookReader.text(r, h.get("department_name"));
            if (id == null || !id.matches("^[A-Z0-9-]{2,10}$")) {
                ctx.add("Departments", rowNo, "department_id", "ERROR", "INVALID_ID", "Invalid or missing department ID", id);
                continue;
            }
            if (!seen.add(id)) {
                ctx.add("Departments", rowNo, "department_id", "ERROR", "DUPLICATE_KEY", "Duplicate department ID " + id, id);
                continue;
            }
            if (name == null) {
                ctx.add("Departments", rowNo, "department_name", "ERROR", "MISSING_VALUE", "Department name is missing", null);
                continue;
            }
            out.add(new Dept(id, name, rowNo));
        }
        return out;
    }

    private List<Sched> readSchedules(Sheet sheet, Ctx ctx) {
        Map<String, Integer> h = WorkbookReader.headers(sheet);
        List<Sched> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = sheet.getFirstRowNum() + 1; i <= sheet.getLastRowNum(); i++) {
            Row r = sheet.getRow(i);
            if (WorkbookReader.isBlankRow(r)) continue;
            int rowNo = i + 1;
            String id = upper(WorkbookReader.text(r, h.get("work_schedule_id")));
            if (id == null || !seen.add(id)) {
                ctx.add("WorkSchedules", rowNo, "work_schedule_id", "ERROR", id == null ? "MISSING_VALUE" : "DUPLICATE_KEY",
                        "Missing or duplicate schedule ID", id);
                continue;
            }
            try {
                LocalTime start = WorkbookReader.time(r, h.get("scheduled_start"));
                LocalTime end = WorkbookReader.time(r, h.get("scheduled_end"));
                BigDecimal hours = WorkbookReader.decimal(r, h.get("planned_hours"));
                if (start == null || end == null || hours == null) {
                    ctx.add("WorkSchedules", rowNo, "scheduled_start", "ERROR", "MISSING_VALUE", "Start, end and planned hours are required", id);
                    continue;
                }
                long mins = Duration.between(start, end).toMinutes();
                if (mins <= 0) mins += 24 * 60;
                if (Math.abs(mins / 60.0 - hours.doubleValue()) > 0.01) {
                    ctx.add("WorkSchedules", rowNo, "planned_hours", "WARNING", "INCONSISTENT_VALUE",
                            "planned_hours " + hours + " differs from " + start + "–" + end + " (" + mins / 60.0 + " h)", hours);
                }
                String name = WorkbookReader.text(r, h.get("schedule_name"));
                out.add(new Sched(id, name == null ? id : name, start, end, hours, rowNo));
            } catch (DateTimeParseException | NumberFormatException e) {
                ctx.add("WorkSchedules", rowNo, "scheduled_start", "ERROR", "INVALID_FORMAT", "Invalid time or number", id);
            }
        }
        return out;
    }

    private List<Emp> readEmployees(Sheet sheet, List<Dept> depts, List<Sched> scheds, Ctx ctx) {
        Map<String, Integer> h = WorkbookReader.headers(sheet);
        Map<String, String> deptNames = new HashMap<>();
        depts.forEach(d -> deptNames.put(d.id(), d.name()));
        jdbc.query("SELECT department_id, name FROM departments", rs -> { deptNames.putIfAbsent(rs.getString(1), rs.getString(2)); });
        Map<String, Sched> schedById = new HashMap<>();
        scheds.forEach(s -> schedById.put(s.id(), s));
        Set<String> dbScheds = new HashSet<>(jdbc.queryForList("SELECT schedule_id FROM work_schedules", String.class));

        List<Emp> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = sheet.getFirstRowNum() + 1; i <= sheet.getLastRowNum(); i++) {
            Row r = sheet.getRow(i);
            if (WorkbookReader.isBlankRow(r)) continue;
            int rowNo = i + 1;
            String id = upper(WorkbookReader.text(r, h.get("employee_id")));
            if (id == null || !id.matches("^[A-Z][0-9A-Z]{2,9}$")) {
                ctx.add("Employees", rowNo, "employee_id", "ERROR", "INVALID_ID", "Invalid or missing employee ID", id);
                continue;
            }
            if (!id.matches(dz.pointage.organization.EmployeeService.EMPLOYEE_ID_FORMAT)) {
                ctx.add("Employees", rowNo, "employee_id", "WARNING", "ID_FORMAT",
                        "Employee ID does not follow the company encoding E + 4 digits (accepted as legacy ID)", id);
            }
            if (!seen.add(id)) {
                ctx.add("Employees", rowNo, "employee_id", "ERROR", "DUPLICATE_KEY", "Duplicate employee ID " + id, id);
                continue;
            }
            String name = WorkbookReader.text(r, h.get("employee_label"));
            String dept = upper(WorkbookReader.text(r, h.get("department_id")));
            String job = WorkbookReader.text(r, h.get("job_title"));
            String type = WorkbookReader.text(r, h.get("employment_type"));
            String sched = upper(WorkbookReader.text(r, h.get("work_schedule_id")));
            String statusRaw = WorkbookReader.text(r, h.get("employment_status"));
            for (String[] f : new String[][] {{"employee_label", name}, {"job_title", job}, {"employment_type", type},
                    {"employment_status", statusRaw}}) {
                if (f[1] == null) ctx.blank("Employees", f[0]);
            }
            if (name == null || job == null) {
                ctx.add("Employees", rowNo, name == null ? "employee_label" : "job_title", "ERROR", "MISSING_VALUE",
                        "Required value is missing", id);
                continue;
            }
            if (dept == null || !deptNames.containsKey(dept)) {
                ctx.add("Employees", rowNo, "department_id", "ERROR", "FOREIGN_KEY", "Unknown department '" + dept + "' (R2)", dept);
                continue;
            }
            if (sched == null || (!schedById.containsKey(sched) && !dbScheds.contains(sched))) {
                ctx.add("Employees", rowNo, "work_schedule_id", "ERROR", "FOREIGN_KEY", "Unknown work schedule '" + sched + "' (R3)", sched);
                continue;
            }
            String deptNameInRow = WorkbookReader.text(r, h.get("department_name"));
            if (deptNameInRow != null && !deptNameInRow.equals(deptNames.get(dept))) {
                ctx.add("Employees", rowNo, "department_name", "WARNING", "INCONSISTENT_VALUE",
                        "department_name '" + deptNameInRow + "' does not match " + dept + " = '" + deptNames.get(dept) + "'", deptNameInRow);
            }
            Sched s = schedById.get(sched);
            try {
                LocalTime st = WorkbookReader.time(r, h.get("scheduled_start"));
                LocalTime en = WorkbookReader.time(r, h.get("scheduled_end"));
                if (s != null && ((st != null && !st.equals(s.start())) || (en != null && !en.equals(s.end())))) {
                    ctx.add("Employees", rowNo, "scheduled_start", "WARNING", "INCONSISTENT_VALUE",
                            "Times " + st + "–" + en + " differ from schedule " + sched + " (" + s.start() + "–" + s.end() + ")", st);
                }
            } catch (DateTimeParseException e) {
                ctx.add("Employees", rowNo, "scheduled_start", "WARNING", "INVALID_FORMAT", "Unreadable scheduled time (ignored)", null);
            }
            String normalizedType = normalizeType(type);
            if (normalizedType == null) {
                ctx.add("Employees", rowNo, "employment_type", "ERROR", "INVALID_VALUE", "Unknown employment type '" + type + "'", type);
                continue;
            }
            String status = statusRaw == null ? null : statusRaw.trim().toLowerCase(Locale.ROOT);
            if (!"active".equals(status) && !"inactive".equals(status)) {
                ctx.add("Employees", rowNo, "employment_status", "ERROR", "INVALID_VALUE", "Status must be Active or Inactive", statusRaw);
                continue;
            }
            LocalDate hire;
            try {
                hire = WorkbookReader.date(r, h.get("hire_date"));
            } catch (DateTimeParseException e) {
                hire = null;
            }
            if (hire == null) {
                ctx.add("Employees", rowNo, "hire_date", "ERROR", "MISSING_VALUE", "Missing or invalid hire date", null);
                ctx.blank("Employees", "hire_date");
                continue;
            }
            String commute = WorkbookReader.text(r, h.get("commute_distance_category"));
            String transport = WorkbookReader.text(r, h.get("usual_transport_mode"));
            if (commute == null) ctx.blank("Employees", "commute_distance_category");
            if (transport == null) ctx.blank("Employees", "usual_transport_mode");
            out.add(new Emp(id, name, dept, job, normalizedType, sched, hire, status.toUpperCase(Locale.ROOT), commute, transport,
                    WorkbookReader.text(r, h.get("attendance_code_demo")), rowNo));
        }
        long inactive = out.stream().filter(e -> e.status().equals("INACTIVE")).count();
        if (inactive > 0) ctx.add("Employees", null, "employment_status", "INFO", "INACTIVE_EMPLOYEES",
                inactive + " inactive employees imported (they cannot sign in or check in)", null);
        long codes = out.stream().filter(e -> e.code() != null).count();
        if (codes > 0) ctx.add("Employees", null, "attendance_code_demo", "INFO", "CODES_HASHED",
                codes + " demo attendance codes stored as BCrypt hashes only (never in clear)", null);
        return out;
    }

    private List<Att> readAttendance(Sheet sheet, List<Emp> emps, List<Sched> scheds, Ctx ctx) {
        Map<String, Integer> h = WorkbookReader.headers(sheet);
        Map<String, Emp> empById = new HashMap<>();
        emps.forEach(e -> empById.put(e.id(), e));
        Map<String, String[]> dbEmps = new HashMap<>(); // id -> schedule, hire date
        jdbc.query("SELECT employee_id, schedule_id, hire_date FROM employees",
                rs -> { dbEmps.put(rs.getString(1), new String[] {rs.getString(2), rs.getString(3)}); });
        Map<String, LocalTime[]> schedTimes = new HashMap<>();
        jdbc.query("SELECT schedule_id, start_time, end_time FROM work_schedules",
                rs -> { schedTimes.put(rs.getString(1), new LocalTime[] {rs.getTime(2).toLocalTime(), rs.getTime(3).toLocalTime()}); });
        scheds.forEach(s -> schedTimes.put(s.id(), new LocalTime[] {s.start(), s.end()}));

        List<Att> out = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();
        Set<String> seenDays = new HashSet<>();
        Map<String, Integer> sources = new TreeMap<>();
        int correctedInFile = 0;
        int lateWithMissingDeparture = 0;
        for (int i = sheet.getFirstRowNum() + 1; i <= sheet.getLastRowNum(); i++) {
            Row r = sheet.getRow(i);
            if (WorkbookReader.isBlankRow(r)) continue;
            int rowNo = i + 1;
            String id = upper(WorkbookReader.text(r, h.get("attendance_id")));
            if (id == null) {
                ctx.add("Attendance", rowNo, "attendance_id", "ERROR", "MISSING_VALUE", "attendance_id is missing", null);
                continue;
            }
            if (!seenIds.add(id)) {
                ctx.add("Attendance", rowNo, "attendance_id", "ERROR", "DUPLICATE_KEY", "Duplicate attendance_id " + id, id);
                continue;
            }
            String empId = upper(WorkbookReader.text(r, h.get("employee_id")));
            Emp emp = empId == null ? null : empById.get(empId);
            String schedId = emp != null ? emp.schedId() : empId != null && dbEmps.containsKey(empId) ? dbEmps.get(empId)[0] : null;
            if (schedId == null) {
                ctx.add("Attendance", rowNo, "employee_id", "ERROR", "FOREIGN_KEY", "Unknown employee '" + empId + "' (R5)", empId);
                continue;
            }
            LocalDate date;
            LocalDateTime arrival;
            LocalDateTime departure;
            try {
                date = WorkbookReader.date(r, h.get("attendance_date"));
                arrival = WorkbookReader.dateTime(r, h.get("actual_arrival"));
                departure = WorkbookReader.dateTime(r, h.get("actual_departure"));
            } catch (DateTimeParseException e) {
                ctx.add("Attendance", rowNo, "actual_arrival", "ERROR", "INVALID_FORMAT", "Unreadable date or time", e.getParsedString());
                continue;
            }
            if (date == null) {
                ctx.add("Attendance", rowNo, "attendance_date", "ERROR", "MISSING_VALUE", "attendance_date is missing", null);
                continue;
            }
            if (!seenDays.add(empId + "|" + date)) {
                ctx.add("Attendance", rowNo, "attendance_date", "ERROR", "DUPLICATE_RECORD",
                        "Second record for " + empId + " on " + date + " (R7)", date);
                continue;
            }
            if (arrival == null) ctx.blank("Attendance", "actual_arrival");
            if (departure == null) ctx.blank("Attendance", "actual_departure");
            String legacyStatus = WorkbookReader.text(r, h.get("attendance_status"));
            String status = legacyStatus == null ? null : STATUS_MAP.get(legacyStatus.trim().toLowerCase(Locale.ROOT));
            if (status == null) {
                ctx.add("Attendance", rowNo, "attendance_status", "ERROR", "INVALID_VALUE", "Unknown status '" + legacyStatus + "'", legacyStatus);
                continue;
            }
            LocalTime[] st = schedTimes.get(schedId);
            Shift shift = AttendanceCalculator.shiftFor(date, st[0], st[1]);
            try {
                LocalTime sheetStart = WorkbookReader.time(r, h.get("scheduled_start"));
                if (sheetStart != null && !sheetStart.equals(st[0])) {
                    ctx.add("Attendance", rowNo, "scheduled_start", "WARNING", "INCONSISTENT_VALUE",
                            "scheduled_start " + sheetStart + " differs from the employee's schedule " + schedId + " (" + st[0] + ")", sheetStart);
                }
            } catch (DateTimeParseException ignored) {
                // optional column
            }
            // consistency between status and timestamps
            if (status.equals("ABSENT") && (arrival != null || departure != null)) {
                ctx.add("Attendance", rowNo, "attendance_status", "ERROR", "INCONSISTENT_VALUE",
                        "Status Absent but times are recorded", legacyStatus);
                continue;
            }
            if (!status.equals("ABSENT") && arrival == null) {
                ctx.add("Attendance", rowNo, "actual_arrival", "ERROR", "MISSING_VALUE",
                        "Status " + legacyStatus + " requires an arrival time (none is invented)", null);
                continue;
            }
            if (arrival != null && departure != null && departure.isBefore(arrival)) {
                ctx.add("Attendance", rowNo, "actual_departure", "ERROR", "INVALID_DEPARTURE",
                        "Departure " + departure + " is earlier than arrival " + arrival + " (R6)", departure);
                continue;
            }
            if (status.equals("MISSING_CHECKOUT") && departure != null) {
                ctx.add("Attendance", rowNo, "attendance_status", "ERROR", "INCONSISTENT_VALUE",
                        "Status 'Missing departure' but a departure time is recorded", departure);
                continue;
            }
            Integer late = arrival == null ? null : AttendanceCalculator.lateMinutes(arrival, shift.start(), 0);
            Integer early = departure == null ? null : AttendanceCalculator.earlyLeaveMinutes(departure, shift.end());
            Integer worked = arrival != null && departure != null ? AttendanceCalculator.workedMinutes(arrival, departure) : null;
            String computed = AttendanceCalculator.status(arrival, departure, late == null ? 0 : late, true);
            if (!status.equals("ABSENT") && departure == null && !status.equals("MISSING_CHECKOUT")) {
                ctx.add("Attendance", rowNo, "actual_departure", "WARNING", "INCONSISTENT_VALUE",
                        "Status " + legacyStatus + " without a departure: stored as MISSING_CHECKOUT", null);
            } else if (!computed.equals(status)) {
                ctx.add("Attendance", rowNo, "attendance_status", "WARNING", "INCONSISTENT_VALUE",
                        "Status " + legacyStatus + " but times give " + computed + ": stored as " + computed, legacyStatus);
            }
            if (status.equals("MISSING_CHECKOUT") && late != null && late > 0) lateWithMissingDeparture++;
            Integer sheetLate = intOrNull(r, h.get("late_minutes"));
            if (arrival != null && sheetLate != null && !sheetLate.equals(late)) {
                ctx.add("Attendance", rowNo, "late_minutes", "WARNING", "INCONSISTENT_VALUE",
                        "late_minutes " + sheetLate + " but arrival gives " + late + " (recomputed value stored)", sheetLate);
            }
            Integer sheetEarly = intOrNull(r, h.get("early_leave_minutes"));
            if (departure != null && sheetEarly != null && !sheetEarly.equals(early)) {
                ctx.add("Attendance", rowNo, "early_leave_minutes", "WARNING", "INCONSISTENT_VALUE",
                        "early_leave_minutes " + sheetEarly + " but departure gives " + early + " (recomputed value stored)", sheetEarly);
            }
            BigDecimal legacyWorked;
            try {
                legacyWorked = WorkbookReader.decimal(r, h.get("worked_hours"));
            } catch (NumberFormatException e) {
                legacyWorked = null;
                ctx.add("Attendance", rowNo, "worked_hours", "WARNING", "INVALID_FORMAT", "worked_hours is not a number (ignored)", null);
            }
            if (legacyWorked == null) ctx.blank("Attendance", "worked_hours");
            if (legacyWorked != null && worked == null && !(arrival == null && legacyWorked.signum() == 0)) {
                ctx.add("Attendance", rowNo, "worked_hours", "WARNING", "INCONSISTENT_VALUE",
                        "worked_hours given without both timestamps (kept for reference only)", legacyWorked);
            } else if (legacyWorked != null && worked != null && Math.abs(legacyWorked.doubleValue() - worked / 60.0) > 0.02) {
                ctx.add("Attendance", rowNo, "worked_hours", "WARNING", "INCONSISTENT_VALUE",
                        "worked_hours " + legacyWorked + " differs from the timestamps (" + Math.round(worked / 0.6) / 100.0 + " h)", legacyWorked);
            }
            if (!settings.isWorkingDay(date)) {
                ctx.add("Attendance", rowNo, "attendance_date", "WARNING", "NON_WORKING_DAY", date + " is not a working day", date);
            }
            LocalDate hire = emp != null ? emp.hire() : LocalDate.parse(dbEmps.get(empId)[1]);
            if (date.isBefore(hire)) {
                ctx.add("Attendance", rowNo, "attendance_date", "WARNING", "BEFORE_HIRE_DATE", "Record before the hire date " + hire, date);
            }
            String src = WorkbookReader.text(r, h.get("record_source"));
            sources.merge(src == null ? "(blank)" : src, 1, Integer::sum);
            if ("yes".equalsIgnoreCase(WorkbookReader.text(r, h.get("is_corrected")))) correctedInFile++;
            out.add(new Att(id, empId, date, schedId, shift.start(), shift.end(), arrival, departure, computed, late, early, worked,
                    legacyStatus, legacyWorked == null ? null : legacyWorked.setScale(2, RoundingMode.HALF_UP), rowNo));
        }
        ctx.add("Attendance", null, "record_source", "INFO", "SOURCES", "record_source values: " + sources, null);
        ctx.add("Attendance", null, "is_corrected", "INFO", "CORRECTED_IN_FILE", correctedInFile + " rows marked as corrected in the file", null);
        if (lateWithMissingDeparture > 0) {
            ctx.add("Attendance", null, "late_minutes", "INFO", "HIDDEN_LATENESS", lateWithMissingDeparture
                    + " 'Missing departure' rows are also late: lateness is kept in late_minutes", null);
        }
        return out;
    }

    // ------------------------------------------------------------------ writing (one transaction)

    private Map<String, Object> write(long batchId, List<Dept> depts, List<Sched> scheds, List<Emp> emps, List<Att> atts, Ctx ctx) {
        for (Dept d : depts) {
            jdbc.update("INSERT INTO departments (department_id, name) VALUES (?, ?) ON DUPLICATE KEY UPDATE name = VALUES(name)",
                    d.id(), d.name());
        }
        for (Sched s : scheds) {
            jdbc.update("""
                    INSERT INTO work_schedules (schedule_id, name, start_time, end_time, planned_hours) VALUES (?, ?, ?, ?, ?)
                    ON DUPLICATE KEY UPDATE name = VALUES(name), start_time = VALUES(start_time), end_time = VALUES(end_time),
                                            planned_hours = VALUES(planned_hours)""",
                    s.id(), s.name(), s.start(), s.end(), s.hours());
        }
        Set<String> appEmployees = new HashSet<>(jdbc.queryForList("SELECT employee_id FROM employees WHERE source = 'APP'", String.class));
        // hash the demo codes in parallel (BCrypt is deliberately slow)
        Map<String, String> codeHashes = new java.util.concurrent.ConcurrentHashMap<>();
        emps.parallelStream().filter(e -> e.code() != null).forEach(e -> codeHashes.put(e.id(), encoder.encode(e.code())));
        int empWritten = 0;
        for (Emp e : emps) {
            if (appEmployees.contains(e.id())) {
                ctx.add("Employees", e.row(), "employee_id", "WARNING", "KEPT_APP_DATA",
                        e.id() + " was created in the application: not overwritten by the import", e.id());
                continue;
            }
            jdbc.update("""
                    INSERT INTO employees (employee_id, full_name, department_id, job_title, employment_type, schedule_id, hire_date,
                                           status, commute_distance_enc, transport_mode_enc, attendance_code_hash, source)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'EXCEL_IMPORT')
                    ON DUPLICATE KEY UPDATE full_name = VALUES(full_name), department_id = VALUES(department_id),
                        job_title = VALUES(job_title), employment_type = VALUES(employment_type), schedule_id = VALUES(schedule_id),
                        hire_date = VALUES(hire_date), status = VALUES(status), commute_distance_enc = VALUES(commute_distance_enc),
                        transport_mode_enc = VALUES(transport_mode_enc), attendance_code_hash = VALUES(attendance_code_hash),
                        version = version + 1""",
                    e.id(), e.name(), e.deptId(), e.job(), e.type(), e.schedId(), e.hire(), e.status(), crypto.encrypt(e.commute()),
                    crypto.encrypt(e.transport()), codeHashes.get(e.id()));
            empWritten++;
        }

        Map<String, Object[]> existing = new HashMap<>(); // legacy id -> record_id, is_corrected, arrival, departure, status
        jdbc.query("SELECT legacy_attendance_id, record_id, is_corrected, arrival_time, departure_time, status FROM attendance_records WHERE legacy_attendance_id IS NOT NULL",
                rs -> { existing.put(rs.getString(1), new Object[] {rs.getLong(2), rs.getBoolean(3), rs.getTimestamp(4), rs.getTimestamp(5), rs.getString(6)}); });
        Set<String> occupied = new HashSet<>(); // employee|date of non-imported records (live check-ins)
        jdbc.query("SELECT employee_id, work_date FROM attendance_records WHERE legacy_attendance_id IS NULL",
                rs -> { occupied.add(rs.getString(1) + "|" + rs.getDate(2).toLocalDate()); });

        List<Att> inserts = new ArrayList<>();
        int updated = 0, unchanged = 0, skipped = 0;
        jdbc.execute("SET @correction_allowed = 1");
        try {
            for (Att a : atts) {
                Object[] ex = existing.get(a.legacyId());
                if (ex == null) {
                    if (occupied.contains(a.empId() + "|" + a.date())) {
                        ctx.add("Attendance", a.row(), "attendance_date", "WARNING", "ALREADY_RECORDED",
                                a.empId() + " already has a live record on " + a.date() + ": row skipped", a.legacyId());
                        skipped++;
                    } else {
                        inserts.add(a);
                    }
                    continue;
                }
                if ((Boolean) ex[1]) {
                    ctx.add("Attendance", a.row(), "attendance_id", "WARNING", "KEPT_CORRECTION",
                            a.legacyId() + " was corrected in the application: the correction is kept", a.legacyId());
                    skipped++;
                    continue;
                }
                boolean same = Objects.equals(ts(a.arrival()), ex[2]) && Objects.equals(ts(a.departure()), ex[3]) && a.status().equals(ex[4]);
                if (same) {
                    unchanged++;
                    continue;
                }
                jdbc.update("""
                        UPDATE attendance_records SET arrival_time = ?, departure_time = ?, status = ?, late_minutes = ?,
                               early_leave_minutes = ?, worked_minutes = ?, legacy_status = ?, legacy_worked_hours = ?, import_batch_id = ?
                        WHERE record_id = ?""",
                        ts(a.arrival()), ts(a.departure()), a.status(), a.late(), a.early(), a.worked(), a.legacyStatus(),
                        a.legacyWorked(), batchId, ex[0]);
                updated++;
            }
        } finally {
            jdbc.execute("SET @correction_allowed = 0");
        }
        jdbc.batchUpdate("""
                INSERT INTO attendance_records (legacy_attendance_id, employee_id, work_date, schedule_id, scheduled_start, scheduled_end,
                    arrival_time, departure_time, status, late_minutes, early_leave_minutes, worked_minutes, legacy_status,
                    legacy_worked_hours, source, import_batch_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'EXCEL_IMPORT', ?)""", inserts, 500, (ps, a) -> {
            ps.setString(1, a.legacyId());
            ps.setString(2, a.empId());
            ps.setObject(3, a.date());
            ps.setString(4, a.schedId());
            ps.setTimestamp(5, Timestamp.valueOf(a.start()));
            ps.setTimestamp(6, Timestamp.valueOf(a.end()));
            ps.setTimestamp(7, ts(a.arrival()));
            ps.setTimestamp(8, ts(a.departure()));
            ps.setString(9, a.status());
            setInt(ps, 10, a.late());
            setInt(ps, 11, a.early());
            setInt(ps, 12, a.worked());
            ps.setString(13, a.legacyStatus());
            ps.setBigDecimal(14, a.legacyWorked());
            ps.setLong(15, batchId);
        });
        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("departments", depts.size());
        counts.put("schedules", scheds.size());
        counts.put("employees", empWritten);
        counts.put("recordsRead", atts.size());
        counts.put("recordsInserted", inserts.size());
        counts.put("recordsUpdated", updated);
        counts.put("recordsUnchanged", unchanged);
        counts.put("recordsSkipped", skipped);
        return counts;
    }

    // ------------------------------------------------------------------ batches & issues

    private long createBatch(String fileName, String hash, boolean force, AppUserDetails user, String status) {
        GeneratedKeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO import_batches (file_name, file_sha256, status, forced, imported_by, started_at) VALUES (?, ?, ?, ?, ?, ?)""",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, fileName == null ? "workbook.xlsx" : abbreviate(fileName));
            ps.setString(2, hash);
            ps.setString(3, status);
            ps.setBoolean(4, force);
            if (user == null) ps.setNull(5, Types.BIGINT); else ps.setLong(5, user.userId());
            ps.setTimestamp(6, Timestamp.valueOf(LocalDateTime.now(clock)));
            return ps;
        }, kh);
        return kh.getKey().longValue();
    }

    private void finishBatch(long batchId, String status, Map<String, Object> counts, Ctx ctx, String summary) {
        // turn blank counts into INFO issues (one per column, not one per row)
        ctx.blanks.forEach((sheet, fields) -> fields.forEach((field, n) -> ctx.add(sheet, null, field, "INFO", "MISSING_VALUES",
                n + " blank value(s) kept empty (never replaced by 0 or by an invented time)", n)));
        List<Issue> toSave = ctx.issues.size() > 5000 ? ctx.issues.subList(0, 5000) : ctx.issues;
        jdbc.batchUpdate("""
                INSERT INTO import_issues (batch_id, sheet, row_no, field, severity, code, message, raw_value)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""", toSave, 500, (ps, i) -> {
            ps.setLong(1, batchId);
            ps.setString(2, i.sheet());
            if (i.rowNumber() == null) ps.setNull(3, Types.INTEGER); else ps.setInt(3, i.rowNumber());
            ps.setString(4, i.field());
            ps.setString(5, i.severity());
            ps.setString(6, i.code());
            ps.setString(7, i.message().length() > 500 ? i.message().substring(0, 500) : i.message());
            ps.setString(8, i.rawValue());
        });
        jdbc.update("""
                UPDATE import_batches SET status = ?, departments_count = ?, schedules_count = ?, employees_count = ?, records_count = ?,
                       records_skipped = ?, errors_count = ?, warnings_count = ?, summary = ?, finished_at = ?
                WHERE batch_id = ?""",
                status, counts.getOrDefault("departments", 0), counts.getOrDefault("schedules", 0), counts.getOrDefault("employees", 0),
                ((Number) counts.getOrDefault("recordsInserted", 0)).intValue() + ((Number) counts.getOrDefault("recordsUpdated", 0)).intValue(),
                counts.getOrDefault("recordsSkipped", 0), ctx.count("ERROR"), ctx.count("WARNING"), summary,
                Timestamp.valueOf(LocalDateTime.now(clock)), batchId);
    }

    private ImportResult result(long batchId, Ctx ctx) {
        BatchView b = batch(batchId);
        Map<String, Long> sev = new LinkedHashMap<>();
        for (String s : List.of("ERROR", "WARNING", "INFO")) sev.put(s, ctx.count(s));
        List<Map<String, Object>> missing = new ArrayList<>();
        ctx.blanks.forEach((sheet, fields) -> fields.forEach((field, n) -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("sheet", sheet);
            m.put("field", field);
            m.put("blank", n);
            missing.add(m);
        }));
        List<Issue> sample = ctx.issues.stream().filter(i -> !i.severity().equals("INFO")).limit(50).toList();
        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("departments", b.departmentsCount());
        counts.put("schedules", b.schedulesCount());
        counts.put("employees", b.employeesCount());
        counts.put("records", b.recordsCount());
        counts.put("skipped", b.recordsSkipped());
        return new ImportResult(batchId, b.status(), b.fileName(), counts, sev, missing, sample, b.summary());
    }

    public record BatchView(long batchId, String fileName, String fileSha256, String status, boolean forced, int departmentsCount,
                            int schedulesCount, int employeesCount, int recordsCount, int recordsSkipped, int errorsCount,
                            int warningsCount, String summary, String importedBy, LocalDateTime startedAt, LocalDateTime finishedAt) {}

    private static final String BATCH_SELECT = """
            SELECT b.*, COALESCE(u.username, 'system') AS by_name FROM import_batches b
            LEFT JOIN user_accounts u ON u.user_id = b.imported_by""";

    private static BatchView mapBatch(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new BatchView(rs.getLong("batch_id"), rs.getString("file_name"), rs.getString("file_sha256"), rs.getString("status"),
                rs.getBoolean("forced"), rs.getInt("departments_count"), rs.getInt("schedules_count"), rs.getInt("employees_count"),
                rs.getInt("records_count"), rs.getInt("records_skipped"), rs.getInt("errors_count"), rs.getInt("warnings_count"),
                rs.getString("summary"), rs.getString("by_name"), rs.getTimestamp("started_at").toLocalDateTime(),
                rs.getTimestamp("finished_at") == null ? null : rs.getTimestamp("finished_at").toLocalDateTime());
    }

    public BatchView batch(long id) {
        return jdbc.query(BATCH_SELECT + " WHERE b.batch_id = ?", (rs, i) -> mapBatch(rs), id).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Import batch"));
    }

    public List<BatchView> batches() {
        return jdbc.query(BATCH_SELECT + " ORDER BY b.batch_id DESC LIMIT 100", (rs, i) -> mapBatch(rs));
    }

    public boolean hasCompletedImport() {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM import_batches WHERE status = 'COMPLETED'", Integer.class);
        return n != null && n > 0;
    }

    public PageResponse<Issue> issues(long batchId, String severity, String sheet, int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE batch_id = ?");
        List<Object> args = new ArrayList<>(List.of(batchId));
        if (severity != null && !severity.isBlank()) { where.append(" AND severity = ?"); args.add(severity); }
        if (sheet != null && !sheet.isBlank()) { where.append(" AND sheet = ?"); args.add(sheet); }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM import_issues" + where, Long.class, args.toArray());
        args.add(size);
        args.add(page * size);
        List<Issue> items = jdbc.query("SELECT sheet, row_no, field, severity, code, message, raw_value FROM import_issues" + where
                        + " ORDER BY FIELD(severity, 'ERROR', 'WARNING', 'INFO'), issue_id LIMIT ? OFFSET ?",
                (rs, i) -> new Issue(rs.getString(1), (Integer) rs.getObject(2), rs.getString(3), rs.getString(4), rs.getString(5),
                        rs.getString(6), rs.getString(7)), args.toArray());
        return new PageResponse<>(items, page, size, total == null ? 0 : total);
    }

    // ------------------------------------------------------------------ helpers

    private static String normalizeType(String t) {
        if (t == null) return null;
        for (String allowed : List.of("Permanent", "Fixed-term", "Part-time", "Intern", "Contractor")) {
            if (allowed.equalsIgnoreCase(t.trim())) return allowed;
        }
        return null;
    }

    private static Integer intOrNull(Row r, Integer col) {
        try {
            return WorkbookReader.integer(r, col);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Timestamp ts(LocalDateTime t) {
        return t == null ? null : Timestamp.valueOf(t);
    }

    private static void setInt(PreparedStatement ps, int i, Integer v) throws java.sql.SQLException {
        if (v == null) ps.setNull(i, Types.INTEGER); else ps.setInt(i, v);
    }

    private static String upper(String s) {
        return s == null ? null : s.trim().toUpperCase(Locale.ROOT);
    }

    private static String abbreviate(String s) {
        return s.length() > 250 ? s.substring(0, 250) : s;
    }

    private static String rootMessage(Throwable t) {
        Throwable r = t;
        while (r.getCause() != null) r = r.getCause();
        return r.getMessage() == null ? r.getClass().getSimpleName() : r.getMessage();
    }

    static String sha256(byte[] bytes) {
        try {
            return java.util.HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
