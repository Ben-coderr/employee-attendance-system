package dz.pointage.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * The server clock is the only time source for attendance (the client's clock is never trusted).
 * Tests replace this bean with a controllable clock.
 */
@Configuration
public class ClockConfig {
    @Bean
    public Clock clock(AppProperties props) {
        return Clock.system(ZoneId.of(props.zone()));
    }
}
