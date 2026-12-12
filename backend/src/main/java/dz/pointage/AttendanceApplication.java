package dz.pointage;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Employee Attendance Management System (Système de Gestion de Pointage des Employés).
 * Tier 2 of the three-tier architecture: REST API, business rules, Observer notifications,
 * TCP socket server (port 5000), Excel import and reporting.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class AttendanceApplication {
    public static void main(String[] args) {
        SpringApplication.run(AttendanceApplication.class, args);
    }
}
