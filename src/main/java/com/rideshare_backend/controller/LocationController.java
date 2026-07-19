package com.rideshare_backend.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.rideshare_backend.dto.request.LocationUpdateRequest;
import com.rideshare_backend.dto.response.ApiResponse;
import com.rideshare_backend.entity.User;
import com.rideshare_backend.service.impl.LocationServiceImpl;

import jakarta.validation.Valid;

/**
 * LocationController - REST endpoints for location tracking.
 *
 * Primary tracking: WebSocket (see LocationWebSocketHandler)
 * Fallback (REST polling): these endpoints
 *
 * POST /api/location/update — Driver pushes location via REST
 * GET /api/location/ride/{rideId}/driver — Rider polls for driver location
 */

@RestController
@RequestMapping("/api/location")
public class LocationController {

  private final LocationServiceImpl locationService;

  public LocationController(LocationServiceImpl locationService) {
    this.locationService = locationService;
  }

  /**
   * Driver sends location update via REST (WebSocket fallback).
   *
   * Request:
   * POST /api/location/update
   * Authorization: Bearer <driver-token>
   * {
   * "latitude": 27.7050,
   * "longitude": 85.3140,
   * "rideId": 42 ← optional, omit if not on active ride
   * }
   *
   * Note: Include rideId to trigger real-time broadcast to rider.
   * Without rideId, only the driver's stored location is updated.
   */

  @PostMapping("/update")
  @PreAuthorize("hasRole('DRIVER')")
  public ResponseEntity<ApiResponse<Void>> updateLocation(@AuthenticationPrincipal User currentUser,
      @Valid @RequestBody LocationUpdateRequest request, @RequestParam(required = false) Long rideId) {
    locationService.updateDriverLocation(currentUser.getId(), request.getLatitude(), request.getLongitude(), rideId);

    return ResponseEntity.ok(ApiResponse.success("Location updated", null));
  }

  /**
   * Rider polls for driver's current location.
   *
   * Response:
   * GET /api/location/ride/42/driver
   * {
   * "driverId": 3,
   * "driverName": "Ram Bahadur",
   * "latitude": 27.7050,
   * "longitude": 85.3140,
   * "lastUpdated": "2024-03-15T14:32:10",
   * "rideStatus": "ACCEPTED",
   * "vehicleModel": "Toyota Prius",
   * "vehiclePlate": "BA-1-PA-5678",
   * "vehicleColor": "White"
   * }
   *
   * Poll this endpoint every 3–5 seconds as a WebSocket alternative.
   */

  @GetMapping("/ride/{rideId}/driver")
  @PreAuthorize("hasRole('RIDER')")
  public ResponseEntity<ApiResponse<Map<String, Object>>> getDriverLocation(@PathVariable Long rideId,
      @AuthenticationPrincipal User currentUser) {
    Map<String, Object> location = locationService.getDriverLocationForRide(rideId, currentUser.getId());

    return ResponseEntity.ok(ApiResponse.success("Driver location retrieved", location));
  }
}
