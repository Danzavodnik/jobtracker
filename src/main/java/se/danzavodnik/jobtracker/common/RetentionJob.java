package se.danzavodnik.jobtracker.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import se.danzavodnik.jobtracker.auth.RefreshTokenRepository;
import se.danzavodnik.jobtracker.savedsearch.SavedSearchHitRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Gallring: tar bort data som inte längre behövs (GDPR: lagringsminimering).
 */
@Component
public class RetentionJob {

    private static final Logger log = LoggerFactory.getLogger(RetentionJob.class);

    private final SavedSearchHitRepository hitRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final Clock clock;
    private final Duration hitRetention;

    public RetentionJob(SavedSearchHitRepository hitRepository,
                        RefreshTokenRepository refreshTokenRepository,
                        Clock clock,
                        @Value("${jobtracker.retention.hit-days:90}") int hitRetentionDays) {
        this.hitRepository = hitRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.clock = clock;
        this.hitRetention = Duration.ofDays(hitRetentionDays);
    }

    @Scheduled(cron = "${jobtracker.retention.cron}", zone = "Europe/Stockholm")
    public void purgeOldData() {
        Instant now = Instant.now(clock);
        int hits = hitRepository.deleteFoundBefore(now.minus(hitRetention));
        int tokens = refreshTokenRepository.deleteExpired(now);
        log.info("Retention: removed {} old saved search hits and {} expired refresh tokens", hits, tokens);
    }
}
