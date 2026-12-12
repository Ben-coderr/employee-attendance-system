package dz.pointage.security;

import dz.pointage.model.Employee;
import dz.pointage.model.Role;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * FR-06: the trusted-device registry. Only HR can enrol or revoke; at most one active phone per employee.
 * Persisted in a properties file (prototype stand-in for the trusted_devices table).
 */
public final class DeviceRegistry {

    public record Device(String deviceId, String employeeId, String label, String enrolledBy,
                         Instant enrolledAt, String publicKeyB64) {
    }

    /** Thrown for a non-HR caller: maps to HTTP 403 in the REST version. */
    public static final class ForbiddenException extends RuntimeException {
        public ForbiddenException(String msg) {
            super(msg);
        }
    }

    private final Map<String, Device> activeByEmployee = new ConcurrentHashMap<>();
    private final Path file;
    private final Function<String, Optional<Employee>> employees;

    public DeviceRegistry(Path file, Function<String, Optional<Employee>> employees) {
        this.file = file;
        this.employees = employees;
        load();
    }

    public synchronized Device enroll(String hrId, String employeeId, String label, String publicKeyB64)
            throws GeneralSecurityException {
        requireHr(hrId);
        Employee e = employees.apply(employeeId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown employee " + employeeId));
        if (activeByEmployee.containsKey(e.id())) {
            throw new IllegalStateException(e.id() + " already has an active device: revoke it first");
        }
        CryptoUtil.decodePublic(publicKeyB64);                    // reject malformed keys now
        Device d = new Device(UUID.randomUUID().toString(), e.id(), label, hrId, Instant.now(), publicKeyB64);
        activeByEmployee.put(e.id(), d);
        save();
        return d;
    }

    public synchronized Device revoke(String hrId, String employeeId) {
        requireHr(hrId);
        Device d = activeByEmployee.remove(employeeId.toUpperCase());
        if (d == null) {
            throw new IllegalStateException("No active device for " + employeeId);
        }
        save();
        return d;
    }

    public Optional<PublicKey> activeKey(String employeeId) {
        Device d = activeByEmployee.get(employeeId.toUpperCase());
        if (d == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(CryptoUtil.decodePublic(d.publicKeyB64()));
        } catch (GeneralSecurityException e) {
            return Optional.empty();
        }
    }

    private void requireHr(String hrId) {
        Optional<Employee> hr = employees.apply(hrId);
        if (hr.isEmpty() || hr.get().role() != Role.HR || !hr.get().active()) {
            throw new ForbiddenException("403 Forbidden: only HR can enrol or revoke trusted devices");
        }
    }

    private void load() {
        if (file == null || Files.notExists(file)) {
            return;
        }
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(r);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        for (String emp : p.stringPropertyNames()) {
            String[] v = p.getProperty(emp).split(";", 5);
            activeByEmployee.put(emp, new Device(v[0], emp, v[1], v[2], Instant.parse(v[3]), v[4]));
        }
    }

    private void save() {
        if (file == null) {
            return;
        }
        Properties p = new Properties();
        activeByEmployee.forEach((emp, d) -> p.setProperty(emp, String.join(";", d.deviceId(),
                d.label().replace(';', ','), d.enrolledBy(), d.enrolledAt().toString(), d.publicKeyB64())));
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                p.store(w, "Active trusted devices (one per employee) - managed by HR only");
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
