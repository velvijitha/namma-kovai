package com.nammakovai.common.exception;

import com.nammakovai.common.web.RequestIdFilter;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * The one place where exceptions become HTTP responses. Every error has the same
 * JSON shape (RFC 9457 "Problem Details") plus our requestId. The parent class
 * already handles Spring's own errors, such as a wrong HTTP method or broken JSON.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Database constraint names (see V1__init_schema.sql) and what the user should read. */
    private static final Map<String, String> CONSTRAINT_MESSAGES = Map.of(
            "uq_users_email", "An account with this e-mail address already exists.",
            "uq_reviews_user_place", "You have already reviewed this place.",
            "uq_places_slug", "A place with this web address (slug) already exists.",
            "uq_events_slug", "An event with this web address (slug) already exists.");

    /** PostgreSQL error codes that mean "clashes with other rows": restrict, foreign key, unique. */
    private static final Set<String> CONFLICT_SQL_STATES = Set.of("23001", "23503", "23505");

    // ---- Our own exceptions ------------------------------------------------

    @ExceptionHandler(ResourceNotFoundException.class)
    ResponseEntity<Object> handleNotFound(ResourceNotFoundException ex, WebRequest request) {
        return respond(ex, HttpStatus.NOT_FOUND, ex.getMessage(), request);
    }

    @ExceptionHandler(ConflictException.class)
    ResponseEntity<Object> handleConflict(ConflictException ex, WebRequest request) {
        return respond(ex, HttpStatus.CONFLICT, ex.getMessage(), request);
    }

    @ExceptionHandler(InvalidFieldException.class)
    ResponseEntity<Object> handleInvalidField(InvalidFieldException ex, WebRequest request) {
        return respondInvalid(ex, List.of(ex.getProblem()), new HttpHeaders(), HttpStatus.BAD_REQUEST, request);
    }

    /** Wrong login details, or a session that has ended. */
    @ExceptionHandler(UnauthorizedException.class)
    ResponseEntity<Object> handleUnauthorized(UnauthorizedException ex, WebRequest request) {
        return respondUnauthorized(ex, ex.getMessage(), request);
    }

    /** Too many wrong passwords, or too many requests. Retry-After tells programs when to come back. */
    @ExceptionHandler(TooManyRequestsException.class)
    ResponseEntity<Object> handleTooMany(TooManyRequestsException ex, WebRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getSeconds()));
        return handleExceptionInternal(ex,
                ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage()),
                headers, HttpStatus.TOO_MANY_REQUESTS, request);
    }

    /** An address like ?q=%zz. That is the visitor's mistake, not ours, so it must not fill our error log. */
    @ExceptionHandler(InvalidParameterException.class)
    ResponseEntity<Object> handleBrokenAddress(InvalidParameterException ex, WebRequest request) {
        return respond(ex, HttpStatus.BAD_REQUEST, "This web address is not written correctly.", request);
    }

    // ---- Spring Security exceptions (see SecurityErrorHandler) --------------

    /** No access token, or one that is expired or fake. */
    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<Object> handleAuthentication(AuthenticationException ex, WebRequest request) {
        return respondUnauthorized(ex, "Please log in to continue.", request);
    }

    /** Logged in, but without the needed role. */
    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex, WebRequest request) {
        return respond(ex, HttpStatus.FORBIDDEN, "You do not have permission to do this.", request);
    }

    // ---- Database exceptions -----------------------------------------------

    /** Two people edited the same row at the same time (@Version). */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<Object> handleOptimisticLock(OptimisticLockingFailureException ex, WebRequest request) {
        return respond(ex, HttpStatus.CONFLICT,
                "Someone else changed this item while you were editing it. Reload it and try again.", request);
    }

    /** A database constraint rejected the data. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Object> handleDataIntegrity(DataIntegrityViolationException ex, WebRequest request) {
        ConstraintViolationException violation = findCause(ex, ConstraintViolationException.class);
        String constraint = violation == null ? null : violation.getConstraintName();
        SQLException sqlException = findCause(ex, SQLException.class);
        String sqlState = sqlException == null ? null : sqlException.getSQLState();

        if (sqlState != null && CONFLICT_SQL_STATES.contains(sqlState)) {
            String message = constraint == null ? null : CONSTRAINT_MESSAGES.get(constraint);
            return respond(ex, HttpStatus.CONFLICT,
                    message != null ? message : "This change conflicts with existing data.", request);
        }
        // A CHECK or NOT NULL rule fired, so our own input validation has a gap.
        log.warn("Database rejected invalid data: constraint={}, sqlState={}", constraint, sqlState);
        return respond(ex, HttpStatus.BAD_REQUEST, "The submitted data is not valid.", request);
    }

    // ---- Anything unexpected -----------------------------------------------

    /** Full details go to the log only. The client never sees a stack trace. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
        log.error("Unexpected error", ex);
        return respond(ex, HttpStatus.INTERNAL_SERVER_ERROR,
                "Something went wrong on our side. Please try again later.", request);
    }

    // ---- Spring's own exceptions that need a better body -------------------

    /** Invalid JSON body (@Valid @RequestBody): list every wrong field at once. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldProblem> errors = ex.getBindingResult().getAllErrors().stream()
                .map(error -> new FieldProblem(
                        error instanceof FieldError fieldError ? fieldError.getField() : error.getObjectName(),
                        error.getDefaultMessage()))
                .toList();
        return respondInvalid(ex, errors, headers, status, request);
    }

    /** Invalid URL or query parameters, such as ?size=0 with @Min(1). */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldProblem> errors = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldProblem(
                                error instanceof FieldError fieldError
                                        ? fieldError.getField()
                                        : result.getMethodParameter().getParameterName(),
                                error.getDefaultMessage())))
                .toList();
        return respondInvalid(ex, errors, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(NoResourceFoundException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return respond(ex, HttpStatus.NOT_FOUND, "There is nothing at this address.", request);
    }

    // ---- Helpers -----------------------------------------------------------

    private ResponseEntity<Object> respond(Exception ex, HttpStatus status, String detail, WebRequest request) {
        return handleExceptionInternal(
                ex, ProblemDetail.forStatusAndDetail(status, detail), new HttpHeaders(), status, request);
    }

    /** The HTTP standard asks every 401 to say how to log in: with a Bearer token. */
    private ResponseEntity<Object> respondUnauthorized(Exception ex, String detail, WebRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        return handleExceptionInternal(ex, ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, detail),
                headers, HttpStatus.UNAUTHORIZED, request);
    }

    private ResponseEntity<Object> respondInvalid(Exception ex, List<FieldProblem> errors,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, "One or more fields are not valid.");
        problem.setTitle("Validation failed");
        problem.setProperty("errors", errors);
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    /** Every error response passes through here, so this is where the request ID is added. */
    @Override
    protected ResponseEntity<Object> createResponseEntity(Object body, HttpHeaders headers,
            HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail problem) {
            problem.setProperty("requestId", MDC.get(RequestIdFilter.MDC_KEY));
        }
        return super.createResponseEntity(body, headers, statusCode, request);
    }

    private static <T extends Throwable> T findCause(Throwable error, Class<T> type) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (type.isInstance(cause)) {
                return type.cast(cause);
            }
        }
        return null;
    }
}
