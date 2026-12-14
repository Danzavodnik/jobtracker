package se.danzavodnik.jobtracker.skill;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface UserSkillRepository extends JpaRepository<UserSkill, Long> {

    List<UserSkill> findByUserIdOrderByNameAsc(Long userId);

    /**
     * Körs direkt mot databasen. Det är viktigt: Hibernate kör annars INSERT före DELETE när den
     * sparar ändringar, och då skulle det unika indexet krocka när samma färdighet sparas om.
     */
    @Modifying
    @Query("DELETE FROM UserSkill s WHERE s.userId = :userId")
    int deleteAllForUser(@Param("userId") Long userId);
}
