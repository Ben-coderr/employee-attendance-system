package dz.pointage;

import dz.pointage.core.AttendanceService;
import dz.pointage.model.EventType;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttendanceServiceTest {

    private static final LocalDateTime DAY = LocalDateTime.of(2026, 12, 14, 0, 0);

    private AttendanceService service() throws Exception {
        return new AttendanceService(TestData.repo(), 5, null);
    }

    @Test
    void graceAndShiftAreRespected() throws Exception {
        AttendanceService s = service();
        // E0001 works 08:30-16:30, grace 5 min
        assertEquals("ON_TIME", s.record("E0001", EventType.IN, DAY.withHour(8).withMinute(34), "T", null).event().status());
        AttendanceService.Decision late = s.record("E0002", EventType.IN, DAY.withHour(8).withMinute(6), "T", null);
        assertEquals("LATE", late.event().status());          // E0002 works 08:00-16:00
        assertEquals(6, late.event().lateMinutes());
        // E0022 (HR Manager) works the 14:00-22:00 shift: 14:20 is late, 08:00 logic would be wrong
        assertEquals(20, s.record("E0022", EventType.IN, DAY.withHour(14).withMinute(20), "T", null).event().lateMinutes());
    }

    @Test
    void tp5RulesSixAndSeven() throws Exception {
        AttendanceService s = service();
        assertFalse(s.record("E0003", EventType.OUT, DAY.withHour(16), "T", null).accepted(), "OUT before any IN");
        assertTrue(s.record("E0003", EventType.IN, DAY.withHour(8), "T", null).accepted());
        assertFalse(s.record("E0003", EventType.IN, DAY.withHour(9), "T", null).accepted(), "R7 second arrival");
        assertFalse(s.record("E0003", EventType.OUT, DAY.withHour(7), "T", null).accepted(), "R6 departure < arrival");
        AttendanceService.Decision out = s.record("E0003", EventType.OUT, DAY.withHour(15).withMinute(50), "T", null);
        assertTrue(out.accepted());
        assertEquals("EARLY_LEAVE (10 min)", out.event().status());
        assertFalse(s.record("E0003", EventType.OUT, DAY.withHour(17), "T", null).accepted(), "R7 second departure");
    }

    @Test
    void unknownAndInactiveEmployeesAreRejected() throws Exception {
        AttendanceService s = service();
        assertFalse(s.record("E9999", EventType.IN, DAY.withHour(8), "T", null).accepted());
        assertFalse(s.record("E0065", EventType.IN, DAY.withHour(8), "T", null).accepted());   // inactive
    }
}
