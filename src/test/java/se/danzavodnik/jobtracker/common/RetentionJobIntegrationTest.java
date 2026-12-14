package se.danzavodnik.jobtracker.common;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import se.danzavodnik.jobtracker.TestAuth;
import se.danzavodnik.jobtracker.TestcontainersConfiguration;
import se.danzavodnik.jobtracker.auth.RefreshToken;
import se.danzavodnik.jobtracker.auth.RefreshTokenRepository;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;
import se.danzavodnik.jobtracker.savedsearch.SavedSearch;
import se.danzavodnik.jobtracker.savedsearch.SavedSearchHit;
import se.danzavodnik.jobtracker.savedsearch.SavedSearchHitRepository;
import se.danzavodnik.jobtracker.savedsearch.SavedSearchRepository;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

// @AutoConfigureMockMvc används inte här, men gör att testet delar Spring-kontext (och databascontainer)
// med de andra integrationstesterna. Det gör testsviten snabbare.
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RetentionJobIntegrationTest {

    @Autowired
    private RetentionJob retentionJob;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private SavedSearchRepository savedSearchRepository;

    @Autowired
    private SavedSearchHitRepository hitRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long userId;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        userId = TestAuth.createUser(userRepository, "anna@example.com").getId();
    }

    private PlatsbankenAd ad(String id) {
        return new PlatsbankenAd(id, "Annons " + id, null, null, null, null, null, false);
    }

    @Test
    void removesHitsOlderThan90Days_andKeepsNewerOnes() {
        SavedSearch search = savedSearchRepository.save(new SavedSearch(userId, "Java", "java"));
        hitRepository.save(SavedSearchHit.from(search, ad("old")));
        hitRepository.save(SavedSearchHit.from(search, ad("new")));

        // Flytta bakåt i tiden direkt i databasen – found_at går inte att ändra via Java-koden
        jdbcTemplate.update("UPDATE saved_search_hit SET found_at = now() - interval '100 days' WHERE ad_id = 'old'");

        retentionJob.purgeOldData();

        assertThat(hitRepository.findAdIdsBySavedSearchId(search.getId())).containsExactly("new");
    }

    @Test
    void removesExpiredRefreshTokens_andKeepsValidOnes() {
        Instant now = Instant.now();
        refreshTokenRepository.save(new RefreshToken(userId, "a".repeat(64), now.minus(Duration.ofDays(20)), now.minus(Duration.ofDays(6))));
        refreshTokenRepository.save(new RefreshToken(userId, "b".repeat(64), now, now.plus(Duration.ofDays(14))));

        retentionJob.purgeOldData();

        assertThat(refreshTokenRepository.findByUserId(userId))
                .extracting(RefreshToken::getTokenHash)
                .containsExactly("b".repeat(64));
    }
}
