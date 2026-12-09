package ma.ensaj.proptech.exception;

import org.springframework.http.HttpStatus;
import ma.ensaj.proptech.controller.api.DisponibiliteApiController;

import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import ma.ensaj.proptech.controller.api.BienApiController;
import ma.ensaj.proptech.controller.api.AffectationAgentBienApiController;
import ma.ensaj.proptech.controller.api.EquipementApiController;

@RestControllerAdvice(assignableTypes = {
	    BienApiController.class,
	    AffectationAgentBienApiController.class,
	    EquipementApiController.class,
	    DisponibiliteApiController.class
	})
public class BienApiExceptionHandler {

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