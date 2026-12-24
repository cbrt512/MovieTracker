package oto.movietracker.exceptions;

import jakarta.servlet.http.HttpServletRequest;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.MismatchedInputException;

import oto.movietracker.dto.ErrorResponse;

import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Turns every exception thrown by a controller or service into an {@link ErrorResponse}.
 * The parent class recognises Spring's own exceptions (405, 413, 415, ...) and sends them
 * to {@link #handleExceptionInternal}, where they get our body.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // Our own exceptions

    @ExceptionHandler(BadRequestException.class)
    public ResponseEntity<ErrorResponse> handleBadRequest(BadRequestException ex, HttpServletRequest request) {
        return respond(HttpStatus.BAD_REQUEST, ex.getMessage(), request);
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ErrorResponse> handleUnauthorized(UnauthorizedException ex, HttpServletRequest request) {
        return respond(HttpStatus.UNAUTHORIZED, ex.getMessage(), request);
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ErrorResponse> handleForbidden(ForbiddenException ex, HttpServletRequest request) {
        return respond(HttpStatus.FORBIDDEN, ex.getMessage(), request);
    }

    @ExceptionHandler(NotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(NotFoundException ex, HttpServletRequest request) {
        return respond(HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ErrorResponse> handleConflict(ConflictException ex, HttpServletRequest request) {
        return respond(HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(UnsupportedMediaTypeException.class)
    public ResponseEntity<ErrorResponse> handleUnsupportedMediaType(UnsupportedMediaTypeException ex,
                                                                    HttpServletRequest request) {
        return respond(HttpStatus.UNSUPPORTED_MEDIA_TYPE, ex.getMessage(), request);
    }

    @ExceptionHandler(ExternalServiceException.class)
    public ResponseEntity<ErrorResponse> handleExternalService(ExternalServiceException ex,
                                                               HttpServletRequest request) {
        return respond(HttpStatus.BAD_GATEWAY, ex.getMessage(), request);
    }

    @ExceptionHandler(ExternalServiceNotConfiguredException.class)
    public ResponseEntity<ErrorResponse> handleNotConfigured(ExternalServiceNotConfiguredException ex,
                                                             HttpServletRequest request) {
        return respond(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), request);
    }

    @ExceptionHandler(ServiceBusyException.class)
    public ResponseEntity<ErrorResponse> handleBusy(ServiceBusyException ex, HttpServletRequest request) {
        return respond(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), request);
    }

    // Spring Security's exceptions

    /** No login. Comes from the security filters, through {@code SecurityErrorHandler}. */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthentication(AuthenticationException ex,
                                                              HttpServletRequest request) {
        return respond(HttpStatus.UNAUTHORIZED, "You must log in first", request);
    }

    /** Logged in, but {@code @PreAuthorize} or a rule in {@code SecurityConfig} says no. */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return respond(HttpStatus.FORBIDDEN, "You are not allowed to do this", request);
    }

    // Database and unexpected errors

    /**
     * The database refused the data. Usually a constraint, e.g. two equal requests at once: 409.
     * SQL states that start with 22 mean a value it cannot store, e.g. the character NUL: 400.
     * The SQL stays in the log.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException ex,
                                                             HttpServletRequest request) {
        log.warn("Database refused the data on {} {}", request.getMethod(), request.getRequestURI(), ex);
        if (ex.getMostSpecificCause() instanceof SQLException sqlError
                && sqlError.getSQLState() != null && sqlError.getSQLState().startsWith("22")) {
            return respond(HttpStatus.BAD_REQUEST, "The request contains a value that cannot be stored", request);
        }
        return respond(HttpStatus.CONFLICT, "The request conflicts with existing data", request);
    }

    /** The row was deleted between our reading and our writing, e.g. an account deleted by two requests at once. */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ResponseEntity<ErrorResponse> handleDeletedMeanwhile(OptimisticLockingFailureException ex,
                                                                HttpServletRequest request) {
        return respond(HttpStatus.CONFLICT, "Another request has deleted this data in the meantime", request);
    }

    /** Everything else is a bug or a broken service: details go to the log, never to the client. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Unexpected error on {} {}", request.getMethod(), request.getRequestURI(), ex);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred", request);
    }

    // Spring MVC's exceptions

    /** Broken form data, e.g. cut off in the middle. A file that is too big has its own exception: 413. */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ErrorResponse> handleMultipart(MultipartException ex, HttpServletRequest request) {
        return respond(HttpStatus.BAD_REQUEST, "The form data cannot be read", request);
    }

    /** Tomcat cannot read the parameters, e.g. a broken percent sign in the address: {@code ?title=%zz}. */
    @ExceptionHandler(InvalidParameterException.class)
    public ResponseEntity<ErrorResponse> handleInvalidParameter(InvalidParameterException ex,
                                                                HttpServletRequest request) {
        return respond(HttpStatus.BAD_REQUEST, "The parameters of the request cannot be read", request);
    }

    /** The JSON body cannot be read. If one value has the wrong type, e.g. a text as a date, we name its field. */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (ex.getCause() instanceof MismatchedInputException wrongType && !wrongType.getPath().isEmpty()) {
            Map<String, String> errors = Map.of(fieldOf(wrongType), "has an invalid value");
            return validationFailed(ex, errors, headers, status, request);
        }
        return super.handleHttpMessageNotReadable(ex, headers, status, request);
    }

    /** {@code @Valid} failed on a request body. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (ObjectError error : ex.getBindingResult().getAllErrors()) {
            addError(errors, error.getObjectName(), error);
        }
        return validationFailed(ex, errors, headers, status, request);
    }

    /** A constraint on a method parameter failed, e.g. {@code @RequestParam @Min(1) int limit}. */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                addError(errors, result.getMethodParameter().getParameterName(), error);
            }
        }
        return validationFailed(ex, errors, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(
            NoResourceFoundException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ErrorResponse body = body("Not Found", "No such endpoint", status, pathOf(request), Map.of());
        return super.handleExceptionInternal(ex, body, headers, status, request);
    }

    /** All other Spring MVC exceptions end here; we replace Spring's body with ours. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception ex, Object springBody, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String message = titleOf(status);
        if (status.is5xxServerError()) {
            log.error("Spring could not handle {}", pathOf(request), ex);
            message = "An unexpected error occurred";
        } else if (ex instanceof org.springframework.web.ErrorResponse springError) {
            message = springError.getBody().getDetail();
        } else if (springBody instanceof ProblemDetail problem) {
            message = problem.getDetail();
        }
        ErrorResponse body = body(titleOf(status), message, status, pathOf(request), Map.of());
        return super.handleExceptionInternal(ex, body, headers, status, request);
    }

    /**
     * The parent class builds its answers here. Errors are always JSON, whatever the {@code Accept} header asks:
     * otherwise Spring could not write the body and would answer 500.
     */
    @Override
    protected ResponseEntity<Object> createResponseEntity(
            Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return ResponseEntity.status(status).headers(headers).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    // Helpers

    private ResponseEntity<ErrorResponse> respond(HttpStatus status, String message, HttpServletRequest request) {
        ErrorResponse body = body(titleOf(status), message, status, request.getRequestURI(), Map.of());
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    private ResponseEntity<Object> validationFailed(Exception ex, Map<String, String> errors, HttpHeaders headers,
                                                    HttpStatusCode status, WebRequest request) {
        ErrorResponse body = body("Validation failed", "One or more fields are invalid", status,
                pathOf(request), errors);
        return super.handleExceptionInternal(ex, body, headers, status, request);
    }

    /** Keeps the first message of each field. A value of the wrong type gets a text without Java class names. */
    private void addError(Map<String, String> errors, String defaultName, MessageSourceResolvable error) {
        if (error instanceof FieldError fieldError) {
            String message = fieldError.isBindingFailure() ? "has an invalid value" : fieldError.getDefaultMessage();
            errors.putIfAbsent(fieldError.getField(), message);
        } else {
            errors.putIfAbsent(defaultName, error.getDefaultMessage());
        }
    }

    /** The place of the wrong value, written as {@code @Valid} does it: {@code seasons[1].seasonNumber}. */
    private String fieldOf(MismatchedInputException ex) {
        StringBuilder field = new StringBuilder();
        for (JacksonException.Reference step : ex.getPath()) {
            if (step.getPropertyName() == null) {
                field.append("[").append(step.getIndex()).append("]");
            } else {
                field.append(field.isEmpty() ? "" : ".").append(step.getPropertyName());
            }
        }
        return field.toString();
    }

    private ErrorResponse body(String title, String message, HttpStatusCode status, String path,
                               Map<String, String> errors) {
        return new ErrorResponse(title, message, status.value(), path, Instant.now(), errors);
    }

    private String titleOf(HttpStatusCode status) {
        HttpStatus known = HttpStatus.resolve(status.value());
        return known == null ? "Error" : known.getReasonPhrase();
    }

    private String pathOf(WebRequest request) {
        return ((ServletWebRequest) request).getRequest().getRequestURI();
    }
}
