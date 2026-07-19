package com.rideshare_backend.service.impl;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rideshare_backend.dto.request.LoginRequest;
import com.rideshare_backend.dto.request.RegisterRequest;
import com.rideshare_backend.dto.response.AuthResponse;
import com.rideshare_backend.entity.User;
import com.rideshare_backend.exception.InvalidOperationException;
import com.rideshare_backend.exception.ResourceAlreadyExistsException;
import com.rideshare_backend.repository.UserRepository;
import com.rideshare_backend.security.JwtUtils;
import com.rideshare_backend.security.LoginAttemptService;

/**
 * AuthService - Handles user registration and authentication.
 *
 * Registration flow:
 * 1. Check email uniqueness
 * 2. Encrypt password with BCrypt
 * 3. Save user to DB
 * 4. Generate and return JWT
 *
 * Login flow:
 * 1. Authenticate credentials via Spring Security
 * 2. Generate and return JWT on success
 */

@Service
public class AuthServiceImpl {

  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtUtils jwtUtils;
  private final AuthenticationManager authenticationManager;
  private final LoginAttemptService loginAttemptService;

  public AuthServiceImpl(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtUtils jwtUtils,
      AuthenticationManager authenticationManager, LoginAttemptService loginAttemptService) {
    this.userRepository = userRepository;
    this.passwordEncoder = passwordEncoder;
    this.jwtUtils = jwtUtils;
    this.authenticationManager = authenticationManager;
    this.loginAttemptService = loginAttemptService;
  }

  /**
   * Register a new user (RIDER or DRIVER role).
   * ADMIN users can only be created via direct DB access for security.
   **/

  @Transactional
  public AuthResponse register(RegisterRequest request) {
    // Normalize email once and use it for both the uniqueness check and storage,
    // so "John@x.com" and "john@x.com" are treated as the same account
    // (previously the check used the raw email while storage lowercased it,
    // which could slip past the 409 and hit the unique constraint -> 500).
    String email = request.getEmail().toLowerCase().trim();

    // prevent duplicate registrations
    if (userRepository.existsByEmail(email)) {
      throw new ResourceAlreadyExistsException("Email already registered: " + email);
    }

    if (userRepository.existsByPhone(request.getPhone())) {
      throw new ResourceAlreadyExistsException(("Phone number already registered: " + request.getPhone()));
    }

    // Block ADMIN role registration va API
    if (request.getRole() == User.Role.ADMIN) {
      throw new InvalidOperationException("ADMIN rolde cannot be self-registered via API");
    }

    // Build user with encrypted password
    User user = User.builder()
        .fullName(request.getFullName())
        .email(email)
        .password(passwordEncoder.encode(request.getPassword())) // BCrypt hash
        .phone(request.getPhone())
        .role(request.getRole())
        .enabled(true)
        .build();

    User saved = userRepository.save(user);

    // Generate JWT for immediate login after registration
    String token = jwtUtils.generateToken(saved);
    return AuthResponse.from(saved, token);
  }

  /**
   * Authenticate user and return JWT.
   * Throws BadCredentialsException if credentials are wrong (Spring Security
   * handles it).
   **/
  public AuthResponse login(LoginRequest request) {
    String email = request.getEmail().toLowerCase().trim();

    // block the account if it is temporarily locked from failed attempts
    loginAttemptService.check(email);

    try {
      // this throws AuthenticationException if credentials are invalid
      Authentication authentication = authenticationManager.authenticate(
          new UsernamePasswordAuthenticationToken(email, request.getPassword()));

      // success — clear any failure counter
      loginAttemptService.onSuccess(email);

      // Cast to our User entity (which implements UserDetails)
      User user = (User) authentication.getPrincipal();

      String token = jwtUtils.generateToken(user);
      return AuthResponse.from(user, token);
    } catch (org.springframework.security.core.AuthenticationException e) {
      // record the failure so repeated guesses get throttled
      loginAttemptService.onFailure(email);
      throw e;
    }
  }

}
