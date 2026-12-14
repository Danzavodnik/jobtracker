package se.danzavodnik.jobtracker.skill;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class SkillService {

    private final UserSkillRepository repository;

    public SkillService(UserSkillRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<String> getSkills(Long userId) {
        return repository.findByUserIdOrderByNameAsc(userId).stream()
                .map(UserSkill::getName)
                .toList();
    }

    /**
     * Ersätter hela listan. Enklare för klienten än att lägga till och ta bort en i taget.
     * Dubbletter ("Java" och "java") tas bort, och tomma rader ignoreras.
     */
    @Transactional
    public List<String> replaceSkills(Long userId, List<String> skills) {
        List<String> cleaned = clean(skills);

        repository.deleteAllForUser(userId);
        repository.saveAll(cleaned.stream().map(name -> new UserSkill(userId, name)).toList());

        return cleaned.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    static List<String> clean(List<String> skills) {
        Set<String> seen = new HashSet<>();
        List<String> result = new ArrayList<>();
        for (String skill : skills) {
            if (skill == null) {
                continue;
            }
            String trimmed = skill.trim().replaceAll("\\s+", " ");
            if (!trimmed.isEmpty() && seen.add(trimmed.toLowerCase(Locale.ROOT))) {
                result.add(trimmed);
            }
        }
        return result;
    }
}
