package com.rideshare_backend.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.rideshare_backend.dto.request.RegisterRequest;
import com.rideshare_backend.dto.response.AuthResponse;
import com.rideshare_backend.entity.User;
import com.rideshare_backend.exception.InvalidOperationException;
import com.rideshare_backend.exception.ResourceAlreadyExistsException;
import com.rideshare_backend.repository.UserRepository;
import com.rideshare_backend.security.JwtUtils;
import com.rideshare_backend.security.LoginAttemptService;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

  @Mock
  private UserRepository userRepository;
  @Mock
  private PasswordEncoder passwordEncoder;
  @Mock
  private JwtUtils jwtUtils;
  @Mock
  private AuthenticationManager authenticationManager;
  @Mock
  private LoginAttemptService loginAttemptService;

  @InjectMocks
  private AuthServiceImpl authService;

  private RegisterRequest riderRequest() {
    RegisterRequest r = new RegisterRequest();
    r.setFullName("Rider");
    r.setEmail("Rider@Example.com"); // mixed case on purpose
    r.setPassword("password123");
    r.setPhone("+9779841000000");
    r.setRole(User.Role.RIDER);
    return r;
  }

  @Test
  void register_duplicate_email_returns_409() {
    when(userRepository.existsByEmail("rider@example.com")).thenReturn(true);

    assertThrows(ResourceAlreadyExistsException.class, () -> authService.register(riderRequest()));
  }

  @Test
  void register_admin_role_rejected() {
    RegisterRequest r = riderRequest();
    r.setRole(User.Role.ADMIN);
    when(userRepository.existsByEmail(any())).thenReturn(false);
    when(userRepository.existsByPhone(any())).thenReturn(false);

    assertThrows(InvalidOperationException.class, () -> authService.register(r));
  }

  @Test
  void register_happy_path_normalizes_email_and_returns_token() {
    when(userRepository.existsByEmail("rider@example.com")).thenReturn(false);
    when(userRepository.existsByPhone(any())).thenReturn(false);
    when(passwordEncoder.encode("password123")).thenReturn("hashed");
    when(userRepository.save(any(User.class))).thenAnswer(inv -> {
      User u = inv.getArgument(0);
      u.setId(42L);
      return u;
    });
    when(jwtUtils.generateToken(any())).thenReturn("jwt-token");

    AuthResponse resp = authService.register(riderRequest());

    assertThat(resp.getUserId()).isEqualTo(42L);
    assertThat(resp.getToken()).isEqualTo("jwt-token");
    assertThat(resp.getEmail()).isEqualTo("rider@example.com"); // lowercased
  }
}
