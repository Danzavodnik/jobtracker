package se.danzavodnik.jobtracker.account;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import se.danzavodnik.jobtracker.account.dto.AccountExport;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationRepository;
import se.danzavodnik.jobtracker.jobapplication.dto.JobApplicationResponse;
import se.danzavodnik.jobtracker.savedsearch.SavedSearchHitRepository;
import se.danzavodnik.jobtracker.savedsearch.SavedSearchRepository;
import se.danzavodnik.jobtracker.savedsearch.dto.SavedSearchHitResponse;
import se.danzavodnik.jobtracker.skill.SkillService;
import se.danzavodnik.jobtracker.user.AppUser;
import se.danzavodnik.jobtracker.user.AppUserRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class AccountService {

    private final AppUserRepository userRepository;
    private final JobApplicationRepository applicationRepository;
    private final SavedSearchRepository savedSearchRepository;
    private final SavedSearchHitRepository hitRepository;
    private final SkillService skillService;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public AccountService(AppUserRepository userRepository,
                          JobApplicationRepository applicationRepository,
                          SavedSearchRepository savedSearchRepository,
                          SavedSearchHitRepository hitRepository,
                          SkillService skillService,
                          PasswordEncoder passwordEncoder,
                          Clock clock) {
        this.userRepository = userRepository;
        this.applicationRepository = applicationRepository;
        this.savedSearchRepository = savedSearchRepository;
        this.hitRepository = hitRepository;
        this.skillService = skillService;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AppUser findUser(Long userId) {
        return userRepository.findById(userId).orElseThrow(AccountNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public AccountExport export(Long userId) {
        AppUser user = findUser(userId);

        List<JobApplicationResponse> applications = applicationRepository
                .findByOwnerIdOrderByCreatedAtDesc(userId).stream()
                .map(JobApplicationResponse::from)
                .toList();

        // En fråga per sparad sökning. Okej här: exporten är sällsynt och antalet sökningar har ett tak.
        List<AccountExport.SavedSearchExport> savedSearches = savedSearchRepository
                .findByOwnerIdOrderByCreatedAtDesc(userId).stream()
                .map(search -> new AccountExport.SavedSearchExport(
                        search.getName(),
                        search.getQuery(),
                        search.getCreatedAt(),
                        search.getLastRunAt(),
                        hitRepository.findBySavedSearchIdOrderByFoundAtDesc(search.getId()).stream()
                                .map(SavedSearchHitResponse::from)
                                .toList()))
                .toList();

        return new AccountExport(
                Instant.now(clock),
                new AccountExport.Account(user.getEmail(), user.getCreatedAt()),
                skillService.getSkills(userId),
                applications,
                savedSearches);
    }

    /**
     * Raderar kontot. Databasens ON DELETE CASCADE tar bort ansökningar, sparade sökningar,
     * deras träffar, färdigheter och alla refresh tokens i samma operation.
     */
    public void deleteAccount(Long userId, String password) {
        AppUser user = findUser(userId);
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new PasswordConfirmationFailedException();
        }
        userRepository.deleteById(userId);
    }
}
