package se.danzavodnik.jobtracker.common;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import se.danzavodnik.jobtracker.jobapplication.JobApplicationNotFoundException;
import se.danzavodnik.jobtracker.platsbanken.AdAlreadyImportedException;
import se.danzavodnik.jobtracker.platsbanken.PlatsbankenAdNotFoundException;
import se.danzavodnik.jobtracker.platsbanken.PlatsbankenUnavailableException;
import se.danzavodnik.jobtracker.savedsearch.SavedSearchNotFoundException;

import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler({
            JobApplicationNotFoundException.class,
            PlatsbankenAdNotFoundException.class,
            SavedSearchNotFoundException.class})
    public ProblemDetail handleNotFound(RuntimeException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(AdAlreadyImportedException.class)
    public ProblemDetail handleAlreadyImported(AdAlreadyImportedException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    /** Om två importer av samma annons sker samtidigt stoppar databasens unika index den ena. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "The request conflicts with existing data");
    }

    @ExceptionHandler(PlatsbankenUnavailableException.class)
    public ProblemDetail handlePlatsbankenUnavailable(PlatsbankenUnavailableException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                "Platsbanken is not responding right now, please try again later");
    }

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
}
