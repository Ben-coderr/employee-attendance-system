package dz.pointage.importer;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;

/** Tolerant cell readers: the workbook mixes real Excel dates, numbers and text. Blank stays null. */
final class WorkbookReader {
    private static final DataFormatter FORMAT = new DataFormatter(Locale.ROOT);
    private static final DateTimeFormatter[] DATE_TIMES = {
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"), DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")};

    private WorkbookReader() {}

    /** Column index by header name (case and spaces ignored). */
    static Map<String, Integer> headers(Sheet sheet) {
        Map<String, Integer> h = new HashMap<>();
        Row r = sheet.getRow(sheet.getFirstRowNum());
        if (r == null) return h;
        for (Cell c : r) {
            String v = FORMAT.formatCellValue(c).trim().toLowerCase(Locale.ROOT);
            if (!v.isEmpty()) h.put(v, c.getColumnIndex());
        }
        return h;
    }

    static boolean isBlankRow(Row r) {
        if (r == null) return true;
        for (Cell c : r) if (c != null && c.getCellType() != CellType.BLANK && !FORMAT.formatCellValue(c).isBlank()) return false;
        return true;
    }

    static String text(Row r, Integer col) {
        if (r == null || col == null) return null;
        Cell c = r.getCell(col);
        if (c == null || c.getCellType() == CellType.BLANK) return null;
        if (c.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
            LocalDateTime t = c.getLocalDateTimeCellValue();
            return t.toLocalTime().equals(LocalTime.MIDNIGHT) ? t.toLocalDate().toString() : t.toString().replace('T', ' ');
        }
        String v = FORMAT.formatCellValue(c).trim();
        return v.isEmpty() ? null : v;
    }

    static LocalDate date(Row r, Integer col) {
        if (r == null || col == null) return null;
        Cell c = r.getCell(col);
        if (c != null && c.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
            return c.getLocalDateTimeCellValue().toLocalDate();
        }
        String s = text(r, col);
        if (s == null) return null;
        String d = s.length() >= 10 ? s.substring(0, 10) : s;
        return LocalDate.parse(d); // throws DateTimeParseException, reported by the caller
    }

    static LocalDateTime dateTime(Row r, Integer col) {
        if (r == null || col == null) return null;
        Cell c = r.getCell(col);
        if (c != null && c.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(c)) {
            return c.getLocalDateTimeCellValue().withSecond(0).withNano(0);
        }
        String s = text(r, col);
        if (s == null) return null;
        for (DateTimeFormatter f : DATE_TIMES) {
            try {
                return LocalDateTime.parse(s, f);
            } catch (DateTimeParseException ignored) {
                // try the next format
            }
        }
        throw new DateTimeParseException("Unrecognised date-time", s, 0);
    }

    static LocalTime time(Row r, Integer col) {
        if (r == null || col == null) return null;
        Cell c = r.getCell(col);
        if (c != null && c.getCellType() == CellType.NUMERIC) {
            if (DateUtil.isCellDateFormatted(c)) return c.getLocalDateTimeCellValue().toLocalTime().withSecond(0);
            double fraction = c.getNumericCellValue() % 1;
            int minutes = (int) Math.round(fraction * 24 * 60);
            return LocalTime.of((minutes / 60) % 24, minutes % 60);
        }
        String s = text(r, col);
        if (s == null) return null;
        return LocalTime.parse(s.length() == 4 ? "0" + s : s.length() > 5 ? s.substring(0, 5) : s);
    }

    static Integer integer(Row r, Integer col) {
        BigDecimal d = decimal(r, col);
        return d == null ? null : d.intValue();
    }

    static BigDecimal decimal(Row r, Integer col) {
        if (r == null || col == null) return null;
        Cell c = r.getCell(col);
        if (c == null || c.getCellType() == CellType.BLANK) return null;
        if (c.getCellType() == CellType.NUMERIC) return BigDecimal.valueOf(c.getNumericCellValue());
        String s = text(r, col);
        if (s == null) return null;
        return new BigDecimal(s.replace(',', '.'));
    }
}
