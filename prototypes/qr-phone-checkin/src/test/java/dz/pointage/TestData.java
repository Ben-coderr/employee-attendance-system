package dz.pointage;

import dz.pointage.data.ExcelAttendanceRepository;

import java.nio.file.Path;

final class TestData {
    private static ExcelAttendanceRepository repo;

    static synchronized ExcelAttendanceRepository repo() throws Exception {
        if (repo == null) {
            repo = new ExcelAttendanceRepository(Path.of("data/Attendance_Dataset.xlsx"));
        }
        return repo;
    }

    private TestData() {
    }
}
