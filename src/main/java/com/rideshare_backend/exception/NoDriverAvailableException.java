package com.rideshare_backend.exception;

public class NoDriverAvailableException extends RuntimeException {
  public NoDriverAvailableException(String message) {
    super(message);
  }
}
