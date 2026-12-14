package se.danzavodnik.jobtracker.taxonomy;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Inställningar för Arbetsförmedlingens taxonomi-API (allt som börjar med "taxonomy.").
 *
 * @param cacheTtl hur länge listorna sparas i minnet innan de hämtas på nytt
 */
@ConfigurationProperties(prefix = "taxonomy")
public record TaxonomyProperties(
        String baseUrl,
        Duration connectTimeout,
        Duration readTimeout,
        Duration cacheTtl
) {}
