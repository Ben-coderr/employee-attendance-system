package dz.pointage.attendance;

import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.jdbc.core.RowMapper;

/** One attendance record as shown in tables and returned by the API. */
public record AttendanceRecordView(long recordId, String employeeId, String fullName, String departmentId,
                                   String departmentName, LocalDate workDate, String scheduleId,
                                   LocalDateTime scheduledStart, LocalDateTime scheduledEnd,
                                   LocalDateTime arrivalTime, LocalDateTime departureTime, String status,
                                   Integer lateMinutes, Integer earlyLeaveMinutes, Integer workedMinutes,
                                   String source, boolean corrected, String legacyStatus,
                                   String checkinWorkstation, String checkoutWorkstation, int version) {

    public boolean late() {
        return lateMinutes != null && lateMinutes > 0;
    }

    static final String SELECT = """
            SELECT r.record_id, r.employee_id, e.full_name, e.department_id, d.name AS department_name, r.work_date,
                   r.schedule_id, r.scheduled_start, r.scheduled_end, r.arrival_time, r.departure_time, r.status,
                   r.late_minutes, r.early_leave_minutes, r.worked_minutes, r.source, r.is_corrected, r.legacy_status,
                   wi.name AS ws_in, wo.name AS ws_out, r.version
            FROM attendance_records r
            JOIN employees e   ON e.employee_id = r.employee_id
            JOIN departments d ON d.department_id = e.department_id
            LEFT JOIN workstations wi ON wi.workstation_id = r.checkin_workstation_id
            LEFT JOIN workstations wo ON wo.workstation_id = r.checkout_workstation_id
            """;

    static final RowMapper<AttendanceRecordView> MAPPER = (rs, i) -> new AttendanceRecordView(
            rs.getLong("record_id"), rs.getString("employee_id"), rs.getString("full_name"),
            rs.getString("department_id"), rs.getString("department_name"), rs.getDate("work_date").toLocalDate(),
            rs.getString("schedule_id"), rs.getTimestamp("scheduled_start").toLocalDateTime(),
            rs.getTimestamp("scheduled_end").toLocalDateTime(),
            rs.getTimestamp("arrival_time") == null ? null : rs.getTimestamp("arrival_time").toLocalDateTime(),
            rs.getTimestamp("departure_time") == null ? null : rs.getTimestamp("departure_time").toLocalDateTime(),
            rs.getString("status"), (Integer) rs.getObject("late_minutes"), (Integer) rs.getObject("early_leave_minutes"),
            (Integer) rs.getObject("worked_minutes"), rs.getString("source"), rs.getBoolean("is_corrected"),
            rs.getString("legacy_status"), rs.getString("ws_in"), rs.getString("ws_out"), rs.getInt("version"));
}
