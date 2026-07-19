package com.rideshare_backend.dto.request;

import com.rideshare_backend.entity.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {
  @NotBlank(message = "Full name is required")
  @Size(min = 2, max = 100)
  private String fullName;

  @NotBlank(message = "Email is required")
  @Email(message = "Invalid email format")
  private String email;

  @NotBlank(message = "Password is required")
  @Size(min = 8, message = "Password must be at least 8 characters")
  private String password;

  @NotBlank(message = "Phone is required")
  @Pattern(regexp = "^[+]?[0-9]{10,15}$", message = "Invalid phone number")
  private String phone;

  @NotNull(message = "Role is required")
  private User.Role role;
}
