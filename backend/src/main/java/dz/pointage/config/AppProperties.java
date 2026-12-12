package dz.pointage.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** All application settings under the "app" prefix (see application.yml and .env.example). */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @DefaultValue("Africa/Algiers") String zone,
        String dataKey,
        @DefaultValue Dataset dataset,
        @DefaultValue Demo demo,
        @DefaultValue Socket socket,
        @DefaultValue Security security) {

    /** Workbook imported automatically at first start when the database is empty. */
    public record Dataset(String initialFile) {}

    /** Classroom demo accounts, one per employee (never enable in production). */
    public record Demo(@DefaultValue("false") boolean createAccounts,
                       String initialPassword,
                       @DefaultValue("false") boolean forcePasswordChange) {}

    /** TCP socket server of TP6/TP7. */
    public record Socket(@DefaultValue("true") boolean enabled,
                         @DefaultValue("5000") int port,
                         @DefaultValue("0.0.0.0") String bindAddress) {}

    public record Security(@DefaultValue("5") int maxFailedLogins,
                           @DefaultValue("15") int lockMinutes,
                           @DefaultValue("10") int bcryptStrength,
                           String rememberMeKey,
                           @DefaultValue("false") boolean secureCookies,
                           String adminInitialPassword) {}
}
