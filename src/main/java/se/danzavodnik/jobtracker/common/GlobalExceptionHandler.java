package se.danzavodnik.jobtracker.common;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import se.danzavodnik.jobtracker.account.AccountNotFoundException;
import se.danzavodnik.jobtracker.account.PasswordConfirmationFailedException;
import se.danzavodnik.jobtracker.auth.EmailAlreadyRegisteredException;
import se.danzavodnik.jobtracker.auth.InvalidCredentialsException;
import se.danzavodnik.jobtracker.auth.InvalidRefreshTokenException;
import se.danzavodnik.jobtracker.auth.RegistrationDisabledException;
import se.danzavodnik.jobtracker.auth.TooManyLoginAttemptsException;
import se.danzavodnik.jobtracker.jobapplication.ApplicationNotAppliedException;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationNotFoundException;
import se.danzavodnik.jobtracker.platsbanken.AdAlreadyImportedException;
import se.danzavodnik.jobtracker.platsbanken.PlatsbankenAdNotFoundException;
import se.danzavodnik.jobtracker.platsbanken.PlatsbankenUnavailableException;
import se.danzavodnik.jobtracker.platsbanken.search.InvalidSearchCriteriaException;
import se.danzavodnik.jobtracker.report.InvalidActivityReportException;
import se.danzavodnik.jobtracker.taxonomy.TaxonomyUnavailableException;
import se.danzavodnik.jobtracker.savedsearch.SavedSearchLimitReachedException;
import se.danzavodnik.jobtracker.savedsearch.SavedSearchNotFoundException;

import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    // ---------- 400 ----------

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException e) {
        Map<String, String> errors = new HashMap<>();
        e.getBindingResult().getFieldErrors()
                .forEach(err -> errors.put(err.getField(), err.getDefaultMessage()));

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST, "Validation failed");
        problem.setProperty("errors", errors);
        return problem;
    }

    @ExceptionHandler({InvalidSearchCriteriaException.class, InvalidActivityReportException.class})
    public ProblemDetail handleBadRequest(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    // ---------- 401 ----------

    @ExceptionHandler({InvalidCredentialsException.class, InvalidRefreshTokenException.class})
    public ProblemDetail handleUnauthorized(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, e.getMessage());
    }

    // ---------- 403 ----------

    @ExceptionHandler({RegistrationDisabledException.class, PasswordConfirmationFailedException.class})
    public ProblemDetail handleForbidden(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, e.getMessage());
    }

    // ---------- 404 ----------
    // Notera: en ansökan som tillhör NÅGON ANNAN ger också 404, inte 403.
    // Annars skulle API:et avslöja att resursen finns.

    @ExceptionHandler({
            JobApplicationNotFoundException.class,
            PlatsbankenAdNotFoundException.class,
            SavedSearchNotFoundException.class,
            AccountNotFoundException.class})
    public ProblemDetail handleNotFound(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    // ---------- 409 ----------

    @ExceptionHandler({
            AdAlreadyImportedException.class,
            ApplicationNotAppliedException.class,
            EmailAlreadyRegisteredException.class,
            SavedSearchLimitReachedException.class})
    public ProblemDetail handleConflict(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    /** Om två anrop krockar samtidigt stoppar databasens unika index det ena. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "The request conflicts with existing data");
    }

    // ---------- 429 ----------

    @ExceptionHandler(TooManyLoginAttemptsException.class)
    public ResponseEntity<ProblemDetail> handleTooManyAttempts(TooManyLoginAttemptsException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, e.getMessage());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(e.getRetryAfter().toSeconds()))
                .body(problem);
    }

    // ---------- 502 ----------

    @ExceptionHandler(TaxonomyUnavailableException.class)
    public ProblemDetail handleTaxonomyUnavailable(TaxonomyUnavailableException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "The list of locations could not be loaded right now, please try again later");
    }

    @ExceptionHandler(PlatsbankenUnavailableException.class)
    public ProblemDetail handlePlatsbankenUnavailable(PlatsbankenUnavailableException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "Platsbanken is not responding right now, please try again later");
    }
}
