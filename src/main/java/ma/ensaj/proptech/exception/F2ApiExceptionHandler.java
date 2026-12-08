package ma.ensaj.proptech.exception;

import jakarta.validation.ConstraintViolationException;
import ma.ensaj.proptech.controller.api.*;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.dao.*;

/** Scoped to the migrated controllers; the identity API is not changed. */
@RestControllerAdvice(assignableTypes = {AnnonceApiController.class, CreneauAgentApiController.class, VisiteApiController.class, CandidatureApiController.class})
public class F2ApiExceptionHandler extends ResponseEntityExceptionHandler {
    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail introuvable(ResourceNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail interdit() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Accès refusé.");
    }
    @ExceptionHandler({IllegalArgumentException.class, ConstraintViolationException.class})
    public ProblemDetail invalide() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Données ou pagination invalides.");
    }
    @ExceptionHandler(ConflitMetierException.class)
    public ProblemDetail conflitMetier(ConflitMetierException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }
    @ExceptionHandler({DataIntegrityViolationException.class,
            PessimisticLockingFailureException.class})
    public ProblemDetail conflit() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "L'opération est incompatible avec l'état courant.");
    }
}
