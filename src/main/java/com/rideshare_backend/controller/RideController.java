package com.rideshare_backend.controller;

import com.rideshare_backend.dto.request.RatingRequest;
import com.rideshare_backend.dto.request.RideRequest;
import com.rideshare_backend.dto.request.RideStatusUpdateRequest;
import com.rideshare_backend.dto.response.ApiResponse;
import com.rideshare_backend.dto.response.RideResponse;
import com.rideshare_backend.entity.User;
import com.rideshare_backend.service.impl.RideServiceImpl;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * RideController - Endpoints for ride lifecycle management.
 *
 * POST /api/rides/request — Rider requests a new ride
 * GET /api/rides/{id} — Get ride details
 * PATCH /api/rides/{id}/status — Update ride status (driver/rider)
 * POST /api/rides/{id}/match — Manually trigger driver matching
 * GET /api/rides/history/rider — Rider's ride history
 * GET /api/rides/history/driver/{id} — Driver's ride history
 */
@RestController
@RequestMapping("/api/rides")
public class RideController {

  private final RideServiceImpl rideService;

  public RideController(RideServiceImpl rideService) {
    this.rideService = rideService;
  }

  /**
   * Request a new ride. Triggers automatic driver matching.
   *
   * Request:
   * POST /api/rides/request
   * Authorization: Bearer <rider-token>
   * {
   * "pickupLatitude": 27.7172,
   * "pickupLongitude": 85.3240,
   * "pickupAddress": "Thamel, Kathmandu",
   * "dropLatitude": 27.6727,
   * "dropLongitude": 85.4298,
   * "dropAddress": "Tribhuvan International Airport"
   * }
   *
   * Response 201 (driver found):
   * {
   * "rideId": 42,
   * "status": "ACCEPTED",
   * "driverName": "Ram Bahadur",
   * "vehiclePlate": "BA-1-PA-5678",
   * "distanceKm": 9.34,
   * "estimatedFare": 13.71
   * }
   *
   * Response 201 (no driver available):
   * { "rideId": 42, "status": "REQUESTED", "estimatedFare": 13.71 }
   */
  @PostMapping("/request")
  @PreAuthorize("hasRole('RIDER')")
  public ResponseEntity<ApiResponse<RideResponse>> requestRide(
      @AuthenticationPrincipal User currentUser,
      @Valid @RequestBody RideRequest request) {

    RideResponse response = rideService.requestRide(currentUser.getId(), request);
    String message = "ACCEPTED".equals(response.getStatus())
        ? "Ride requested and driver assigned!"
        : "Ride requested. Looking for available drivers...";

    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(message, response));
  }

  /**
   * Get ride details by ID. Only the ride's rider, assigned driver, or an admin
   * may view it.
   * GET /api/rides/{id}
   */
  @GetMapping("/{id}")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<ApiResponse<RideResponse>> getRideById(@PathVariable Long id,
      @AuthenticationPrincipal User currentUser) {
    RideResponse response = rideService.getRideById(id, currentUser);
    return ResponseEntity.ok(ApiResponse.success(response));
  }

  /**
   * Update ride status. Enforces valid state machine transitions.
   *
   * PATCH /api/rides/{id}/status
   * Authorization: Bearer <driver-or-rider-token>
   *
   * Examples:
   * Driver starts ride: { "status": "ONGOING" }
   * Driver completes ride: { "status": "COMPLETED" }
   * Rider cancels ride: { "status": "CANCELLED" }
   */
  @PatchMapping("/{id}/status")
  public ResponseEntity<ApiResponse<RideResponse>> updateRideStatus(
      @PathVariable Long id,
      @AuthenticationPrincipal User currentUser,
      @Valid @RequestBody RideStatusUpdateRequest request) {

    RideResponse response = rideService.updateRideStatus(id, currentUser.getId(), request);
    return ResponseEntity.ok(ApiResponse.success(
        "Ride status updated to " + response.getStatus(), response));
  }

  /**
   * Manually trigger driver matching for a REQUESTED ride.
   * Use this for polling — call every few seconds if driver not yet matched.
   *
   * POST /api/rides/{id}/match
   */
  @PostMapping("/{id}/match")
  @PreAuthorize("hasRole('RIDER') or hasRole('ADMIN')")
  public ResponseEntity<ApiResponse<RideResponse>> triggerMatching(@PathVariable Long id,
      @AuthenticationPrincipal User currentUser) {
    RideResponse response = rideService.attemptRideMatch(id, currentUser);
    return ResponseEntity.ok(ApiResponse.success(
        "ACCEPTED".equals(response.getStatus())
            ? "Driver matched successfully!"
            : "No drivers available yet. Please try again.",
        response));
  }

  /**
   * Get ride history for the authenticated rider.
   * GET /api/rides/history/rider
   */
  @GetMapping("/history/rider")
  @PreAuthorize("hasRole('RIDER')")
  public ResponseEntity<ApiResponse<List<RideResponse>>> getRiderHistory(
      @AuthenticationPrincipal User currentUser) {

    List<RideResponse> history = rideService.getRiderHistory(currentUser.getId());
    return ResponseEntity.ok(ApiResponse.success(
        "Found " + history.size() + " ride(s)", history));
  }

  /**
   * Rate the driver after a completed ride (rider only).
   * POST /api/rides/{id}/rate
   */
  @PostMapping("/{id}/rate")
  @PreAuthorize("hasRole('RIDER')")
  public ResponseEntity<ApiResponse<RideResponse>> rateRide(
      @PathVariable Long id,
      @AuthenticationPrincipal User currentUser,
      @Valid @RequestBody RatingRequest request) {

    RideResponse response = rideService.rateRide(id, currentUser.getId(), request.getStars());
    return ResponseEntity.ok(ApiResponse.success("Rating submitted", response));
  }

  /**
   * Get ride history for a specific driver.
   * GET /api/rides/history/driver/{driverId}
   */
  @GetMapping("/history/driver/{driverId}")
  @PreAuthorize("hasRole('DRIVER') or hasRole('ADMIN')")
  public ResponseEntity<ApiResponse<List<RideResponse>>> getDriverHistory(
      @PathVariable Long driverId,
      @AuthenticationPrincipal User currentUser) {

    List<RideResponse> history = rideService.getDriverHistory(driverId, currentUser);
    return ResponseEntity.ok(ApiResponse.success(
        "Found " + history.size() + " ride(s)", history));
  }
}
