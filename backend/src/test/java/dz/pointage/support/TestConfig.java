package dz.pointage.support;

import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration
public class TestConfig {
    /** Monday 7 December 2026, 07:00: the go-live day of the test database. */
    public static final LocalDateTime START = LocalDateTime.of(2026, 12, 7, 7, 0);

    @Bean
    @Primary
    public MutableClock testClock() {
        return new MutableClock(START, ZoneId.of("Africa/Algiers"));
    }

    /** Every test run starts from an empty test database (never the real one: see application-test.yml). */
    @Bean
    public FlywayMigrationStrategy cleanMigrate() {
        return flyway -> {
            flyway.clean();
            flyway.migrate();
        };
    }
}
