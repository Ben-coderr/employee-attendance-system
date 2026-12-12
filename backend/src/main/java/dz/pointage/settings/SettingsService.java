package dz.pointage.settings;

import dz.pointage.audit.AuditService;
import dz.pointage.common.ApiException;
import dz.pointage.security.CurrentUser;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.stereotype.Service;

/** Business settings stored in app_settings and editable by the IT administrator. */
@Service
public class SettingsService {
    public static final String REQUIRE_WORKSTATION = "checkin.require_workstation";
    public static final String ALLOWED_NETWORKS = "checkin.allowed_networks";
    public static final String EARLY_WINDOW = "checkin.early_window_minutes";
    public static final String CLOSE_AFTER = "attendance.close_after_minutes";
    public static final String REPEATED_LATE = "attendance.repeated_late_threshold";
    public static final String WORKING_DAYS = "calendar.working_days";
    public static final String LIVE_SINCE = "system.live_since";
    public static final String LAST_CLOSED = "system.last_closed_date";

    private static final Set<String> SYSTEM_KEYS = Set.of(LIVE_SINCE, LAST_CLOSED);

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final Map<String, String> cache = new ConcurrentHashMap<>();

    public SettingsService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public record Setting(String key, String value, String description, String updatedBy, boolean editable) {}

    public List<Setting> all() {
        return jdbc.query("SELECT setting_key, value, description, updated_by FROM app_settings ORDER BY setting_key",
                (rs, i) -> new Setting(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        !SYSTEM_KEYS.contains(rs.getString(1))));
    }

    /** Forgets cached values (after a database restore, and in tests). */
    public void reload() {
        cache.clear();
    }

    public String get(String key) {
        return cache.computeIfAbsent(key, k -> jdbc.query("SELECT value FROM app_settings WHERE setting_key = ?",
                rs -> rs.next() ? rs.getString(1) : "", k));
    }

    public boolean getBoolean(String key) { return Boolean.parseBoolean(get(key)); }

    public int getInt(String key) {
        try { return Integer.parseInt(get(key).trim()); } catch (NumberFormatException e) { return 0; }
    }

    public LocalDate getDate(String key) {
        String v = get(key);
        return v == null || v.isBlank() ? null : LocalDate.parse(v);
    }

    public Set<DayOfWeek> workingDays() {
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (String d : get(WORKING_DAYS).split(",")) {
            String t = d.trim().toUpperCase(Locale.ROOT);
            for (DayOfWeek w : DayOfWeek.values()) if (w.name().startsWith(t) && !t.isEmpty()) days.add(w);
        }
        return days;
    }

    public boolean isWorkingDay(LocalDate d) {
        return workingDays().contains(d.getDayOfWeek());
    }

    public boolean isAllowedNetwork(String ip) {
        String list = get(ALLOWED_NETWORKS);
        if (list == null || list.isBlank()) return true;
        if (ip == null) return false;
        for (String cidr : list.split(",")) {
            String c = cidr.trim();
            if (c.isEmpty()) continue;
            try {
                if (new IpAddressMatcher(c).matches(ip)) return true;
            } catch (IllegalArgumentException ignored) {
                // an invalid entry never matches
            }
        }
        return false;
    }

    /** Change by an administrator, with validation and audit. */
    public Setting update(String key, String value) {
        if (SYSTEM_KEYS.contains(key)) throw ApiException.badRequest("READ_ONLY_SETTING", "This setting is managed by the system");
        String old = get(key);
        if (old == null || old.isEmpty() && !exists(key)) throw ApiException.notFound("Setting " + key);
        String v = value == null ? "" : value.trim();
        validate(key, v);
        setInternal(key, v, CurrentUser.get().username());
        audit.log("SETTING_CHANGED", "SETTING", key, old + " -> " + v);
        return all().stream().filter(s -> s.key().equals(key)).findFirst().orElseThrow();
    }

    /** Change made by the system itself (no audit noise for bookkeeping keys). */
    public void setInternal(String key, String value, String by) {
        jdbc.update("UPDATE app_settings SET value = ?, updated_by = ? WHERE setting_key = ?", value, by, key);
        cache.put(key, value);
    }

    private boolean exists(String key) {
        Integer n = jdbc.queryForObject("SELECT COUNT(*) FROM app_settings WHERE setting_key = ?", Integer.class, key);
        return n != null && n > 0;
    }

    private void validate(String key, String v) {
        switch (key) {
            case REQUIRE_WORKSTATION -> {
                if (!v.equals("true") && !v.equals("false")) throw ApiException.badRequest("INVALID_SETTING", "Use true or false");
            }
            case EARLY_WINDOW, CLOSE_AFTER, REPEATED_LATE -> {
                try {
                    int n = Integer.parseInt(v);
                    if (n < 0 || n > 1440) throw new NumberFormatException();
                } catch (NumberFormatException e) {
                    throw ApiException.badRequest("INVALID_SETTING", "Enter a whole number between 0 and 1440");
                }
            }
            case WORKING_DAYS -> {
                String backup = cache.get(WORKING_DAYS);
                cache.put(WORKING_DAYS, v);
                boolean ok = !workingDays().isEmpty();
                if (backup != null) cache.put(WORKING_DAYS, backup);
                if (!ok) throw ApiException.badRequest("INVALID_SETTING", "List days like MON,TUE,WED,THU,FRI");
            }
            case ALLOWED_NETWORKS -> {
                for (String c : v.split(",")) {
                    if (c.isBlank()) continue;
                    try { new IpAddressMatcher(c.trim()); } catch (IllegalArgumentException e) {
                        throw ApiException.badRequest("INVALID_SETTING", "Invalid network: " + c.trim());
                    }
                }
            }
            default -> {
                try { LocalDate.parse(v); } catch (DateTimeParseException e) { /* free text */ }
            }
        }
    }
}
