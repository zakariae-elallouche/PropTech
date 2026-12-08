package ma.ensaj.proptech.exception;

import ma.ensaj.proptech.controller.mvc.*;
import org.springframework.http.*;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@ControllerAdvice(assignableTypes = {AnnonceController.class, CreneauAgentController.class, VisiteController.class, CandidatureController.class})
public class F2MvcExceptionHandler {
    @ExceptionHandler({ConflitMetierException.class,ma.ensaj.proptech.service.OutboxIndisponibleException.class})
    public org.springframework.web.servlet.ModelAndView operationRefusee(RuntimeException e) {
        var vue=new org.springframework.web.servlet.ModelAndView("espace/refus");
        vue.setStatus(e instanceof ConflitMetierException ? HttpStatus.CONFLICT : HttpStatus.SERVICE_UNAVAILABLE);
        vue.addObject("message",e.getMessage());
        return vue;
    }
    @ExceptionHandler(ResourceNotFoundException.class) @ResponseBody
    public ResponseEntity<String> introuvable() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Ressource autorisée introuvable.");
    }
    @ExceptionHandler(AccessDeniedException.class) @ResponseBody
    public ResponseEntity<String> interdit() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Accès refusé.");
    }
    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentTypeMismatchException.class}) @ResponseBody
    public ResponseEntity<String> invalide() {
        return ResponseEntity.badRequest().body("Paramètres invalides.");
    }
}
