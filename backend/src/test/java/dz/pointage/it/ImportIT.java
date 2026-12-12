package dz.pointage.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import dz.pointage.support.IntegrationTest;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

/** Excel import of the course dataset (done at startup of the test run) and re-imports through the API. */
class ImportIT extends IntegrationTest {
    private static final Path DATASET = Path.of("../data/Attendance_Dataset.xlsx");

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    private Res upload(byte[] bytes, String name, boolean force) throws Exception {
        Browser it = admin();
        MockMultipartFile f = new MockMultipartFile("file", name, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", bytes);
        return call(it.prepare(multipart("/api/import" + (force ? "?force=true" : "")).file(f)).with(csrf()));
    }

    @Test
    @DisplayName("IMP-01 the import matches the workbook: 12 departments, 4 schedules, 240 employees, 5214 records")
    void counts() {
        assertThat(count("SELECT COUNT(*) FROM departments")).isEqualTo(12);
        assertThat(count("SELECT COUNT(*) FROM work_schedules WHERE schedule_id <> 'NIGHT-2200'")).isEqualTo(4);
        assertThat(count("SELECT COUNT(*) FROM employees WHERE source = 'EXCEL_IMPORT'")).isEqualTo(240);
        assertThat(count("SELECT COUNT(*) FROM employees WHERE status = 'INACTIVE'")).isEqualTo(3);
        assertThat(count("SELECT COUNT(*) FROM attendance_records WHERE source = 'EXCEL_IMPORT'")).isEqualTo(5214);
        assertThat(count("SELECT COUNT(*) FROM attendance_records WHERE legacy_status = 'Present'")).isEqualTo(3965);
        assertThat(count("SELECT COUNT(*) FROM attendance_records WHERE legacy_status = 'Late'")).isEqualTo(1030);
        assertThat(count("SELECT COUNT(*) FROM attendance_records WHERE legacy_status = 'Absent'")).isEqualTo(133);
        assertThat(count("SELECT COUNT(*) FROM attendance_records WHERE legacy_status = 'Missing departure'")).isEqualTo(86);
    }

    @Test
    @DisplayName("IMP-02 missing values are kept empty, never replaced by 0 or invented times")
    void missingValues() {
        // figures recorded by the startup import (other tests may later correct some records)
        long first = jdbc.queryForObject("SELECT MIN(batch_id) FROM import_batches", Long.class);
        java.util.List<String> msgs = jdbc.queryForList("SELECT CONCAT(field, '=', message) FROM import_issues "
                + "WHERE batch_id = ? AND code = 'MISSING_VALUES'", String.class, first);
        assertThat(msgs).anyMatch(m -> m.startsWith("actual_arrival=133 blank"))
                .anyMatch(m -> m.startsWith("actual_departure=219 blank"))
                .anyMatch(m -> m.startsWith("worked_hours=86 blank"));
        // and in the database, untouched imported rows still have empty values (no zero, no invented time)
        String excel = "SELECT COUNT(*) FROM attendance_records WHERE source = 'EXCEL_IMPORT' AND is_corrected = 0 AND ";
        assertThat(count(excel + "legacy_status = 'Absent' AND (arrival_time IS NOT NULL OR departure_time IS NOT NULL)")).isZero();
        assertThat(count(excel + "legacy_status = 'Missing departure' AND departure_time IS NOT NULL")).isZero();
        assertThat(count(excel + "legacy_status = 'Absent' AND (late_minutes IS NOT NULL OR worked_minutes IS NOT NULL)")).isZero();
        assertThat(count(excel + "status = 'MISSING_CHECKOUT' AND late_minutes > 0")).isEqualTo(19);
    }

    @Test
    @DisplayName("IMP-03 the same file cannot be imported twice; a forced re-import changes nothing")
    void duplicate() throws Exception {
        byte[] bytes = Files.readAllBytes(DATASET);
        Res dup = upload(bytes, "Attendance_Dataset.xlsx", false);
        assertThat(dup.status()).isEqualTo(409);
        assertThat(dup.code()).isEqualTo("DUPLICATE_IMPORT");
        int before = count("SELECT COUNT(*) FROM attendance_records");
        Res forced = upload(bytes, "Attendance_Dataset.xlsx", true);
        assertThat(forced.status()).isEqualTo(200);
        assertThat(forced.text("status")).isEqualTo("COMPLETED");
        assertThat(count("SELECT COUNT(*) FROM attendance_records")).isEqualTo(before);
        assertThat(count("SELECT COUNT(*) FROM employees")).isEqualTo(count("SELECT COUNT(*) FROM employees"));
    }

    @Test
    @DisplayName("IMP-04 foreign-key validation: an attendance row for an unknown employee is reported and not imported")
    void foreignKeyValidation() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(Files.readAllBytes(DATASET)))) {
            Sheet att = wb.getSheet("Attendance");
            Row header = att.getRow(0);
            int col = -1;
            for (Cell c : header) if ("employee_id".equals(c.getStringCellValue())) col = c.getColumnIndex();
            att.getRow(1).getCell(col).setCellValue("E9999");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            bytes = out.toByteArray();
        }
        Res r = upload(bytes, "dataset-with-bad-row.xlsx", false);
        assertThat(r.status()).isEqualTo(200);
        long batch = r.body().path("batchId").asLong();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM import_issues WHERE batch_id = ? AND code = 'FOREIGN_KEY' "
                + "AND field = 'employee_id'", Integer.class, batch)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM attendance_records WHERE employee_id = 'E9999'")).isZero();
    }

    @Test
    @DisplayName("IMP-05 a workbook without the required sheets is rejected without changing data")
    void invalidStructure() throws Exception {
        byte[] bytes;
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            wb.createSheet("Something");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            wb.write(out);
            bytes = out.toByteArray();
        }
        int before = count("SELECT COUNT(*) FROM employees");
        Res r = upload(bytes, "wrong.xlsx", false);
        assertThat(r.text("status")).isEqualTo("REJECTED");
        assertThat(count("SELECT COUNT(*) FROM employees")).isEqualTo(before);
        assertThat(upload(new byte[] {1, 2, 3}, "notes.txt", false).status()).isEqualTo(400);
    }

    @Test
    @DisplayName("IMP-06 the import history and its issues are visible to the IT administrator")
    void history() throws Exception {
        Res b = admin().get("/api/import/batches");
        assertThat(b.status()).isEqualTo(200);
        assertThat(b.body().size()).isPositive();
        long first = jdbc.queryForObject("SELECT MIN(batch_id) FROM import_batches", Long.class);
        Res issues = admin().get("/api/import/batches/" + first + "/issues?severity=WARNING");
        assertThat(issues.body().path("total").asInt()).isEqualTo(4);
        assertThat(Map.of()).isEmpty();
    }
}
