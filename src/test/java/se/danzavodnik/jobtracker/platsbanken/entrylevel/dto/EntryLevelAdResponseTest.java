package se.danzavodnik.jobtracker.platsbanken.entrylevel.dto;

import org.junit.jupiter.api.Test;
import se.danzavodnik.jobtracker.platsbanken.api.PlatsbankenAd;

import static org.assertj.core.api.Assertions.assertThat;

class EntryLevelAdResponseTest {

    private PlatsbankenAd ad(String workingHours, Integer min, Integer max) {
        return new PlatsbankenAd("1", "Jobb", null, null, null, null, null, false,
                null, null, null, null, null,
                workingHours == null ? null : new PlatsbankenAd.Concept(workingHours),
                new PlatsbankenAd.ScopeOfWork(min, max), null, null, null);
    }

    @Test
    void describesScopeInAReadableWay() {
        assertThat(EntryLevelAdResponse.describeScope(ad(null, 100, 100))).isEqualTo("100%");
        assertThat(EntryLevelAdResponse.describeScope(ad(null, 80, 100))).isEqualTo("80–100%");
        assertThat(EntryLevelAdResponse.describeScope(ad(null, 75, null))).isEqualTo("minst 75%");
        assertThat(EntryLevelAdResponse.describeScope(ad("Heltid", null, null))).isEqualTo("Heltid");
        assertThat(EntryLevelAdResponse.describeScope(ad(null, null, null))).isNull();
    }
}
