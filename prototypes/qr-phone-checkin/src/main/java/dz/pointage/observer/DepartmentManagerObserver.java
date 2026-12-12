package dz.pointage.observer;

import dz.pointage.model.AttendanceEvent;
import dz.pointage.model.Category;

import java.io.PrintWriter;

/**
 * Concrete observer for a department manager (FR-08): receives only the attendance events of
 * his/her own department, never other departments' data nor security alerts.
 */
public class DepartmentManagerObserver implements AttendanceObserver {

    private final PrintWriter output;
    private final String departmentId;

    public DepartmentManagerObserver(PrintWriter output, String departmentId) {
        this.output = output;
        this.departmentId = departmentId;
    }

    @Override
    public synchronized void update(AttendanceEvent event) {
        if (event.category() == Category.ATTENDANCE && departmentId.equalsIgnoreCase(event.departmentId())) {
            output.println(event.toWire());
        }
    }

    @Override
    public boolean isConnected() {
        return !output.checkError();
    }

    public String departmentId() {
        return departmentId;
    }
}
