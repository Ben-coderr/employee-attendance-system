package dz.pointage.model;

/** One row of the Employees sheet (master data). */
public record Employee(String id, String label, String departmentId, String departmentName,
                       String jobTitle, String shiftId, boolean active) {

    public Role role() {
        return Role.fromJobTitle(jobTitle);
    }
}
