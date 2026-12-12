package dz.pointage.security;

import java.util.Locale;
import java.util.Set;

/** The six stakeholder roles of TD1 (table "roles" holds the same codes). */
public enum Role {
    EMPLOYEE, DEPT_MANAGER, HR_ASSISTANT, HR_MANAGER, IT_ADMIN, MANAGEMENT;

    public static final Set<Role> HR = Set.of(HR_MANAGER, HR_ASSISTANT);
    /** Roles that see attendance of the whole company. */
    public static final Set<Role> COMPANY_WIDE = Set.of(HR_MANAGER, HR_ASSISTANT, MANAGEMENT);

    public String authority() {
        return "ROLE_" + name();
    }

    /**
     * Proposed mapping from the workbook's job_title to an application role (documented in the
     * user manual). Department managers are designated separately, one per department.
     */
    public static Role fromJobTitle(String jobTitle) {
        String t = jobTitle == null ? "" : jobTitle.toLowerCase(Locale.ROOT);
        if (t.equals("hr manager")) return HR_MANAGER;
        if (t.equals("hr assistant") || t.equals("hr officer")) return HR_ASSISTANT;
        if (t.equals("system administrator")) return IT_ADMIN;
        return EMPLOYEE;
    }
}
