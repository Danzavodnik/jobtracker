package se.danzavodnik.jobtracker.savedsearch;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Slår på ALLA schemalagda jobb i appen: bevakningen (SavedSearchScheduler) och gallringen (RetentionJob).
 * Kan stängas av med jobtracker.watch.enabled=false, t.ex. om flera instanser av appen körs
 * och bara en ska köra jobben.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "jobtracker.watch", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
}
