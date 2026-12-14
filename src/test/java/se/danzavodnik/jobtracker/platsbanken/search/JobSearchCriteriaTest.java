package se.danzavodnik.jobtracker.platsbanken.search;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JobSearchCriteriaTest {

    @Test
    void sortDefaultsToRelevance_whenThereIsSearchText() {
        assertThat(JobSearchCriteria.ofQuery("lager").sort()).isEqualTo(SortOrder.RELEVANCE);
    }

    @Test
    void sortDefaultsToNewest_withoutSearchText() {
        assertThat(JobSearchCriteria.ofQuery(null).sort()).isEqualTo(SortOrder.NEWEST);
        assertThat(JobSearchCriteria.ofQuery("   ").sort()).isEqualTo(SortOrder.NEWEST);
    }

    @Test
    void blankQueryBecomesNull_andTextIsTrimmed() {
        assertThat(JobSearchCriteria.ofQuery("  ").query()).isNull();
        assertThat(JobSearchCriteria.ofQuery("  lager  ").query()).isEqualTo("lager");
    }

    @Test
    void listsAreCleaned_nullBlankAndDuplicatesRemoved() {
        JobSearchCriteria criteria = new JobSearchCriteria(null, Arrays.asList("A_1", null, " ", "A_1", " B_2 "),
                null, false, false, null, null, false, false, null, null);

        assertThat(criteria.municipalities()).containsExactly("A_1", "B_2");
        assertThat(criteria.regions()).isEmpty();
    }

    @Test
    void rejectsIdsWithCharactersOutsideTheAllowedSet() {
        assertThatThrownBy(() -> new JobSearchCriteria(null, List.of("abc&region=x"), null,
                false, false, null, null, false, false, null, null))
                .isInstanceOf(InvalidSearchCriteriaException.class);
    }

    @Test
    void rejectsTooManyIds() {
        List<String> tooMany = java.util.stream.IntStream.range(0, 51).mapToObj(i -> "id_" + i).toList();

        assertThatThrownBy(() -> new JobSearchCriteria(null, tooMany, null,
                false, false, null, null, false, false, null, null))
                .isInstanceOf(InvalidSearchCriteriaException.class);
    }

    @Test
    void rejectsPublishedWithinDaysOutOfRange() {
        assertThatThrownBy(() -> new JobSearchCriteria(null, null, null,
                false, false, null, null, false, false, 0, null))
                .isInstanceOf(InvalidSearchCriteriaException.class);
        assertThatThrownBy(() -> new JobSearchCriteria(null, null, null,
                false, false, null, null, false, false, 61, null))
                .isInstanceOf(InvalidSearchCriteriaException.class);
    }

    @Test
    void hasAnyCondition_isFalseOnlyWhenNothingIsSet() {
        assertThat(JobSearchCriteria.ofQuery(null).hasAnyCondition()).isFalse();
        assertThat(JobSearchCriteria.ofQuery(null).withSort(SortOrder.DEADLINE).hasAnyCondition()).isFalse();
        assertThat(new JobSearchCriteria(null, null, List.of("Uppsala_id"), false, false,
                null, null, false, false, null, null).hasAnyCondition()).isTrue();
        assertThat(new JobSearchCriteria(null, null, null, true, false,
                null, null, false, false, null, null).hasAnyCondition()).isTrue();
    }
}
