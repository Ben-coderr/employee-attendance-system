package dz.pointage.model;

/** RBAC roles (SRS stakeholders: Employee, Department Manager, HR, IT). */
public enum Role {
    EMPLOYEE, MANAGER, HR, IT;

    /** The dataset has no role column: derive it from the job title (same rule as generate_load_sql.py). */
    public static Role fromJobTitle(String jobTitle) {
        String t = jobTitle == null ? "" : jobTitle.toLowerCase();
        if (t.startsWith("hr ") || t.contains("human resources")) {
            return HR;
        }
        if (t.contains("system administrator")) {
            return IT;
        }
        return EMPLOYEE;
    }
}
