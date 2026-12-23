package edu.sst.independentmakersmarketplace.exception;

import edu.sst.independentmakersmarketplace.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingPathVariableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.exc.InputCoercionException;
import tools.jackson.databind.exc.InvalidNullException;
import tools.jackson.databind.exc.MismatchedInputException;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Turns every exception of a request into an {@link ErrorResponse}. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(SellerProfileNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleSellerProfileNotFound(SellerProfileNotFoundException e,
                                                                     HttpServletRequest request) {
        return respond(HttpStatus.NOT_FOUND, e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(ProductNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleProductNotFound(ProductNotFoundException e, HttpServletRequest request) {
        return respond(HttpStatus.NOT_FOUND, e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(DuplicateSellerProfileEmailAddress.class)
    public ResponseEntity<ErrorResponse> handleDuplicateSellerProfileEmail(DuplicateSellerProfileEmailAddress e,
                                                                           HttpServletRequest request) {
        return respond(HttpStatus.CONFLICT, e.getMessage(), request, Map.of());
    }

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ErrorResponse> handleInvalidRequest(InvalidRequestException e, HttpServletRequest request) {
        return respond(HttpStatus.BAD_REQUEST, e.getMessage(), request, Map.of());
    }

    /** An invalid body of a method without other constraints (POST). */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleBodyValidation(MethodArgumentNotValidException e,
                                                              HttpServletRequest request) {
        Map<String, String> errors = new TreeMap<>();
        addFieldErrors(errors, e.getFieldErrors());
        return validationFailed(request, errors);
    }

    /**
     * Invalid path variables and query parameters. Spring also reports an invalid body this way when the method
     * has a constraint on another parameter (PUT and PATCH, because of the ID).
     */
    @ExceptionHandler({ConstraintViolationException.class, HandlerMethodValidationException.class})
    public ResponseEntity<ErrorResponse> handleParameterValidation(Exception e, HttpServletRequest request) {
        Map<String, String> errors = new TreeMap<>();
        if (e instanceof HandlerMethodValidationException invalid) {
            invalid.getParameterValidationResults().forEach(result -> {
                if (result instanceof ParameterErrors body) {
                    addFieldErrors(errors, body.getFieldErrors());
                } else {
                    result.getResolvableErrors().forEach(error ->
                            add(errors, result.getMethodParameter().getParameterName(), error.getDefaultMessage()));
                }
            });
        } else if (e instanceof ConstraintViolationException invalid) {
            invalid.getConstraintViolations().forEach(violation -> {
                String name = "";
                for (Path.Node node : violation.getPropertyPath()) {
                    name = node.getName();
                }
                add(errors, name, violation.getMessage());
            });
        }
        return validationFailed(request, errors);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, TypeMismatchException.class,
            MissingServletRequestParameterException.class, MissingPathVariableException.class,
            InvalidParameterException.class})
    public ResponseEntity<ErrorResponse> handleMalformedRequest(Exception e, HttpServletRequest request) {
        if (e instanceof MissingServletRequestParameterException missing) {
            return respond(HttpStatus.BAD_REQUEST, "Missing request parameter", request,
                    Map.of(missing.getParameterName(), "is required"));
        }
        // A blank ID, such as /api/profiles/%20
        if (e instanceof MissingPathVariableException missing) {
            return respond(HttpStatus.BAD_REQUEST, "Missing path variable", request,
                    Map.of(missing.getVariableName(), "is required"));
        }
        if (e instanceof MethodArgumentTypeMismatchException mismatch) {
            return respond(HttpStatus.BAD_REQUEST, "Wrong parameter type", request,
                    Map.of(mismatch.getName(), "has the wrong type"));
        }
        // Readable JSON with a value that does not fit its field
        if (e.getCause() instanceof JacksonException cause && !fieldName(cause).isEmpty()) {
            if (cause instanceof InvalidNullException) {
                return validationFailed(request, Map.of(fieldName(cause), "must not be null"));
            }
            if (cause instanceof MismatchedInputException) {
                return validationFailed(request, Map.of(fieldName(cause), "has the wrong type"));
            }
            if (cause instanceof InputCoercionException) {
                return validationFailed(request, Map.of(fieldName(cause), "is out of range"));
            }
        }
        return respond(HttpStatus.BAD_REQUEST, "Malformed request", request, Map.of());
    }

    /** Errors that Spring MVC raises itself. They know their status and headers, such as Allow for a 405. */
    @ExceptionHandler({HttpRequestMethodNotSupportedException.class, HttpMediaTypeNotSupportedException.class,
            HttpMediaTypeNotAcceptableException.class, NoResourceFoundException.class})
    public ResponseEntity<ErrorResponse> handleFrameworkError(Exception e, HttpServletRequest request) {
        var error = (org.springframework.web.ErrorResponse) e;
        return respond(error.getStatusCode(), error.getHeaders(), error.getBody().getDetail(), request, Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> catchAll(Exception e, HttpServletRequest request) {
        log.error("{} {} failed", request.getMethod(), request.getRequestURI(), e);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error", request, Map.of());
    }

    private static ResponseEntity<ErrorResponse> validationFailed(HttpServletRequest request,
                                                                  Map<String, String> errors) {
        return respond(HttpStatus.BAD_REQUEST, "Validation failed", request, errors);
    }

    private static ResponseEntity<ErrorResponse> respond(HttpStatusCode status, String message,
                                                         HttpServletRequest request, Map<String, String> errors) {
        return respond(status, HttpHeaders.EMPTY, message, request, errors);
    }

    private static ResponseEntity<ErrorResponse> respond(HttpStatusCode status, HttpHeaders headers, String message,
                                                         HttpServletRequest request, Map<String, String> errors) {
        // Fixed content type, so a client that does not accept JSON still gets the body
        return ResponseEntity.status(status).headers(headers).contentType(MediaType.APPLICATION_JSON)
                .body(new ErrorResponse(status.value(), message, request.getRequestURI(), errors));
    }

    private static void addFieldErrors(Map<String, String> errors, List<FieldError> fieldErrors) {
        fieldErrors.forEach(error -> add(errors, error.getField(), error.getDefaultMessage()));
    }

    /** Joins the messages of one field in alphabetical order, because validation reports them in any order. */
    private static void add(Map<String, String> errors, String name, String message) {
        errors.merge(name, message, (a, b) -> a.compareTo(b) <= 0 ? a + "; " + b : b + "; " + a);
    }

    /** For example {@code ownerId} or {@code tags[1]}. Empty when the whole body has the wrong type. */
    private static String fieldName(JacksonException e) {
        StringBuilder name = new StringBuilder();
        for (JacksonException.Reference step : e.getPath()) {
            name.append(step.getPropertyName() != null ? step.getPropertyName() : "[" + step.getIndex() + "]");
        }
        return name.toString();
    }
}
