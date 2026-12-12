package dz.pointage.security;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * FR-01: issues the rotating QR tokens. Each token is bound to one PC, lives at most {@code ttlSeconds}
 * and can be consumed exactly once, so a screenshot of the QR sent to an absent colleague is useless
 * after a few seconds and a replay is always refused.
 */
public final class NonceService {

    /** Payload encoded in the QR code: PTG1|pcId|nonce|expiresEpochMillis. */
    public record QrToken(String pcId, String nonce, long expiresAtMillis) {
        public String payload() {
            return "PTG1|" + pcId + "|" + nonce + "|" + expiresAtMillis;
        }

        public static QrToken parse(String payload) {
            String[] p = payload.trim().split("\\|");
            if (p.length != 4 || !"PTG1".equals(p[0])) {
                throw new IllegalArgumentException("Not a pointage QR payload");
            }
            return new QrToken(p[1], p[2], Long.parseLong(p[3]));
        }
    }

    public enum Result { OK, UNKNOWN_OR_REUSED, WRONG_PC, EXPIRED }

    private final SecureRandom random = new SecureRandom();
    private final Map<String, QrToken> live = new ConcurrentHashMap<>();
    private final Map<String, Instant> lastSeen = new ConcurrentHashMap<>();
    private final Clock clock;
    private final long ttlMillis;

    public NonceService(Clock clock, int ttlSeconds) {
        this.clock = clock;
        this.ttlMillis = ttlSeconds * 1000L;
    }

    public QrToken issue(String pcId) {
        purgeExpired();
        byte[] bytes = new byte[32];                       // 256-bit nonce
        random.nextBytes(bytes);
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        QrToken t = new QrToken(pcId, nonce, clock.millis() + ttlMillis);
        live.put(nonce, t);
        lastSeen.put(pcId, clock.instant());               // nonce requests double as PC heartbeats (NFR-05)
        return t;
    }

    /** Atomically removes the token: whatever the result, the same nonce can never succeed twice. */
    public Result consume(String pcId, String nonce) {
        QrToken t = live.remove(nonce);
        if (t == null) {
            return Result.UNKNOWN_OR_REUSED;
        }
        if (!t.pcId().equals(pcId)) {
            return Result.WRONG_PC;
        }
        if (clock.millis() > t.expiresAtMillis()) {
            return Result.EXPIRED;
        }
        return Result.OK;
    }

    public Map<String, Instant> heartbeats() {
        return Map.copyOf(lastSeen);
    }

    private void purgeExpired() {
        long now = clock.millis();
        live.values().removeIf(t -> now > t.expiresAtMillis() + 60_000);
    }
}
