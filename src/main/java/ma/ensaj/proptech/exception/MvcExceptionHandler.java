package ma.ensaj.proptech.exception;

import java.util.Map;
import jakarta.validation.ConstraintViolationException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.ModelAndView;

/** Portée MVC uniquement : les contrats ProblemDetail REST restent inchangés. */
@ControllerAdvice(basePackages = "ma.ensaj.proptech.controller.mvc")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MvcExceptionHandler {
    private ModelAndView erreur(HttpStatus statut, String message) {
        var vue = new ModelAndView("error/status", Map.of("code", statut.value(), "message", message));
        vue.setStatus(statut);
        return vue;
    }

    @ExceptionHandler(ArchivageBienException.class)
    public ModelAndView archivage(ArchivageBienException ex) {
        var vue = erreur(ex.isIndisponible() ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.CONFLICT,
            ex.isIndisponible() ? "L'archivage est temporairement indisponible : les contrôles intermodules ne sont pas tous disponibles."
                : "L'archivage est bloqué par des opérations métier en cours.");
        vue.addObject("motifs", ex.getMotifs());
        return vue;
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ModelAndView interdit() { return erreur(HttpStatus.FORBIDDEN, "Vous ne disposez pas des autorisations nécessaires."); }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ModelAndView introuvable() { return erreur(HttpStatus.NOT_FOUND, "La ressource demandée est introuvable."); }

    @ExceptionHandler({
        OperationMetierException.class,
        ReferenceBienAlreadyExistsException.class,
        ConflitContratException.class,
        TransitionStatutInvalideException.class,
        PaiementInvalideException.class
    })
    public ModelAndView conflit(RuntimeException ex) { return erreur(HttpStatus.CONFLICT, ex.getMessage()); }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ModelAndView volumineux() { return erreur(HttpStatus.PAYLOAD_TOO_LARGE, "Le fichier dépasse la taille maximale autorisée."); }

    @ExceptionHandler({BindException.class, HandlerMethodValidationException.class, ConstraintViolationException.class,
        MethodArgumentTypeMismatchException.class, MissingServletRequestParameterException.class,
        MissingServletRequestPartException.class, IllegalArgumentException.class, InvalidFileException.class,
        OtpException.class})
    public ModelAndView invalide() { return erreur(HttpStatus.BAD_REQUEST, "La requête ou le fichier est invalide. Vérifiez les champs et le format autorisé."); }

    @ExceptionHandler(Exception.class)
    public ModelAndView interne() { return erreur(HttpStatus.INTERNAL_SERVER_ERROR, "Une erreur interne est survenue. Veuillez réessayer plus tard."); }
}
