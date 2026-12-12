package dz.pointage.support;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** A clock the tests can move: attendance rules depend on the server time. */
public class MutableClock extends Clock {
    private final ZoneId zone;
    private volatile Instant now;

    public MutableClock(LocalDateTime start, ZoneId zone) {
        this.zone = zone;
        set(start);
    }

    public void set(LocalDateTime localTime) {
        this.now = localTime.atZone(zone).toInstant();
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId z) {
        return Clock.fixed(now, z);
    }

    @Override
    public Instant instant() {
        return now;
    }
}
