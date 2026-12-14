package se.danzavodnik.jobtracker.platsbanken;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Inställningar som läses från application.properties (allt som börjar med "platsbanken.").
 */
@ConfigurationProperties(prefix = "platsbanken")
public record PlatsbankenProperties(
        String baseUrl,
        Duration connectTimeout,
        Duration readTimeout
) {}
