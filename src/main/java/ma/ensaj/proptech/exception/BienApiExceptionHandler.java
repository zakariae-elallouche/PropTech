package ma.ensaj.proptech.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;

import ma.ensaj.proptech.controller.api.BienApiController;

@RestControllerAdvice(
    assignableTypes = BienApiController.class
)
public class BienApiExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(
            ResourceNotFoundException ex) {

        return ProblemDetail.forStatusAndDetail(
            HttpStatus.NOT_FOUND,
            ex.getMessage()
        );
    }


    @ExceptionHandler(
        ReferenceBienAlreadyExistsException.class
    )
    public ProblemDetail handleDuplicate(
            ReferenceBienAlreadyExistsException ex) {

        return ProblemDetail.forStatusAndDetail(
            HttpStatus.CONFLICT,
            ex.getMessage()
        );
    }


    @ExceptionHandler(OperationMetierException.class)
    public ProblemDetail handleOperation(
            OperationMetierException ex) {

        return ProblemDetail.forStatusAndDetail(
            HttpStatus.CONFLICT,
            ex.getMessage()
        );
    }
}