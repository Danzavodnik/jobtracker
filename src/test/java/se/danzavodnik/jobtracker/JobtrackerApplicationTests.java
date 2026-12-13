package se.danzavodnik.jobtracker;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class JobtrackerApplicationTests {

    @Test
    void contextLoads() {
        // startar hela appen mot en riktig PostgreSQL – inklusive Flyway och schema-validering
    }
}
