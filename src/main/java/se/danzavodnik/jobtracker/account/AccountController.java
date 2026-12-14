package se.danzavodnik.jobtracker.account;

import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import se.danzavodnik.jobtracker.account.dto.AccountExport;
import se.danzavodnik.jobtracker.account.dto.DeleteAccountRequest;
import se.danzavodnik.jobtracker.auth.CurrentUser;
import se.danzavodnik.jobtracker.auth.dto.UserResponse;

@RestController
@RequestMapping("/api/me")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    public UserResponse me(@AuthenticationPrincipal Jwt jwt) {
        return UserResponse.from(accountService.findUser(CurrentUser.id(jwt)));
    }

    @GetMapping("/export")
    public ResponseEntity<AccountExport> export(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"jobtracker-export.json\"")
                .body(accountService.export(CurrentUser.id(jwt)));
    }

    @DeleteMapping
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt,
                                       @Valid @RequestBody DeleteAccountRequest request) {
        accountService.deleteAccount(CurrentUser.id(jwt), request.password());
        return ResponseEntity.noContent().build();
    }
}
