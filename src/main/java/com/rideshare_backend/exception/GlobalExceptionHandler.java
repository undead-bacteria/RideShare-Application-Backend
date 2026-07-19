package com.rideshare_backend.exception;

import java.util.HashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.rideshare_backend.dto.response.ApiResponse;
import com.rideshare_backend.exception.AccountLockedException;

/**
 * GlobalExceptionHandler - Centralised error handling for all controllers.
 *
 * Catches exceptions thrown anywhere in the service/controller layer and
 * converts them to consistent JSON responses with appropriate HTTP codes.
 *
 * Prevents stack traces from leaking to API consumers.
 **/

@RestControllerAdvice
public class GlobalExceptionHandler {

  // 404 - resource not found
  @ExceptionHandler(ResourceNotFoundException.class)
  public ResponseEntity<ApiResponse<Void>> handleNotFound(ResourceNotFoundException ex) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(ApiResponse.error(ex.getMessage()));
  }

  // 409 - duplicate resource
  @ExceptionHandler(ResourceAlreadyExistsException.class)
  public ResponseEntity<ApiResponse<Void>> handleConflict(ResourceAlreadyExistsException ex) {
    return ResponseEntity.status(HttpStatus.CONFLICT)
        .body(ApiResponse.error(ex.getMessage()));
  }

  // 400 - invalid operation or bad state transition
  @ExceptionHandler(InvalidOperationException.class)
  public ResponseEntity<ApiResponse<Void>> handleInvalidOperation(InvalidOperationException ex) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(ApiResponse.error(ex.getMessage()));
  }

  // 403 - forbidden (wrong role or resource ownership)
  @ExceptionHandler(UnauthorizedAccessException.class)
  public ResponseEntity<ApiResponse<Void>> handleUnauthorized(UnauthorizedAccessException ex) {
    return ResponseEntity.status(HttpStatus.FORBIDDEN)
        .body(ApiResponse.error(ex.getMessage()));
  }

  // 403 - spring security access denied
  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
    return ResponseEntity.status(HttpStatus.FORBIDDEN)
        .body(ApiResponse.error("Access denied: insufficient permissions"));
  }

  // 401 - bad credentials
  @ExceptionHandler(BadCredentialsException.class)
  public ResponseEntity<ApiResponse<Void>> handleBadCredentials(BadCredentialsException ex) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(ApiResponse.error("Invalid email or password"));
  }

  // 429 - too many failed login attempts (brute-force throttling)
  @ExceptionHandler(AccountLockedException.class)
  public ResponseEntity<ApiResponse<Void>> handleLocked(AccountLockedException ex) {
    return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
        .body(ApiResponse.error(ex.getMessage()));
  }

  // 503 - no available driver
  @ExceptionHandler(NoDriverAvailableException.class)
  public ResponseEntity<ApiResponse<Void>> handleNoDriver(NoDriverAvailableException ex) {
    return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
        .body(ApiResponse.error(ex.getMessage()));
  }

  /**
   * 400 - Bean Validation failures (@Valid).
   * Returns a map of field -> error message for frontend display.
   **/

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiResponse<Map<String, String>>> handleValidation(
      MethodArgumentNotValidException ex) {

    Map<String, String> errors = new HashMap<>();
    ex.getBindingResult().getAllErrors().forEach(error -> {
      String fieldName = error instanceof FieldError
          ? ((FieldError) error).getField()
          : error.getObjectName();
      String message = error.getDefaultMessage();
      errors.put(fieldName, message);
    });

    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(ApiResponse.<Map<String, String>>builder()
            .success(false)
            .message("Validation failed")
            .data(errors)
            .build());
  }

  // 500 - catch-all fro unexpected errors
  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiResponse<Void>> handleGeneral(Exception ex) {
    // log the real error server-side but don't expose it to clients
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(ApiResponse.error("An unexpected error occurred. Please try again."));
  }

}
