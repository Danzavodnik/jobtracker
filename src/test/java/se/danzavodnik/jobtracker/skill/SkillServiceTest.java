package se.danzavodnik.jobtracker.skill;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SkillServiceTest {

    @Test
    void clean_trimsAndRemovesBlanksAndCaseInsensitiveDuplicates() {
        List<String> cleaned = SkillService.clean(Arrays.asList("  Java ", "java", "", "   ", null, "Spring   Boot", "SQL"));

        assertThat(cleaned).containsExactly("Java", "Spring Boot", "SQL");
    }
}
