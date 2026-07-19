package com.rideshare_backend.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rideshare_backend.dto.request.LoginRequest;
import com.rideshare_backend.dto.request.RegisterRequest;
import com.rideshare_backend.dto.response.ApiResponse;
import com.rideshare_backend.dto.response.AuthResponse;
import com.rideshare_backend.service.impl.AuthServiceImpl;

import jakarta.validation.Valid;

/**
 * AuthController - Public endpoints for registration and login.
 * No JWT required for these endpoints (see SecurityConfig).
 *
 * POST /api/auth/register — Create a new RIDER or DRIVER account
 * POST /api/auth/login — Authenticate and receive JWT token
 */

@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final AuthServiceImpl authService;

  public AuthController(AuthServiceImpl authService) {
    this.authService = authService;
  }

  /**
   * Register a new user.
   *
   * Request:
   * POST /api/auth/register
   * {
   * "fullName": "John Doe",
   * "email": "john@example.com",
   * "password": "securePass123",
   * "phone": "+9779841234567",
   * "role": "RIDER"
   * }
   *
   * Response 201:
   * {
   * "success": true,
   * "message": "Registration successful",
   * "data": {
   * "token": "eyJhbGciOiJIUzI1NiJ9...",
   * "tokenType": "Bearer",
   * "userId": 1,
   * "email": "john@example.com",
   * "role": "RIDER"
   * }
   * }
   */

  @PostMapping("/register")
  public ResponseEntity<ApiResponse<AuthResponse>> register(@Valid @RequestBody RegisterRequest request) {
    AuthResponse response = authService.register(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Registration successfull", response));
  }

  /**
   * Login with email and password.
   *
   * Request:
   * POST /api/auth/login
   * {
   * "email": "john@example.com",
   * "password": "securePass123"
   * }
   *
   * Response 200:
   * {
   * "success": true,
   * "message": "Login successful",
   * "data": { "token": "eyJ...", "role": "RIDER", ... }
   * }
   */

  @PostMapping("/login")
  public ResponseEntity<ApiResponse<AuthResponse>> login(@Valid @RequestBody LoginRequest request) {
    AuthResponse response = authService.login(request);
    return ResponseEntity.ok(ApiResponse.success("Login successful", response));
  }
}
