package dz.pointage.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dz.pointage.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.support.TransactionTemplate;

/** The database itself enforces the business rules R1-R8, even for writes that bypass the application. */
class DatabaseIT extends IntegrationTest {
    @Autowired TransactionTemplate tx;

    private static final String INSERT = """
            INSERT INTO attendance_records (employee_id, work_date, schedule_id, scheduled_start, scheduled_end,
                arrival_time, departure_time, status, late_minutes, source)
            VALUES (?, ?, 'DAY-0800', CONCAT(?, ' 08:00:00'), CONCAT(?, ' 16:00:00'), ?, ?, ?, ?, 'WEB_CHECKIN')""";

    private int insert(String emp, String day, String arrival, String departure, String status) {
        return jdbc.update(INSERT, emp, day, day, day, arrival, departure, status, arrival == null ? null : 0);
    }

    @Test
    @DisplayName("DB-01 foreign key: a record for an unknown employee is refused (R5)")
    void foreignKey() {
        assertThatThrownBy(() -> insert("E9999", "2026-12-21", "2026-12-21 08:00:00", null, "IN_PROGRESS"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("DB-02 unique: one record per employee, day and shift (R7)")
    void unique() {
        String emp = jdbc.queryForObject("SELECT employee_id FROM attendance_records WHERE schedule_id = 'DAY-0800' "
                + "AND work_date = '2026-10-14' ORDER BY employee_id LIMIT 1", String.class);
        assertThatThrownBy(() -> insert(emp, "2026-10-14", "2026-10-14 08:00:00", null, "IN_PROGRESS"))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    @DisplayName("DB-03 check: departure before arrival is refused (R6)")
    void departureAfterArrival() {
        assertThatThrownBy(() -> insert("E0001", "2026-12-22", "2026-12-22 09:00:00", "2026-12-22 08:00:00", "PRESENT"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    @DisplayName("DB-04 check: an absence cannot carry times, a status must be known")
    void statusChecks() {
        assertThatThrownBy(() -> insert("E0001", "2026-12-23", "2026-12-23 08:00:00", null, "ABSENT"))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> insert("E0001", "2026-12-24", "2026-12-24 08:00:00", null, "ON_HOLIDAY"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    @DisplayName("DB-05 triggers: records cannot be deleted, times cannot change without an authorized correction")
    void recordTriggers() {
        assertThatThrownBy(() -> jdbc.update("DELETE FROM attendance_records WHERE employee_id = 'E0001' AND work_date = '2026-10-15'"))
                .hasMessageContaining("ATTENDANCE_NO_DELETE");
        assertThatThrownBy(() -> jdbc.update("UPDATE attendance_records SET arrival_time = '2026-10-15 07:00:00' "
                + "WHERE employee_id = 'E0001' AND work_date = '2026-10-15'"))
                .hasMessageContaining("CORRECTION_REQUIRED");
    }

    @Test
    @DisplayName("DB-06 triggers: audit log and correction history are append-only; the hash chain verifies")
    void auditAppendOnly() throws Exception {
        assertThatThrownBy(() -> jdbc.update("UPDATE audit_logs SET details = 'x' WHERE audit_id = 1"))
                .hasMessageContaining("AUDIT_APPEND_ONLY");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM audit_logs WHERE audit_id = 1"))
                .hasMessageContaining("AUDIT_APPEND_ONLY");
        // make sure a correction exists, then try to erase the history
        long rec = jdbc.queryForObject("SELECT record_id FROM attendance_records WHERE employee_id = 'E0030' AND work_date = '2026-10-30'",
                Long.class);
        int ver = jdbc.queryForObject("SELECT version FROM attendance_records WHERE record_id = ?", Integer.class, rec);
        Res c = login(accountWithRole("HR_MANAGER", 0)).put("/api/attendance/" + rec + "/correction",
                java.util.Map.of("arrival", "2026-10-30T07:59:00", "departure", "2026-10-30T16:00:00", "reason", "History test", "version", ver));
        assertThat(c.status()).isEqualTo(200);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM attendance_corrections WHERE record_id = ?", rec))
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE attendance_corrections SET reason = 'rewritten' WHERE record_id = ?", rec))
                .isInstanceOf(DataAccessException.class);
        Res v = admin().get("/api/audit/verify");
        assertThat(v.status()).isEqualTo(200);
        assertThat(v.body().path("chainValid").asBoolean()).isTrue();
        assertThat(v.body().path("rowsChecked").asInt()).isPositive();
    }

    @Test
    @DisplayName("DB-07 transaction rollback: a failure in the middle leaves nothing behind")
    void rollback() {
        int before = jdbc.queryForObject("SELECT COUNT(*) FROM attendance_records", Integer.class);
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
            insert("E0001", "2026-12-28", "2026-12-28 08:00:00", null, "IN_PROGRESS");
            insert("E0001", "2026-12-28", "2026-12-28 08:05:00", null, "IN_PROGRESS");   // duplicate: fails
        })).isInstanceOf(DuplicateKeyException.class);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM attendance_records", Integer.class)).isEqualTo(before);
    }

    @Test
    @DisplayName("DB-08 passwords and attendance codes are stored only as BCrypt hashes")
    void hashes() {
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_accounts WHERE password_hash NOT LIKE '$2%'", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM employees WHERE attendance_code_hash IS NOT NULL "
                + "AND attendance_code_hash NOT LIKE '$2%'", Integer.class)).isZero();
        assertThatThrownBy(() -> jdbc.update("UPDATE user_accounts SET password_hash = 'plaintext' WHERE username = 'e0001'"))
                .isInstanceOf(DataAccessException.class);
    }
}
