package com.rideshare_backend.dto.response;

import com.rideshare_backend.entity.User;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Returned after successful login or registration.
 * Contains JWT token + basic user info (avoid sending password).
 */

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuthResponse {
  private String token;
  @Builder.Default
  private String tokenType = "Bearer";
  private Long userId;
  private String fullName;
  private String email;
  private String role;

  // factory method to build user entity -> JWT token
  public static AuthResponse from(User user, String token) {
    return AuthResponse.builder()
        .token(token)
        .tokenType("Bearer")
        .userId(user.getId())
        .fullName(user.getFullName())
        .email(user.getEmail())
        .role(user.getRole().name())
        .build();
  }

}
