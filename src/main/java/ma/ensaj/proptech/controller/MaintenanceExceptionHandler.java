package ma.ensaj.proptech.controller;

import ma.ensaj.proptech.exception.ResourceNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

@ControllerAdvice(assignableTypes = {
    IncidentController.class,
    InterventionController.class
})
public class MaintenanceExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String introuvable(ResourceNotFoundException e, Model model) {

        model.addAttribute("message", e.getMessage());
        return "erreur";
    }
}