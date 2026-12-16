package ma.ensaj.proptech.exception;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import ma.ensaj.proptech.controller.api.ContratApiController;
import ma.ensaj.proptech.controller.api.EcheanceApiController;
import ma.ensaj.proptech.controller.api.PaymentCallbackController;
import ma.ensaj.proptech.controller.api.InterventionApiController;
import ma.ensaj.proptech.dto.response.ApiErrorResponse;
import org.springframework.web.method.annotation.HandlerMethodValidationException;

@RestControllerAdvice(assignableTypes = {
    PaymentCallbackController.class,
    ContratApiController.class,
    EcheanceApiController.class,
    InterventionApiController.class
})
public class ApiExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(
            MethodArgumentNotValidException ex,
            HttpServletRequest request) {

        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }

        return buildResponse(
            HttpStatus.BAD_REQUEST,
            "Les données envoyées sont invalides.",
            request,
            fieldErrors
        );
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleMethodValidation(
            HandlerMethodValidationException ex,
            HttpServletRequest request) {

        Map<String, String> fieldErrors = new LinkedHashMap<>();
        ex.getParameterValidationResults().forEach(result -> {
            String paramName = result.getMethodParameter().getParameterName();
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                if (error instanceof FieldError fieldError) {
                    fieldErrors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
                } else if (paramName != null && error.getDefaultMessage() != null) {
                    fieldErrors.putIfAbsent(paramName, error.getDefaultMessage());
                }
            }
        });

        return buildResponse(
            HttpStatus.BAD_REQUEST,
            "Les données envoyées sont invalides.",
            request,
            fieldErrors
        );
    }

    @ExceptionHandler({
        HttpMessageNotReadableException.class,
        IllegalArgumentException.class,
        ConstraintViolationException.class
    })
    public ResponseEntity<ApiErrorResponse> handleBadRequest(
            Exception ex,
            HttpServletRequest request) {

        String message;
        if (ex instanceof HttpMessageNotReadableException) {
            message = "Corps de requête JSON invalide ou illisible.";
        } else if (ex instanceof ConstraintViolationException) {
            message = "Un ou plusieurs paramètres de la requête sont invalides.";
        } else {
            message = ex.getMessage();
        }

        return buildResponse(HttpStatus.BAD_REQUEST, message, request, Map.of());
    }
    @ExceptionHandler(OtpException.class)
    public ResponseEntity<ApiErrorResponse> handleOtpException(
            OtpException ex,
            HttpServletRequest request) {

        return buildResponse(HttpStatus.BAD_REQUEST, ex.getMessage(), request, Map.of());
    }

    @ExceptionHandler(SignaturePaiementInvalideException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidSignature(
            SignaturePaiementInvalideException ex,
            HttpServletRequest request) {

        return buildResponse(HttpStatus.UNAUTHORIZED, ex.getMessage(), request, Map.of());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(
            AccessDeniedException ex,
            HttpServletRequest request) {

        return buildResponse(HttpStatus.FORBIDDEN, "Accès refusé.", request, Map.of());
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotFound(
            ResourceNotFoundException ex,
            HttpServletRequest request) {

        return buildResponse(HttpStatus.NOT_FOUND, ex.getMessage(), request, Map.of());
    }

    @ExceptionHandler({
        PaiementInvalideException.class,
        ConflitContratException.class,
        TransitionStatutInvalideException.class,
        EmailAlreadyExistsException.class,
        IllegalStateException.class
    })
    public ResponseEntity<ApiErrorResponse> handleConflict(
            RuntimeException ex,
            HttpServletRequest request) {

        return buildResponse(HttpStatus.CONFLICT, ex.getMessage(), request, Map.of());
    }

    @ExceptionHandler(PaymentProviderException.class)
    public ResponseEntity<ApiErrorResponse> handlePaymentProviderError(
            PaymentProviderException ex,
            HttpServletRequest request) {

        return buildResponse(HttpStatus.BAD_GATEWAY, ex.getMessage(), request, Map.of());
    }

    private ResponseEntity<ApiErrorResponse> buildResponse(
            HttpStatus status,
            String message,
            HttpServletRequest request,
            Map<String, String> fieldErrors) {

        ApiErrorResponse body = new ApiErrorResponse(
            Instant.now(),
            status.value(),
            status.getReasonPhrase(),
            message,
            request.getRequestURI(),
            fieldErrors
        );
        return ResponseEntity.status(status).body(body);
    }
}
