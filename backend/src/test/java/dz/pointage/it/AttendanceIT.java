package dz.pointage.it;

import static org.assertj.core.api.Assertions.assertThat;

import dz.pointage.attendance.DayCloseService;
import dz.pointage.settings.SettingsService;
import dz.pointage.support.IntegrationTest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Check-in / check-out rules through the REST API (server clock, registered workstation). */
class AttendanceIT extends IntegrationTest {
    private static final LocalDate TUE = LocalDate.of(2026, 12, 8);
    private static final LocalDate WED = LocalDate.of(2026, 12, 9);
    private static final LocalDate THU = LocalDate.of(2026, 12, 10);

    @Autowired DayCloseService dayClose;

    private Res checkIn(Browser b) throws Exception {
        return b.post("/api/attendance/check-in", null);
    }

    private Res checkOut(Browser b) throws Exception {
        return b.post("/api/attendance/check-out", null);
    }

    @Test
    @DisplayName("ATT-01 on-time check-in is recorded with the server time, not late")
    void onTime() throws Exception {
        String emp = employeeOn("DAY-0800", 0);
        Browser b = employeeAtWorkstation(emp);
        at(TUE.atTime(7, 55));
        Res r = checkIn(b);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().at("/record/status").asText()).isEqualTo("IN_PROGRESS");
        assertThat(r.body().at("/record/lateMinutes").asInt()).isZero();
        assertThat(r.body().at("/record/arrivalTime").asText()).isEqualTo("2026-12-08T07:55:00");
        assertThat(r.body().at("/record/source").asText()).isEqualTo("WEB_CHECKIN");
    }

    @Test
    @DisplayName("ATT-02 late check-in: minutes after the employee's own start, department manager notified")
    void late() throws Exception {
        String emp = employeeOn("DAY-0830", 0);
        Browser b = employeeAtWorkstation(emp);
        at(TUE.atTime(8, 47));
        Res r = checkIn(b);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().at("/record/lateMinutes").asInt()).isEqualTo(17);
        Integer notes = jdbc.queryForObject("""
                SELECT COUNT(*) FROM notifications n JOIN user_accounts u ON u.user_id = n.recipient_user_id
                WHERE n.type = 'LATE_ARRIVAL' AND n.message LIKE ? AND u.role_code = 'DEPT_MANAGER'""",
                Integer.class, "%" + emp + "%");
        assertThat(notes).isPositive();
    }

    @Test
    @DisplayName("ATT-03 duplicate check-in is refused")
    void duplicate() throws Exception {
        Browser b = employeeAtWorkstation(employeeOn("DAY-0800", 1));
        at(WED.atTime(7, 50));
        assertThat(checkIn(b).status()).isEqualTo(200);
        at(WED.atTime(7, 52));
        Res again = checkIn(b);
        assertThat(again.status()).isEqualTo(409);
        assertThat(again.code()).isEqualTo("ALREADY_CHECKED_IN");
        Integer rows = jdbc.queryForObject("SELECT COUNT(*) FROM attendance_records WHERE employee_id = ? AND work_date = ?",
                Integer.class, employeeOn("DAY-0800", 1), WED);
        assertThat(rows).isEqualTo(1);
    }

    @Test
    @DisplayName("ATT-04 check-out without check-in is refused")
    void checkOutWithoutCheckIn() throws Exception {
        Browser b = employeeAtWorkstation(employeeOn("DAY-0800", 2));
        at(TUE.atTime(12, 0));
        Res r = checkOut(b);
        assertThat(r.status()).isEqualTo(409);
        assertThat(r.code()).isEqualTo("NOT_CHECKED_IN");
    }

    @Test
    @DisplayName("ATT-05 check-out: early departure and worked time computed, then a second check-out is refused")
    void checkOut() throws Exception {
        String emp = employeeOn("DAY-0800", 3);
        Browser b = employeeAtWorkstation(emp);
        at(TUE.atTime(8, 0));
        assertThat(checkIn(b).status()).isEqualTo(200);
        at(TUE.atTime(15, 40));
        Res out = checkOut(b);
        assertThat(out.status()).isEqualTo(200);
        assertThat(out.body().at("/record/status").asText()).isEqualTo("PRESENT");
        assertThat(out.body().at("/record/earlyLeaveMinutes").asInt()).isEqualTo(20);
        assertThat(out.body().at("/record/workedMinutes").asInt()).isEqualTo(460);
        at(TUE.atTime(15, 45));
        Res again = checkOut(b);
        assertThat(again.status()).isEqualTo(409);
        assertThat(again.code()).isEqualTo("ALREADY_CHECKED_OUT");
    }

    @Test
    @DisplayName("ATT-06 check-in too early, after the shift and on a non-working day are refused")
    void outsideShift() throws Exception {
        Browser b = employeeAtWorkstation(employeeOn("SHIFT-1400", 0));
        at(TUE.atTime(11, 0));
        assertThat(checkIn(b).code()).isEqualTo("TOO_EARLY");
        at(TUE.atTime(22, 30));
        assertThat(checkIn(b).code()).isEqualTo("SHIFT_ENDED");
        at(LocalDate.of(2026, 12, 12).atTime(14, 0));     // Saturday
        assertThat(checkIn(b).code()).isEqualTo("NOT_A_WORKING_DAY");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM attendance_records WHERE employee_id = ? AND work_date >= '2026-12-07'",
                Integer.class, employeeOn("SHIFT-1400", 0))).isZero();
    }

    @Test
    @DisplayName("ATT-07 different schedules: the same clock time is late for one shift and on time for another")
    void differentSchedules() throws Exception {
        Browser early = employeeAtWorkstation(employeeOn("SHIFT-0600", 0));
        Browser day = employeeAtWorkstation(employeeOn("DAY-0830", 2));
        at(THU.atTime(8, 20));
        assertThat(checkIn(early).body().at("/record/lateMinutes").asInt()).isEqualTo(140);
        assertThat(checkIn(day).body().at("/record/lateMinutes").asInt()).isZero();
    }

    @Test
    @DisplayName("ATT-08 overnight schedule: check-in at night, check-out the next morning on the same record")
    void overnight() throws Exception {
        Browser hr = login(accountWithRole("HR_MANAGER", 0));
        assertThat(hr.post("/api/schedules", Map.of("scheduleId", "NIGHT-2200", "name", "Night shift 22:00-06:00",
                "startTime", "22:00", "endTime", "06:00", "plannedHours", 8, "graceMinutes", 0)).status()).isEqualTo(200);
        String emp = employeeOn("DAY-0800", 4);
        assertThat(hr.post("/api/schedules/NIGHT-2200/assign", Map.of("employeeIds", List.of(emp))).status()).isEqualTo(200);
        Browser b = employeeAtWorkstation(emp);
        at(TUE.atTime(22, 10));
        Res in = checkIn(b);
        assertThat(in.status()).isEqualTo(200);
        assertThat(in.body().at("/record/lateMinutes").asInt()).isEqualTo(10);
        at(WED.atTime(5, 30));
        Res out = checkOut(b);
        assertThat(out.status()).isEqualTo(200);
        assertThat(out.body().at("/record/workDate").asText()).isEqualTo("2026-12-08");
        assertThat(out.body().at("/record/earlyLeaveMinutes").asInt()).isEqualTo(30);
        assertThat(out.body().at("/record/workedMinutes").asInt()).isEqualTo(440);
        assertThat(out.body().at("/record/status").asText()).isEqualTo("LATE");
    }

    @Test
    @DisplayName("WS-01 check-in from a computer that is not a registered workstation is refused and audited")
    void noWorkstation() throws Exception {
        String emp = employeeOn("DAY-0800", 5);
        Browser b = login(user(emp));
        at(TUE.atTime(7, 58));
        Res r = checkIn(b);
        assertThat(r.status()).isEqualTo(403);
        assertThat(r.code()).isEqualTo("WORKSTATION_REQUIRED");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM audit_logs WHERE action = 'CHECKIN_REJECTED' AND actor_username = ?",
                Integer.class, user(emp))).isPositive();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM attendance_records WHERE employee_id = ? AND work_date = ?",
                Integer.class, emp, TUE)).isZero();
    }

    @Test
    @DisplayName("WS-02 a workstation assigned to one employee cannot be used by another")
    void assignedWorkstation() throws Exception {
        String owner = employeeOn("DAY-0800", 6);
        String other = employeeOn("DAY-0800", 7);
        Browser b = login(user(other));
        b.workstation = registerWorkstation("PC-PERSONAL-" + owner, owner);
        at(TUE.atTime(7, 58));
        assertThat(checkIn(b).code()).isEqualTo("WORKSTATION_NOT_ASSIGNED");
        Browser ownerBrowser = login(user(owner));
        ownerBrowser.workstation = b.workstation;
        assertThat(checkIn(ownerBrowser).status()).isEqualTo(200);
    }

    @Test
    @DisplayName("WS-03 a deactivated workstation is refused")
    void inactiveWorkstation() throws Exception {
        String emp = employeeOn("DAY-0800", 8);
        Browser b = employeeAtWorkstation(emp);
        Long id = jdbc.queryForObject("SELECT MAX(workstation_id) FROM workstations", Long.class);
        assertThat(admin().put("/api/workstations/" + id, Map.of("active", false)).status()).isEqualTo(200);
        at(TUE.atTime(7, 58));
        assertThat(checkIn(b).code()).isEqualTo("WORKSTATION_INACTIVE");
    }

    @Test
    @DisplayName("WS-04 requests from outside the company network are refused")
    void network() throws Exception {
        Browser b = employeeAtWorkstation(employeeOn("DAY-0800", 9));
        Browser it = admin();
        String old = settings.get("checkin.allowed_networks");
        try {
            assertThat(it.put("/api/settings/checkin.allowed_networks", Map.of("value", "10.99.0.0/16")).status()).isEqualTo(200);
            at(TUE.atTime(7, 58));
            assertThat(checkIn(b).code()).isEqualTo("NETWORK_NOT_ALLOWED");
        } finally {
            it.put("/api/settings/checkin.allowed_networks", Map.of("value", old));
        }
        assertThat(checkIn(b).status()).isEqualTo(200);
    }

    @Test
    @DisplayName("ATT-09 repeated lateness: HR and the manager are alerted at the threshold (3 in a month)")
    void repeatedLateness() throws Exception {
        String emp = employeeOn("DAY-0830", 3);
        Browser b = employeeAtWorkstation(emp);
        for (LocalDate d : List.of(TUE, WED, THU)) {
            at(d.atTime(8, 45));
            assertThat(checkIn(b).status()).isEqualTo(200);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM notifications WHERE type = 'REPEATED_LATENESS' AND message LIKE ?",
                Integer.class, "%" + emp + "%")).isPositive();
    }

    @Test
    @DisplayName("ATT-10 day close: missing check-out and absence are recorded only after shift end + 120 min")
    void dayClose() throws Exception {
        LocalDate day = LocalDate.of(2026, 12, 15);
        String present = employeeOn("DAY-0800", 10);
        String absent = employeeOn("DAY-0800", 11);
        Browser b = employeeAtWorkstation(present);
        at(day.atTime(7, 58));
        assertThat(checkIn(b).status()).isEqualTo(200);
        String lastClosed = settings.get(SettingsService.LAST_CLOSED);
        try {
            settings.setInternal(SettingsService.LAST_CLOSED, "2026-12-14", "test");
            at(day.atTime(17, 59));
            dayClose.run();
            assertThat(statusOf(present, day)).isEqualTo("IN_PROGRESS");
            assertThat(statusOf(absent, day)).isNull();
            at(day.atTime(18, 5));
            dayClose.run();
            assertThat(statusOf(present, day)).isEqualTo("MISSING_CHECKOUT");
            assertThat(statusOf(absent, day)).isEqualTo("ABSENT");
            Map<String, Object> rec = jdbc.queryForMap("SELECT arrival_time, departure_time, worked_minutes FROM attendance_records "
                    + "WHERE employee_id = ? AND work_date = ?", absent, day);
            assertThat(rec.get("arrival_time")).isNull();       // no invented times
            assertThat(rec.get("departure_time")).isNull();
            assertThat(statusOf("E0065", day)).isNull();        // inactive employees are never marked absent
            at(day.atTime(18, 10));
            assertThat(checkOut(b).code()).isEqualTo("DAY_CLOSED");
        } finally {
            settings.setInternal(SettingsService.LAST_CLOSED, lastClosed, "test");
        }
    }

    private String statusOf(String emp, LocalDate day) {
        List<String> s = jdbc.queryForList("SELECT status FROM attendance_records WHERE employee_id = ? AND work_date = ?",
                String.class, emp, day);
        return s.isEmpty() ? null : s.get(0);
    }

    @SuppressWarnings("unused")
    private static LocalDateTime t(LocalDate d, int h, int m) {
        return d.atTime(h, m);
    }
}
