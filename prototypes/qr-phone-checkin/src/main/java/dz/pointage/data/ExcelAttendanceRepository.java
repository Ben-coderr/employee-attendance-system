package dz.pointage.data;

import dz.pointage.model.DailyRecord;
import dz.pointage.model.Employee;
import dz.pointage.model.WorkShift;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Loads Attendance_Dataset.xlsx once into memory (read-only) with Apache POI.
 * Sheets used: Employees, Departments, WorkSchedules, Attendance.
 * Column positions are resolved from the header row, so column order may change.
 */
public final class ExcelAttendanceRepository {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final Map<String, Employee> employeesById = new LinkedHashMap<>();
    private final Map<String, Employee> employeesByLabel = new HashMap<>();
    private final Map<String, WorkShift> shifts = new LinkedHashMap<>();
    private final Map<String, DailyRecord> recordsByEmployeeDay = new HashMap<>();
    private int attendanceRowCount;

    public ExcelAttendanceRepository(Path workbook) throws IOException {
        try (InputStream in = Files.newInputStream(workbook); Workbook wb = new XSSFWorkbook(in)) {
            Map<String, String> departments = new HashMap<>();
            forEachRow(wb, "Departments", (r, c) -> departments.put(text(r, c, "department_id"),
                    text(r, c, "department_name")));
            forEachRow(wb, "WorkSchedules", (r, c) -> {
                WorkShift s = new WorkShift(text(r, c, "work_schedule_id"), text(r, c, "schedule_name"),
                        LocalTime.parse(text(r, c, "scheduled_start")), LocalTime.parse(text(r, c, "scheduled_end")),
                        Double.parseDouble(text(r, c, "planned_hours")));
                shifts.put(s.id(), s);
            });
            forEachRow(wb, "Employees", (r, c) -> {
                String dept = text(r, c, "department_id");
                Employee e = new Employee(text(r, c, "employee_id"), text(r, c, "employee_label"), dept,
                        departments.getOrDefault(dept, text(r, c, "department_name")), text(r, c, "job_title"),
                        text(r, c, "work_schedule_id"), "Active".equalsIgnoreCase(text(r, c, "employment_status")));
                employeesById.put(e.id(), e);
                employeesByLabel.put(e.label().toLowerCase(Locale.ROOT), e);
            });
            forEachRow(wb, "Attendance", (r, c) -> {
                LocalDate day = date(r, c, "attendance_date");
                String worked = text(r, c, "worked_hours");
                DailyRecord d = new DailyRecord(text(r, c, "attendance_id"), text(r, c, "employee_id"), day,
                        text(r, c, "scheduled_start"), stamp(text(r, c, "actual_arrival")),
                        stamp(text(r, c, "actual_departure")), text(r, c, "attendance_status"),
                        (int) Double.parseDouble(orZero(text(r, c, "late_minutes"))),
                        (int) Double.parseDouble(orZero(text(r, c, "early_leave_minutes"))),
                        worked.isEmpty() ? null : Double.valueOf(worked));
                recordsByEmployeeDay.put(key(d.employeeId(), day), d);
                attendanceRowCount++;
            });
        }
    }

    // ------------------------------------------------------------------ queries

    /** Find by employee id (E0001) or by label (Employee_001), case-insensitive. */
    public Optional<Employee> findEmployee(String idOrLabel) {
        if (idOrLabel == null) {
            return Optional.empty();
        }
        String k = idOrLabel.trim();
        Employee e = employeesById.get(k.toUpperCase(Locale.ROOT));
        return Optional.ofNullable(e != null ? e : employeesByLabel.get(k.toLowerCase(Locale.ROOT)));
    }

    public Optional<WorkShift> shiftOf(Employee e) {
        return Optional.ofNullable(shifts.get(e.shiftId()));
    }

    public Optional<DailyRecord> record(String employeeId, LocalDate day) {
        return Optional.ofNullable(recordsByEmployeeDay.get(key(employeeId, day)));
    }

    public Collection<Employee> employees() {
        return Collections.unmodifiableCollection(employeesById.values());
    }

    public int attendanceRowCount() {
        return attendanceRowCount;
    }

    // ------------------------------------------------------------------ helpers

    private interface RowHandler {
        void handle(Row row, Map<String, Integer> columns);
    }

    private static void forEachRow(Workbook wb, String sheetName, RowHandler handler) {
        Sheet sheet = wb.getSheet(sheetName);
        if (sheet == null) {
            throw new IllegalStateException("Sheet '" + sheetName + "' not found in workbook");
        }
        Map<String, Integer> columns = new HashMap<>();
        Row header = sheet.getRow(sheet.getFirstRowNum());
        for (Cell cell : header) {
            columns.put(cell.getStringCellValue().trim(), cell.getColumnIndex());
        }
        for (int i = sheet.getFirstRowNum() + 1; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            if (row != null && row.getCell(0) != null && !text(row.getCell(0)).isEmpty()) {
                handler.handle(row, columns);
            }
        }
    }

    private static String text(Row row, Map<String, Integer> columns, String name) {
        Integer idx = columns.get(name);
        if (idx == null) {
            throw new IllegalStateException("Column '" + name + "' not found");
        }
        return text(row.getCell(idx));
    }

    private static String text(Cell cell) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        switch (type) {
            case STRING:
                return cell.getStringCellValue().trim();
            case NUMERIC:
                if (DateUtil.isCellDateFormatted(cell)) {
                    return cell.getLocalDateTimeCellValue().toLocalDate().toString();
                }
                double v = cell.getNumericCellValue();
                return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
            case BOOLEAN:
                return String.valueOf(cell.getBooleanCellValue());
            default:
                return "";
        }
    }

    private static LocalDate date(Row row, Map<String, Integer> columns, String name) {
        Cell cell = row.getCell(columns.get(name));
        if (cell != null && cell.getCellType() == CellType.NUMERIC) {
            return cell.getLocalDateTimeCellValue().toLocalDate();
        }
        return LocalDate.parse(text(cell).substring(0, 10));
    }

    private static LocalDateTime stamp(String s) {
        return s.isEmpty() ? null : LocalDateTime.parse(s, STAMP);
    }

    private static String orZero(String s) {
        return s.isEmpty() ? "0" : s;
    }

    private static String key(String employeeId, LocalDate day) {
        return employeeId + "|" + day;
    }
}
