package com.rideshare_backend.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rideshare_backend.dto.request.RideRequest;
import com.rideshare_backend.dto.request.RideStatusUpdateRequest;
import com.rideshare_backend.dto.response.RideResponse;
import com.rideshare_backend.entity.User;
import com.rideshare_backend.entity.Driver;
import com.rideshare_backend.entity.Ride;
import com.rideshare_backend.entity.Ride.RideStatus;
import com.rideshare_backend.exception.InvalidOperationException;
import com.rideshare_backend.exception.ResourceNotFoundException;
import com.rideshare_backend.exception.UnauthorizedAccessException;
import com.rideshare_backend.repository.DriverRepository;
import com.rideshare_backend.repository.RideRepository;
import com.rideshare_backend.repository.UserRepository;

/**
 * RideService - Core business logic for ride lifecycle management.
 *
 * Key modules:
 * 1. Ride Request: validate, calculate distance, persist
 * 2. Ride Matching: Haversine-based nearest driver algorithm
 * 3. Status Updates: enforce valid state transitions
 **/

@Service
public class RideServiceImpl {

  // fare configuration constants (easily configurable)
  private static final double BASE_FARE = 100.00; // fixed base charge in NPR

  // fare configuration constants (easily configurable)
  private static final double PER_KM_RATE = 50.00; // NPR per kilometer

  // fare configuration constants (easily configurable)
  private static final double EARTH_RADIUS_KM = 6371.0; // Earth's radius for Haversine

  private final RideRepository rideRepository;
  private final UserRepository userRepository;
  private final DriverRepository driverRepository;

  public RideServiceImpl(RideRepository rideRepository, UserRepository userRepository,
      DriverRepository driverRepository) {
    this.rideRepository = rideRepository;
    this.userRepository = userRepository;
    this.driverRepository = driverRepository;
  }

  // MODULE 1: Ride Request

  /**
   * Create a new ride request.
   * Validates the rider doesn't already have an active ride.
   * Calculates distance and stores ride with REQUESTED status.
   **/
  @Transactional
  public RideResponse requestRide(Long riderId, RideRequest request) {
    User rider = userRepository.findById(riderId)
        .orElseThrow(() -> new ResourceNotFoundException("Rider not found: " + riderId));

    // prevent duplicate active rides for the same rider
    List<RideStatus> activeStatuses = List.of(RideStatus.REQUESTED, RideStatus.ACCEPTED, RideStatus.ONGOING);

    rideRepository.findByRiderAndStatusIn(rider, activeStatuses).ifPresent(r -> {
      throw new InvalidOperationException("You already have an active ride (ID: " + r.getId() + "). "
          + "Complete or cancel it before requesting a new one.");
    });

    // Calculate straight-line distance (Haversine)
    double distanceKm = calculateDistance(request.getPickupLatitude(), request.getPickupLongitude(),
        request.getDropLatitude(), request.getDropLongitude());

    Ride ride = Ride.builder()
        .rider(rider)
        .pickupLatitude(request.getPickupLatitude())
        .pickupLongitude(request.getPickupLongitude())
        .pickupAddress(request.getPickupAddress())
        .dropLatitude(request.getDropLatitude())
        .dropLongitude(request.getDropLongitude())
        .dropAddress(request.getDropAddress())
        .distanceKm(Math.round(distanceKm * 100.0) / 100.0) // round to 2 decimal places
        .status(RideStatus.REQUESTED)
        .build();

    Ride savedRide = rideRepository.save(ride);

    // immediately attempt to match a driver
    return matchAndAssignDriver(savedRide);
  }

  // MODULE 2: Ride Matching Algorithm

  /**
   * Matching Algorithm using Haversine distance.
   *
   * Strategy:
   * 1. Query DB for nearest available driver using SQL Haversine formula
   * 2. Mark driver as unavailable (prevent double-booking)
   * 3. Update ride status to ACCEPTED
   *
   * If no driver is available, ride remains REQUESTED (can be polled/retried).
   */

  @Transactional
  public RideResponse matchAndAssignDriver(Ride ride) {
    // use PostgreSQL Haversine query to find geographically closest driver
    Optional<Driver> nearestDriver = driverRepository.findNearestAvailableDriver(ride.getPickupLatitude(),
        ride.getPickupLongitude());

    if (nearestDriver.isEmpty()) {
      // no available drivers - return ride in REQUESTED state
      // client should poll or retry
      RideResponse response = RideResponse.from(ride);
      response.setEstimatedFare(calculateFare(ride.getDistanceKm()));
      return response;
    }

    Driver driver = nearestDriver.get();

    // Mark driver unavailable to prevent concurrent assignments
    driver.setAvailable(false);
    driverRepository.save(driver);

    // assign driver and update status
    ride.setDriver(driver);
    ride.setStatus(RideStatus.ACCEPTED);
    ride.setAcceptedAt(LocalDateTime.now());

    Ride updated = rideRepository.save(ride);

    RideResponse response = RideResponse.from(updated);
    response.setEstimatedFare(calculateFare(updated.getDistanceKm()));
    return response;
  }

  /**
   * Manually trigger matching for a REQUESTED ride (for polling scenario).
   * Only the ride's own rider or an admin may trigger it.
   **/
  @Transactional
  public RideResponse attemptRideMatch(Long rideId, User requester) {
    Ride ride = getRideEntityById(rideId);
    assertOwnsRide(ride, requester);

    if (ride.getStatus() != RideStatus.REQUESTED) {
      throw new InvalidOperationException("Ride is not in REQUESTED state.Current: " + ride.getStatus());
    }

    return matchAndAssignDriver(ride);
  }

  // MODULE 3: Status Updates
  /**
   * Update ride status with validation of allowed transitions.
   *
   * Allowed transitions:
   * REQUESTED -> ACCEPTED (system/driver)
   * ACCEPTED -> ONGOING (driver — when they pick up the rider)
   * ONGOING -> COMPLETED (driver — when they reach destination)
   * REQUESTED -> CANCELLED (rider or driver)
   * ACCEPTED -> CANCELLED (rider or driver)
   *
   * @param requesterId The user making the update (for authorization check)
   */

  @Transactional
  public RideResponse updateRideStatus(Long rideId, Long requesterId, RideStatusUpdateRequest request) {
    Ride ride = getRideEntityById(rideId);
    User requester = userRepository.findById(requesterId)
        .orElseThrow(() -> new ResourceNotFoundException("User not found: " + requesterId));

    RideStatus currentStatus = ride.getStatus();
    RideStatus newStatus = request.getStatus();

    // Authorization: only the rider or assigned driver can update
    boolean isRider = ride.getRider().getId().equals(requesterId);
    boolean isDriver = ride.getDriver() != null && ride.getDriver().getUser().getId().equals(requesterId);
    boolean isAdmin = requester.getRole() == User.Role.ADMIN;

    if (!isRider && !isDriver && !isAdmin) {
      throw new UnauthorizedAccessException("You are not authorized to update this ride");
    }

    // validate the state transition
    validateStatusTransition(currentStatus, newStatus, isRider, isDriver);

    // apply the transition and set appropriate timestamp
    ride.setStatus(newStatus);
    switch (newStatus) {
      case ACCEPTED -> ride.setAcceptedAt(LocalDateTime.now());
      case ONGOING -> ride.setStartedAt(LocalDateTime.now());
      case COMPLETED -> {
        ride.setCompletedAt(LocalDateTime.now());
        // re-enable driver when ride completes
        if (ride.getDriver() != null) {
          Driver driver = ride.getDriver();
          driver.setAvailable(true);
          driver.setTotalRides(driver.getTotalRides() + 1);
          driverRepository.save(driver);
        }
      }
      case CANCELLED -> {
        ride.setCancelledAt(LocalDateTime.now());
        // re-enable driver on ride cancellation
        if (ride.getDriver() != null) {
          Driver driver = ride.getDriver();
          driver.setAvailable(true);
          driverRepository.save(driver);
        }
      }
    }

    return RideResponse.from(rideRepository.save(ride));
  }

  /**
   * Enforce valid state machine transitions.
   * Invalid transitions throw InvalidOperationException.
   */
  private void validateStatusTransition(RideStatus from, RideStatus to, boolean isRider, boolean isDriver) {
    boolean valid = switch (from) {
      case REQUESTED -> to == RideStatus.ACCEPTED || to == RideStatus.CANCELLED;
      case ACCEPTED -> to == RideStatus.ONGOING || to == RideStatus.CANCELLED;
      case ONGOING -> to == RideStatus.COMPLETED;
      // terminal states - no further transitions
      case COMPLETED, CANCELLED -> false;
    };

    if (!valid) {
      throw new InvalidOperationException(String.format("Cannot transition ride from %s to %s", from, to));
    }

    // only driver can accept a ride (REQUESTED -> ACCEPTED)
    if (to == RideStatus.ACCEPTED && !isDriver) {
      throw new UnauthorizedAccessException("Only the assigned driver can accept the ride");
    }

    // only driver can start a ride (ACCEPTED -> ONGOING)
    if (to == RideStatus.ONGOING && !isDriver) {
      throw new UnauthorizedAccessException("Only the assigned driver can start the ride");
    }

    // only driver can complete a ride
    if (to == RideStatus.COMPLETED && !isDriver) {
      throw new UnauthorizedAccessException("Only the assigned driver can complete the ride");
    }

  }

  /**
   * Allow a ride's rider, its assigned driver, or an admin to access it.
   */
  private void assertOwnsRide(Ride ride, User requester) {
    boolean isRider = ride.getRider().getId().equals(requester.getId());
    boolean isDriver = ride.getDriver() != null && ride.getDriver().getUser().getId().equals(requester.getId());
    boolean isAdmin = requester.getRole() == User.Role.ADMIN;
    if (!isRider && !isDriver && !isAdmin) {
      throw new UnauthorizedAccessException("You are not authorized to access this ride");
    }
  }

  // Query Methods

  @Transactional(readOnly = true)
  public RideResponse getRideById(Long rideId, User requester) {
    Ride ride = getRideEntityById(rideId);
    assertOwnsRide(ride, requester);
    RideResponse response = RideResponse.from(ride);
    response.setEstimatedFare(calculateFare(ride.getDistanceKm()));
    return response;
  }

  @Transactional(readOnly = true)
  public List<RideResponse> getRiderHistory(Long riderId) {
    User rider = userRepository.findById(riderId)
        .orElseThrow(() -> new ResourceNotFoundException("Rider not found: " + riderId));
    return rideRepository.findByRiderOrderByRequestedAtDesc(rider).stream().map(RideResponse::from)
        .collect(Collectors.toList());
  }

  @Transactional(readOnly = true)
  public List<RideResponse> getDriverHistory(Long driverId, User requester) {
    Driver driver = driverRepository.findById(driverId)
        .orElseThrow(() -> new ResourceNotFoundException("Driver not found: " + driverId));
    if (!driver.getUser().getId().equals(requester.getId()) && requester.getRole() != User.Role.ADMIN) {
      throw new UnauthorizedAccessException("You can only view your own ride history");
    }
    return rideRepository.findByDriverOrderByRequestedAtDesc(driver).stream().map(RideResponse::from)
        .collect(Collectors.toList());
  }

  // Utility / Helper Methods

  /**
   * Record a rider's rating for the driver after a completed ride.
   * Updates the driver's rolling-average rating. Only the ride's own rider may
   * rate, and only once the ride is COMPLETED.
   */
  @Transactional
  public RideResponse rateRide(Long rideId, Long riderId, int stars) {
    Ride ride = getRideEntityById(rideId);

    if (!ride.getRider().getId().equals(riderId)) {
      throw new UnauthorizedAccessException("You can only rate your own rides");
    }
    if (ride.getStatus() != RideStatus.COMPLETED) {
      throw new InvalidOperationException("You can only rate a completed ride");
    }
    Driver driver = ride.getDriver();
    if (driver == null) {
      throw new InvalidOperationException("This ride has no assigned driver to rate");
    }

    // Rolling average: totalRides counts completed rides (incl. this one),
    // so ratings received so far = totalRides - 1.
    int ratingsSoFar = (driver.getTotalRides() != null ? driver.getTotalRides() : 1) - 1;
    BigDecimal oldRating = BigDecimal.valueOf(driver.getRating() != null ? driver.getRating() : 5.0);
    BigDecimal newRating;
    if (ratingsSoFar <= 0) {
      newRating = BigDecimal.valueOf(stars);
    } else {
      newRating = oldRating.multiply(BigDecimal.valueOf(ratingsSoFar))
          .add(BigDecimal.valueOf(stars))
          .divide(BigDecimal.valueOf(ratingsSoFar + 1), 2, RoundingMode.HALF_UP);
    }
    driver.setRating(newRating.doubleValue());
    driverRepository.save(driver);

    return RideResponse.from(ride);
  }

  // retrieve Ride entity or throw 404
  private Ride getRideEntityById(Long rideId) {
    return rideRepository.findById(rideId)
        .orElseThrow(() -> new ResourceNotFoundException(("Ride not found: " +
            rideId)));
  }

  /**
   * Haversine Formula — calculates the great-circle distance
   * between two GPS coordinates.
   *
   * Formula:
   * a = sin(deltaLat / 2)^2
   * + cos(lat1) * cos(lat2)
   * * sin(deltaLon / 2)^2
   *
   * c = 2 * atan2(sqrt(a), sqrt(1 - a))
   *
   * distance = R * c
   *
   * Where:
   * - deltaLat = lat2 - lat1
   * - deltaLon = lon2 - lon1
   * - R = Earth radius (6371 km)
   *
   * @return distance in kilometers
   **/
  public double calculateDistance(double lat1, double lon1, double lat2, double lon2) {
    double dLat = Math.toRadians(lat2 - lat1);
    double dLon = Math.toRadians(lon2 - lon1);

    double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
        + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
            * Math.sin(dLon / 2) * Math.sin(dLon / 2);

    double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    return EARTH_RADIUS_KM * c;
  }

  /**
   * Calculate fare: Base fare + (distance x per-km rate)
   * Returns 0 if distance is null (not yet calculated).
   */
  public double calculateFare(Double distanceKm) {
    if (distanceKm == null)
      return 0.0;
    double fare = BASE_FARE + (distanceKm * PER_KM_RATE);
    return Math.round(fare * 100.0) / 100.0; // Round to paisa
  }

}