package ma.ensaj.proptech.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import ma.ensaj.proptech.controller.api.BienApiController;
import ma.ensaj.proptech.controller.api.AffectationAgentBienApiController;
import ma.ensaj.proptech.controller.api.EquipementApiController;
import ma.ensaj.proptech.controller.api.DisponibiliteApiController;
import ma.ensaj.proptech.controller.api.DocumentApiController;

@RestControllerAdvice(assignableTypes = {
        BienApiController.class,
        AffectationAgentBienApiController.class,
        EquipementApiController.class,
        DisponibiliteApiController.class,
        DocumentApiController.class
    })
public class BienApiExceptionHandler {

    @ExceptionHandler(ArchivageBienException.class)
    public ProblemDetail handleArchivage(ArchivageBienException ex) {
        HttpStatus status = ex.isIndisponible() ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.CONFLICT;
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, ex.getMessage());
        problem.setTitle(ex.isIndisponible() ? "Contrôles d'archivage indisponibles" : "Archivage refusé");
        problem.setProperty("motifs", ex.getMotifs());
        return problem;
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ProblemDetail handleMissingFile(MissingServletRequestPartException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "Le fichier à envoyer est obligatoire");
        problem.setTitle("Fichier manquant");
        return problem;
    }

    @ExceptionHandler(InvalidFileException.class)
    public ProblemDetail handleInvalidFile(InvalidFileException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, ex.getMessage());
        problem.setTitle("Fichier invalide");
        return problem;
    }

    @ExceptionHandler(FileStorageException.class)
    public ProblemDetail handleStorageError(FileStorageException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.INTERNAL_SERVER_ERROR, "Une erreur est survenue lors du traitement du fichier");
        problem.setTitle("Erreur de stockage");
        return problem;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.FORBIDDEN, "Vous ne disposez pas des autorisations nécessaires");
        problem.setTitle("Accès interdit");
        return problem;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(ConstraintViolationException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST, "Un ou plusieurs paramètres sont invalides");
        problem.setTitle("Erreur de validation");
        return problem;
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(
            ResourceNotFoundException ex) {

        return ProblemDetail.forStatusAndDetail(
            HttpStatus.NOT_FOUND,
            ex.getMessage()
        );
    }

    @ExceptionHandler(ReferenceBienAlreadyExistsException.class)
    public ProblemDetail handleDuplicateReference(
            ReferenceBienAlreadyExistsException ex) {

        return ProblemDetail.forStatusAndDetail(
            HttpStatus.CONFLICT,
            ex.getMessage()
        );
    }

    @ExceptionHandler(OperationMetierException.class)
    public ProblemDetail handleOperationMetier(
            OperationMetierException ex) {

        return ProblemDetail.forStatusAndDetail(
            HttpStatus.CONFLICT,
            ex.getMessage()
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(
            IllegalArgumentException exception) {

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST,
            exception.getMessage()
        );

        problem.setTitle("Paramètres invalides");

        return problem;
    }
}
