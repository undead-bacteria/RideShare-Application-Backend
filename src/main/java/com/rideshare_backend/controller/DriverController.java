package com.rideshare_backend.controller;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.rideshare_backend.dto.request.AvailabilityRequest;
import com.rideshare_backend.dto.request.DriverRegistrationRequest;
import com.rideshare_backend.dto.response.ApiResponse;
import com.rideshare_backend.dto.response.DriverResponse;
import com.rideshare_backend.entity.User;
import com.rideshare_backend.service.impl.DriverServiceImpl;

import jakarta.validation.Valid;
import java.util.List;

/**
 * DriverController - Driver onboarding and management endpoints.
 *
 * All endpoints require authentication (JWT).
 * Role-specific endpoints use @PreAuthorize.
 *
 * POST /api/drivers/register — Create driver profile (DRIVER role only)
 * PATCH /api/drivers/availability — Toggle online/offline
 * GET /api/drivers/profile — Get own driver profile
 * GET /api/drivers/{id} — Get driver by ID (ADMIN)
 * GET /api/drivers/available — List all available drivers (ADMIN)
 */

@RestController
@RequestMapping("/api/drivers")
public class DriverController {

  private final DriverServiceImpl driverService;

  public DriverController(DriverServiceImpl driverService) {
    this.driverService = driverService;
  }

  /**
   * Register driver profile. Requires DRIVER role.
   *
   * Request:
   * POST /api/drivers/register
   * Authorization: Bearer <token>
   * {
   * "vehicleModel": "Toyota Prius",
   * "vehiclePlate": "BA-1-PA-1234",
   * "vehicleColor": "White",
   * "licenseNumber": "NL-12345678"
   * }
   */

  @PostMapping("/register")
  @PreAuthorize("hasRole('DRIVER')")
  public ResponseEntity<ApiResponse<DriverResponse>> registerDriver(@AuthenticationPrincipal User currentUser,
      @Valid @RequestBody DriverRegistrationRequest request) {
    DriverResponse response = driverService.registerDriver(currentUser.getId(), request);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success("Driver profile created successfully", response));
  }

  /**
   * Toggle availability (go online or offline).
   *
   * Request:
   * PATCH /api/drivers/availability
   * Authorization: Bearer <token>
   * {
   * "available": true,
   * "latitude": 27.7172,
   * "longitude": 85.3240
   * }
   *
   * Response:
   * { "available": true, "currentLatitude": 27.7172, ... }
   */

  @PatchMapping("/availability")
  @PreAuthorize("hasRole('DRIVER')")
  public ResponseEntity<ApiResponse<DriverResponse>> toggleAvailability(@AuthenticationPrincipal User currentUser,
      @Valid @RequestBody AvailabilityRequest request) {
    DriverResponse response = driverService.toggleAvailability(currentUser.getId(), request);
    String message = request.getAvailable() ? "Driver is now online" : "Driver is now offline";
    return ResponseEntity.ok(ApiResponse.success(message, response));
  }

  /**
   * Get authenticated driver's own profile.
   * GET /api/drivers/profile
   */

  @GetMapping("/profile")
  @PreAuthorize("hasRole('DRIVER')")
  public ResponseEntity<ApiResponse<DriverResponse>> getMyProfile(@AuthenticationPrincipal User currentUser) {
    DriverResponse response = driverService.getDriverByUserId(currentUser.getId());
    return ResponseEntity.ok(ApiResponse.success(response));
  }

  /**
   * Get driver profile by driver ID (for riders to see their driver's info).
   * GET /api/drivers/{id}
   */

  @GetMapping("/{id}")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<ApiResponse<DriverResponse>> getDriverById(@PathVariable Long id,
      @AuthenticationPrincipal User currentUser) {
    DriverResponse response = driverService.getDriverById(id, currentUser);
    return ResponseEntity.ok(ApiResponse.success(response));
  }

  /**
   * Get all available drivers — Admin only.
   * GET /api/drivers/available
   */

  @GetMapping("/available")
  @PreAuthorize("hasRole('ADMIN')")
  public ResponseEntity<ApiResponse<List<DriverResponse>>> getAvailableDrivers() {
    List<DriverResponse> drivers = driverService.getAvailableDrivers();
    return ResponseEntity.ok(ApiResponse.success("Found " + drivers.size() + " available driver(s)", drivers));
  }
}