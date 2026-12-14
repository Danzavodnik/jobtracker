package se.danzavodnik.jobtracker.demo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import se.danzavodnik.jobtracker.jobapplication.ApplicationSource;
import se.danzavodnik.jobtracker.jobapplication.ApplicationStatus;
import se.danzavodnik.jobtracker.jobapplication.JobApplication;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationRepository;
import se.danzavodnik.jobtracker.savedsearch.SavedSearch;
import se.danzavodnik.jobtracker.savedsearch.SavedSearchRepository;
import se.danzavodnik.jobtracker.skill.SkillService;
import se.danzavodnik.jobtracker.user.AppUser;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * Skapar ett demokonto med påhittad data, så att den publika versionen går att prova
 * utan att någon behöver registrera sig. Kontot återställs vid start och varje natt,
 * så att det alltid ser likadant ut oavsett vad tidigare besökare har gjort.
 *
 * Alla företag och annonser är påhittade.
 */
@Component
@ConditionalOnProperty(prefix = "jobtracker.demo", name = "enabled", havingValue = "true")
public class DemoDataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final AppUserRepository userRepository;
    private final JobApplicationRepository applicationRepository;
    private final SavedSearchRepository savedSearchRepository;
    private final SkillService skillService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final String demoEmail;
    private final String demoPassword;

    public DemoDataInitializer(AppUserRepository userRepository,
                               JobApplicationRepository applicationRepository,
                               SavedSearchRepository savedSearchRepository,
                               SkillService skillService,
                               PasswordEncoder passwordEncoder,
                               Clock clock,
                               @Value("${jobtracker.demo.email}") String demoEmail,
                               @Value("${jobtracker.demo.password}") String demoPassword) {
        this.userRepository = userRepository;
        this.applicationRepository = applicationRepository;
        this.savedSearchRepository = savedSearchRepository;
        this.skillService = skillService;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
        this.demoEmail = demoEmail;
        this.demoPassword = demoPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        resetDemoAccount();
    }

    @Scheduled(cron = "${jobtracker.demo.reset-cron}", zone = "Europe/Stockholm")
    public void scheduledReset() {
        resetDemoAccount();
    }

    /** Tar bort demokontot (och via ON DELETE CASCADE all dess data) och skapar det på nytt. */
    public AppUser resetDemoAccount() {
        userRepository.findByEmail(demoEmail).ifPresent(userRepository::delete);

        AppUser demo = userRepository.save(new AppUser(demoEmail, passwordEncoder.encode(demoPassword)));
        Long id = demo.getId();
        LocalDate today = LocalDate.now(clock);

        skillService.replaceSkills(id, List.of("Java", "Spring Boot", "SQL", "Docker", "Git"));

        applicationRepository.saveAll(List.of(
                application(id, "Junior Java Developer", "Exempelbolaget AB", "Stockholm",
                        ApplicationStatus.INTERVIEW, today.plusDays(10), today.minusDays(12), "Second interview booked."),
                application(id, "Backend Developer Trainee", "Testföretaget Norr AB", "Umeå",
                        ApplicationStatus.APPLIED, today.plusDays(21), today.minusDays(3), "Sent CV and cover letter."),
                application(id, "Systemutvecklare", "Fiktiva Data AB", "Göteborg",
                        ApplicationStatus.INTERESTED, today.plusDays(30), null, null),
                application(id, "Lagermedarbetare", "Demo Logistik AB", "Malmö",
                        ApplicationStatus.REJECTED, null, today.minusDays(20), "Position filled internally.")
        ));

        savedSearchRepository.save(new SavedSearch(id, "Java i Stockholm", "java stockholm"));

        log.info("Demo account {} has been reset", demoEmail);
        return demo;
    }

    private static JobApplication application(Long ownerId, String title, String company, String location,
                                              ApplicationStatus status, LocalDate deadline, LocalDate appliedAt,
                                              String notes) {
        JobApplication application = new JobApplication(ownerId, title, company, ApplicationSource.MANUAL);
        application.setLocation(location);
        application.setStatus(status);
        application.setAppliedAt(appliedAt);
        application.setDeadline(deadline);
        application.setNotes(notes);
        return application;
    }
}
