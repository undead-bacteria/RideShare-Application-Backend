package com.rideshare_backend.dto.response;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Generic API response wrapper for consistent response structure.
 *
 * All endpoints return this shape:
 * {
 * "success": true,
 * "message": "...",
 * "data": { ... },
 * "timestamp": "..."
 * }
 */

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor

public class ApiResponse<T> {

  private boolean success;
  private String message;
  private T data;

  @Builder.Default
  private LocalDateTime timestamp = LocalDateTime.now();

  // factory helpers

  public static <T> ApiResponse<T> success(String message, T data) {
    return ApiResponse.<T>builder()
        .success(true)
        .message(message)
        .data(data)
        .timestamp(LocalDateTime.now())
        .build();
  }

  public static <T> ApiResponse<T> success(T data) {
    return success("Success", data);
  }

  public static <T> ApiResponse<T> error(String message) {
    return ApiResponse.<T>builder()
        .success(false)
        .message(message)
        .timestamp(LocalDateTime.now())
        .build();
  }
}