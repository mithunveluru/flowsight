package com.flowsight.exception;

import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.query.sqm.PathElementException;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.mapping.PropertyReferenceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex) {
        List<String> violations = ex.getBindingResult()
            .getFieldErrors()
            .stream()
            .map(e -> e.getField() + ": " + e.getDefaultMessage())
            .toList();

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(ApiError.builder()
                .status(400)
                .error("Validation Failed")
                .message("Request validation failed")
                .violations(violations)
                .timestamp(Instant.now())
                .build());
    }

    // @Validated param violations; without this they'd hit the generic 500
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(ConstraintViolationException ex) {
        List<String> violations = ex.getConstraintViolations()
            .stream()
            .map(v -> {
                String path = v.getPropertyPath().toString();
                String field = path.contains(".") ? path.substring(path.lastIndexOf('.') + 1) : path;
                return field + ": " + v.getMessage();
            })
            .toList();

        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(ApiError.builder()
                .status(400)
                .error("Validation Failed")
                .message("Request validation failed")
                .violations(violations)
                .timestamp(Instant.now())
                .build());
    }

    // bad path/query param (malformed UUID, enum, date) -> 400 not 500
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String required = ex.getRequiredType() != null
            ? ex.getRequiredType().getSimpleName()
            : "the expected type";
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(ApiError.builder()
                .status(400)
                .error("Bad Request")
                .message("Parameter '" + ex.getName() + "' must be a valid " + required)
                .timestamp(Instant.now())
                .build());
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissingParam(MissingServletRequestParameterException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(ApiError.builder()
                .status(400)
                .error("Bad Request")
                .message("Required parameter '" + ex.getParameterName() + "' is missing")
                .timestamp(Instant.now())
                .build());
    }

    // ?sort= naming a field that does not exist: Spring Data rejects it on derived queries, Hibernate on
    // written ones. Our own query text is checked at startup, so only the request can cause this.
    private static boolean isUnknownSort(Exception ex) {
        Throwable cause = NestedExceptionUtils.getMostSpecificCause(ex);
        return cause instanceof PropertyReferenceException || cause instanceof PathElementException;
    }

    private static ResponseEntity<ApiError> unknownSort() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(ApiError.builder()
                .status(400)
                .error("Bad Request")
                .message("Cannot sort by that field")
                .timestamp(Instant.now())
                .build());
    }

    // malformed JSON body; generic so we never echo content
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
            .body(ApiError.builder()
                .status(400)
                .error("Bad Request")
                .message("Malformed or unreadable request body")
                .timestamp(Instant.now())
                .build());
    }

    @ExceptionHandler(FlowsightException.class)
    public ResponseEntity<ApiError> handleFlowsight(FlowsightException ex) {
        return ResponseEntity.status(ex.getStatusCode())
            .body(ApiError.builder()
                .status(ex.getStatusCode())
                .error(HttpStatus.valueOf(ex.getStatusCode()).getReasonPhrase())
                .message(ex.getMessage())
                .timestamp(Instant.now())
                .build());
    }

    // generic: don't reveal whether the email exists
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiError> handleBadCredentials(BadCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
            .body(ApiError.builder()
                .status(401)
                .error("Unauthorized")
                .message("Invalid email or password")
                .timestamp(Instant.now())
                .build());
    }

    @ExceptionHandler(DisabledException.class)
    public ResponseEntity<ApiError> handleDisabled(DisabledException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
            .body(ApiError.builder()
                .status(401)
                .error("Unauthorized")
                .message("Account is disabled. Please contact support.")
                .timestamp(Instant.now())
                .build());
    }

    // duplicate email that raced past the existsByEmail check
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException ex) {
        String cause = ex.getMostSpecificCause().getMessage();
        if (cause != null && cause.contains("users_email_key")) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(ApiError.builder()
                    .status(409)
                    .error("Conflict")
                    .message("An account with this email already exists")
                    .timestamp(Instant.now())
                    .build());
        }
        // class 22: a value the column cannot hold; 23505: someone else created the same thing first
        String state = ex.getMostSpecificCause() instanceof SQLException sql ? sql.getSQLState() : null;
        if (state != null && (state.startsWith("22") || state.equals("23505"))) {
            log.warn("Request rejected by the database: {}", state);
            boolean conflict = state.equals("23505");
            HttpStatus status = conflict ? HttpStatus.CONFLICT : HttpStatus.BAD_REQUEST;
            return ResponseEntity.status(status)
                .body(ApiError.builder()
                    .status(status.value())
                    .error(status.getReasonPhrase())
                    .message(conflict ? "This already exists" : "A value is too long or too large")
                    .timestamp(Instant.now())
                    .build());
        }
        log.error("Data integrity violation", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(ApiError.builder()
                .status(500)
                .error("Internal Server Error")
                .message("An unexpected error occurred")
                .timestamp(Instant.now())
                .build());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
            .body(ApiError.builder()
                .status(403)
                .error("Forbidden")
                .message("Access denied")
                .timestamp(Instant.now())
                .build());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleGeneric(Exception ex) {
        // Spring's own client errors (unknown path, wrong method, file too large) know their status
        if (ex instanceof ErrorResponse known && known.getStatusCode().is4xxClientError()) {
            HttpStatus status = HttpStatus.valueOf(known.getStatusCode().value());
            return ResponseEntity.status(status)
                .body(ApiError.builder()
                    .status(status.value())
                    .error(status.getReasonPhrase())
                    .message(status == HttpStatus.PAYLOAD_TOO_LARGE
                        ? "That file is too large."
                        : status.getReasonPhrase())
                    .timestamp(Instant.now())
                    .build());
        }
        if (isUnknownSort(ex)) return unknownSort();
        log.error("Unhandled exception", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(ApiError.builder()
                .status(500)
                .error("Internal Server Error")
                .message("An unexpected error occurred")
                .timestamp(Instant.now())
                .build());
    }
}
