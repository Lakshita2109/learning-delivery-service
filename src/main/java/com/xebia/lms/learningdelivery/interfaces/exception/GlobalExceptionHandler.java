package com.xebia.lms.learningdelivery.interfaces.exception;

import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.interfaces.dto.common.ErrorResponse;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Global exception handler that maps all application exceptions to the
 * platform-standard error envelope (SDD LLD §3.6).
 *
 * <p>Every error response uses the shape:
 * {@code { "error": { "code", "message", "traceId", "details" } }}
 *
 * <p>Exception messages from internal libraries are never exposed to clients
 * (the {@code include-message: never} server configuration is the backstop,
 * but this class also omits internal details deliberately).
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private final ErrorEnvelopeFactory envelopeFactory;

    // ── Domain / application exceptions ─────────────────────────────────────

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(ResourceNotFoundException ex) {
        log.debug("Resource not found: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(envelopeFactory.build(AppConstants.ERR_NOT_FOUND, ex.getMessage()));
    }

    @ExceptionHandler(InvalidWorkflowTransitionException.class)
    public ResponseEntity<ErrorResponse> handleInvalidTransition(InvalidWorkflowTransitionException ex) {
        log.debug("Invalid workflow transition: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(envelopeFactory.build(AppConstants.ERR_INVALID_WORKFLOW, ex.getMessage()));
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ErrorResponse> handleConflict(ConflictException ex) {
        log.debug("Conflict: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(envelopeFactory.build(AppConstants.ERR_CONFLICT, ex.getMessage()));
    }

    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<ErrorResponse> handleForbidden(ForbiddenException ex) {
        log.debug("Forbidden: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(envelopeFactory.build(AppConstants.ERR_FORBIDDEN, ex.getMessage()));
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    public ResponseEntity<ErrorResponse> handleIdempotencyConflict(IdempotencyConflictException ex) {
        log.warn("Idempotency conflict: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(envelopeFactory.build(AppConstants.ERR_IDEMPOTENCY_CONFLICT, ex.getMessage()));
    }

    @ExceptionHandler(EnrollmentCheckException.class)
    public ResponseEntity<ErrorResponse> handleEnrollmentCheckFailed(EnrollmentCheckException ex) {
        log.warn("Enrollment check failed: {}", ex.getMessage());
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(envelopeFactory.build(AppConstants.ERR_ENROLLMENT_CHECK_FAILED,
                        "Enrollment check service is temporarily unavailable. Please retry."));
    }

    // ── Validation exceptions ────────────────────────────────────────────────

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, Object> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        FieldError::getField,
                        f -> f.getDefaultMessage() != null ? f.getDefaultMessage() : "Invalid value",
                        (a, b) -> a,
                        LinkedHashMap::new));

        log.debug("Validation failed: {}", fieldErrors);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(envelopeFactory.build(AppConstants.ERR_VALIDATION,
                        "Request validation failed.", fieldErrors));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(ConstraintViolationException ex) {
        Map<String, Object> violations = ex.getConstraintViolations().stream()
                .collect(Collectors.toMap(
                        v -> v.getPropertyPath().toString(),
                        v -> v.getMessage(),
                        (a, b) -> a,
                        LinkedHashMap::new));

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(envelopeFactory.build(AppConstants.ERR_VALIDATION,
                        "Request constraint violation.", violations));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(envelopeFactory.build(AppConstants.ERR_VALIDATION,
                        "Request body is missing or malformed."));
    }

    @ExceptionHandler({MethodArgumentTypeMismatchException.class,
                       IllegalArgumentException.class})
    public ResponseEntity<ErrorResponse> handleBadArgument(Exception ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(envelopeFactory.build(AppConstants.ERR_VALIDATION,
                        "Invalid request parameter or argument."));
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ErrorResponse> handleMissingHeader(MissingRequestHeaderException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(envelopeFactory.build(AppConstants.ERR_VALIDATION,
                        "Required header is missing: " + ex.getHeaderName()));
    }

    // ── Security exceptions ──────────────────────────────────────────────────

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(envelopeFactory.build(AppConstants.ERR_FORBIDDEN,
                        "Access denied."));
    }

    @ExceptionHandler(InvalidBearerTokenException.class)
    public ResponseEntity<ErrorResponse> handleInvalidToken(InvalidBearerTokenException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(envelopeFactory.build(AppConstants.ERR_UNAUTHORIZED,
                        "Invalid or expired bearer token."));
    }

    // ── Rate limiting ─────────────────────────────────────────────────────────

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<ErrorResponse> handleRateLimit(RateLimitExceededException ex) {
        return ResponseEntity.status(429)
                .header("Retry-After", String.valueOf(ex.getRetryAfterSeconds()))
                .body(envelopeFactory.build("RATE_LIMIT_EXCEEDED", ex.getMessage()));
    }

    @ExceptionHandler(com.xebia.lms.learningdelivery.infrastructure.video.HlsPackager.HlsPackagingException.class)
    public ResponseEntity<ErrorResponse> handleHlsPackaging(
            com.xebia.lms.learningdelivery.infrastructure.video.HlsPackager.HlsPackagingException ex) {
        log.error("HLS packaging error: {}", ex.getMessage(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(envelopeFactory.build(AppConstants.ERR_INTERNAL,
                        "Video conversion failed. Please retry or contact support."));
    }

        // ── Fallback ─────────────────────────────────────────────────────────────

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex) {
        log.error("Unhandled exception: {}", ex.getMessage(), ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(envelopeFactory.build(AppConstants.ERR_INTERNAL,
                        "An unexpected error occurred. Please contact support with the traceId."));
    }
}
