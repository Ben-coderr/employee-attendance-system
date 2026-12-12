package dz.pointage;

import dz.pointage.model.DailyRecord;
import dz.pointage.model.Role;
import dz.pointage.tp6.AttendanceLookupServer;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExcelRepositoryTest {

    @Test
    void loadsEveryRowOfTheWorkbook() throws Exception {
        assertEquals(240, TestData.repo().employees().size());
        assertEquals(5214, TestData.repo().attendanceRowCount());
    }

    @Test
    void findsEmployeeByIdOrLabelAndDerivesRole() throws Exception {
        assertEquals("E0001", TestData.repo().findEmployee("employee_001").orElseThrow().id());
        assertEquals("Procurement", TestData.repo().findEmployee("E0001").orElseThrow().departmentName());
        assertEquals(Role.HR, TestData.repo().findEmployee("E0022").orElseThrow().role());
        assertEquals(LocalTime.of(14, 0),
                TestData.repo().shiftOf(TestData.repo().findEmployee("E0022").orElseThrow()).orElseThrow().start());
    }

    @Test
    void readsLateAndAbsentDays() throws Exception {
        DailyRecord late = TestData.repo().record("E0001", LocalDate.of(2026, 10, 14)).orElseThrow();
        assertEquals("Late", late.status());
        assertEquals(14, late.lateMinutes());
        DailyRecord absent = TestData.repo().record("E0001", LocalDate.of(2026, 10, 22)).orElseThrow();
        assertNull(absent.arrival());
    }

    @Test
    void tp6LookupAnswers() throws Exception {
        AttendanceLookupServer s = new AttendanceLookupServer(TestData.repo());
        assertEquals("RESULT|Employee_001 (E0001, Procurement) on 2026-10-14: PRESENT, LATE by 14 min "
                + "(arrival 08:44, scheduled 08:30, departure 16:45)", s.answer("Employee_001|2026-10-14"));
        assertEquals("RESULT|Employee_001 (E0001, Procurement) on 2026-10-22: ABSENT", s.answer("E0001|2026-10-22"));
        assertTrue(s.answer("Employee_001|2026-10-05").contains("ON TIME"));
        assertTrue(s.answer("Nobody|2026-10-05").startsWith("NOT_FOUND"));
        assertTrue(s.answer("Employee_001|2026-10-10").contains("weekend"));
        assertTrue(s.answer("Employee_001|14/10/2026").startsWith("ERROR"));
    }
}
