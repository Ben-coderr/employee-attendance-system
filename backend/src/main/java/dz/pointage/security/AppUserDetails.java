package dz.pointage.security;

import java.io.Serial;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * The signed-in user as kept in the HTTP session.
 *
 * @param departmentId        the employee's own department (null for accounts without an employee)
 * @param managedDepartmentId the department a DEPT_MANAGER may see (null for other roles)
 */
public record AppUserDetails(long userId, String username, String passwordHash, Role role,
                             String employeeId, String fullName, String departmentId,
                             String managedDepartmentId, boolean active, boolean locked,
                             boolean mustChangePassword) implements UserDetails {
    @Serial
    private static final long serialVersionUID = 1L;

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role.authority()));
    }

    @Override public String getPassword() { return passwordHash; }
    @Override public String getUsername() { return username; }
    @Override public boolean isEnabled() { return active; }
    @Override public boolean isAccountNonLocked() { return !locked; }

    public boolean hasRole(Role r) { return role == r; }
    public boolean isHr() { return Role.HR.contains(role); }
    public boolean isCompanyWide() { return Role.COMPANY_WIDE.contains(role); }
    public boolean hasEmployee() { return employeeId != null; }

    /** Department filter applied to every attendance query of this user (null = all departments). */
    public String departmentScope() {
        return role == Role.DEPT_MANAGER ? managedDepartmentId : null;
    }

    /** Copy without the password hash, for the session. */
    public AppUserDetails withoutPassword() {
        return new AppUserDetails(userId, username, "", role, employeeId, fullName, departmentId,
                managedDepartmentId, active, locked, mustChangePassword);
    }
}
