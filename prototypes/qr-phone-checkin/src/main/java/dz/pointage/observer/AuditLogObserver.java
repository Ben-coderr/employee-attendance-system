package dz.pointage.observer;

import dz.pointage.model.AttendanceEvent;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

/**
 * Concrete observer that appends every event to a hash-chained audit file (NFR-04).
 * Line format: {@code <sha256(prevHash + payload)>\t<prevHash>\t<utc>\t<payload>}.
 * Editing or deleting any line breaks every following hash, which {@link #verify(Path)} detects.
 * (In production the same chain is kept in the append-only audit_logs table.)
 */
public class AuditLogObserver implements AttendanceObserver {

    private static final String GENESIS = "0".repeat(64);
    private final Path file;
    private String lastHash;

    public AuditLogObserver(Path file) {
        this.file = file;
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            List<String> lines = Files.exists(file) ? Files.readAllLines(file, StandardCharsets.UTF_8) : List.of();
            lastHash = lines.isEmpty() ? GENESIS : lines.get(lines.size() - 1).split("\t", 2)[0];
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public synchronized void update(AttendanceEvent event) {
        String payload = Instant.now() + "\t" + event.toWire();
        String hash = sha256(lastHash + payload);
        try {
            Files.writeString(file, hash + "\t" + lastHash + "\t" + payload + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        lastHash = hash;
    }

    /** @return -1 if the whole chain is intact, otherwise the 1-based number of the first tampered line. */
    public static int verify(Path file) throws IOException {
        String prev = GENESIS;
        List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        for (int i = 0; i < lines.size(); i++) {
            String[] p = lines.get(i).split("\t", 3);
            if (p.length < 3 || !p[1].equals(prev) || !p[0].equals(sha256(prev + p[2]))) {
                return i + 1;
            }
            prev = p[0];
        }
        return -1;
    }

    static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
