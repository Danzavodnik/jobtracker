package se.danzavodnik.jobtracker.skill;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import se.danzavodnik.jobtracker.auth.CurrentUser;
import se.danzavodnik.jobtracker.skill.dto.SkillsResponse;
import se.danzavodnik.jobtracker.skill.dto.UpdateSkillsRequest;

@RestController
@RequestMapping("/api/me/skills")
public class SkillController {

    private final SkillService skillService;

    public SkillController(SkillService skillService) {
        this.skillService = skillService;
    }

    @GetMapping
    public SkillsResponse get(@AuthenticationPrincipal Jwt jwt) {
        return new SkillsResponse(skillService.getSkills(CurrentUser.id(jwt)));
    }

    @PutMapping
    public SkillsResponse replace(@AuthenticationPrincipal Jwt jwt,
                                  @Valid @RequestBody UpdateSkillsRequest request) {
        return new SkillsResponse(skillService.replaceSkills(CurrentUser.id(jwt), request.skills()));
    }
}
