package com.rideshare_backend.exception;

/**
 * Thrown when an account has too many recent failed login attempts.
 * Mapped to HTTP 429 in the GlobalExceptionHandler.
 */
public class AccountLockedException extends RuntimeException {
  public AccountLockedException(String message) {
    super(message);
  }
}
