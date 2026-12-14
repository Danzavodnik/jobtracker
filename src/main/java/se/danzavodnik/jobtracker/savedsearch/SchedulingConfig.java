package se.danzavodnik.jobtracker.savedsearch;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Slår på schemalagda jobb (@Scheduled). Kan stängas av med jobtracker.watch.enabled=false,
 * t.ex. om flera instanser av appen körs och bara en ska köra bevakningen.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "jobtracker.watch", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
