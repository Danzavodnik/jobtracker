package se.danzavodnik.jobtracker.common;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Appens klocka som en bean. I tester kan den bytas mot en fast klocka,
 * så att tider blir förutsägbara.
 */
@Configuration
public class TimeConfig {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
