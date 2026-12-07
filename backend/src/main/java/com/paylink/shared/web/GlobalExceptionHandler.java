package com.paylink.shared.web;

import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.ConflictException;
import com.paylink.shared.NotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import java.net.URI;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Translates exceptions into RFC 9457 {@link ProblemDetail} payloads with a stable {@code code}
 * property so every endpoint fails with a consistent JSON shape.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    public record ValidationError(String field, String message) {}

    @ExceptionHandler(NotFoundException.class)
    public ProblemDetail handleNotFound(NotFoundException ex, HttpServletRequest request) {
        return buildProblem(HttpStatus.NOT_FOUND, "Not Found", ex.getMessage(), ex.code(), request);
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ProblemDetail handleBusinessRule(BusinessRuleException ex, HttpServletRequest request) {
        return buildProblem(
                HttpStatus.valueOf(422),
                "Business Rule Violation",
                ex.getMessage(),
                ex.code(),
                request);
    }

    @ExceptionHandler(ConflictException.class)
    public ProblemDetail handleConflict(ConflictException ex, HttpServletRequest request) {
        return buildProblem(HttpStatus.CONFLICT, "Conflict", ex.getMessage(), ex.code(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<ValidationError> errors =
                ex.getBindingResult().getFieldErrors().stream()
                        .map(
                                err ->
                                        new ValidationError(
                                                err.getField(),
                                                err.getDefaultMessage() != null
                                                        ? err.getDefaultMessage()
                                                        : "invalid value"))
                        .toList();
        ProblemDetail detail =
                buildProblem(
                        HttpStatus.BAD_REQUEST,
                        "Validation Failed",
                        "Request validation failed",
                        "VALIDATION_FAILED",
                        request);
        detail.setProperty("errors", errors);
        return detail;
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(
            ConstraintViolationException ex, HttpServletRequest request) {
        List<ValidationError> errors =
                ex.getConstraintViolations().stream()
                        .map(
                                v ->
                                        new ValidationError(
                                                v.getPropertyPath().toString(), v.getMessage()))
                        .toList();
        ProblemDetail detail =
                buildProblem(
                        HttpStatus.BAD_REQUEST,
                        "Validation Failed",
                        "Request validation failed",
                        "VALIDATION_FAILED",
                        request);
        detail.setProperty("errors", errors);
        return detail;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleNotReadable(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        return buildProblem(
                HttpStatus.BAD_REQUEST,
                "Malformed Request",
                "Request body could not be parsed",
                "MALFORMED_REQUEST",
                request);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        return buildProblem(
                HttpStatus.FORBIDDEN,
                "Forbidden",
                "You do not have permission to access this resource",
                "FORBIDDEN",
                request);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error(
                "Unhandled exception for {} {}", request.getMethod(), request.getRequestURI(), ex);
        return buildProblem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Internal Server Error",
                "An unexpected error occurred",
                "INTERNAL_ERROR",
                request);
    }

    private ProblemDetail buildProblem(
            HttpStatus status,
            String title,
            String detailMessage,
            String code,
            HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detailMessage);
        problem.setTitle(title);
        problem.setInstance(URI.create(request.getRequestURI()));
        problem.setProperty("code", code);
        return problem;
    }
}
