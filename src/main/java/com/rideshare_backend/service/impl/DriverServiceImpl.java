package com.rideshare_backend.service.impl;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rideshare_backend.dto.request.AvailabilityRequest;
import com.rideshare_backend.dto.request.DriverRegistrationRequest;
import com.rideshare_backend.dto.response.DriverResponse;
import com.rideshare_backend.entity.Driver;
import com.rideshare_backend.entity.User;
import com.rideshare_backend.exception.InvalidOperationException;
import com.rideshare_backend.exception.ResourceAlreadyExistsException;
import com.rideshare_backend.exception.ResourceNotFoundException;
import com.rideshare_backend.exception.UnauthorizedAccessException;
import com.rideshare_backend.repository.DriverRepository;
import com.rideshare_backend.repository.UserRepository;

/**
 * DriverService - Handles driver onboarding and availability management.
 *
 * Key business rules:
 * - Only users with DRIVER role can create a driver profile
 * - Each user can have only one driver profile
 * - Location is updated when driver goes online (optional)
 **/

@Service
public class DriverServiceImpl {

  private final DriverRepository driverRepository;
  private final UserRepository userRepository;

  public DriverServiceImpl(DriverRepository driverRepository, UserRepository userRepository) {
    this.driverRepository = driverRepository;
    this.userRepository = userRepository;
  }

  /**
   * Create a driver profile for a user with DRIVER role.
   **/
  @Transactional
  public DriverResponse registerDriver(Long userId, DriverRegistrationRequest request) {
    User user = userRepository.findById(userId)
        .orElseThrow(() -> new ResourceNotFoundException("Iser not found: " + userId));

    // Only DRIVER role users can create driver profiles
    if (user.getRole() != User.Role.DRIVER) {
      throw new UnauthorizedAccessException("Only users with DRIVER role can register as a driver");
    }

    // prevend duplciate driver profiles
    if (driverRepository.findByUser(user).isPresent()) {
      throw new ResourceAlreadyExistsException("Driver profiles already exists for this user");
    }

    // check license uniqueness
    if (driverRepository.findByLicenseNumber(request.getLicenseNumber()).isPresent()) {
      throw new ResourceAlreadyExistsException("License number already registered: " + request.getLicenseNumber());
    }

    Driver driver = Driver.builder()
        .user(user)
        .vehicleModel(request.getVehicleModel())
        .vehiclePlate(request.getVehiclePlate().toUpperCase())
        .vehicleColor(request.getVehicleColor())
        .licenseNumber(request.getLicenseNumber().toUpperCase())
        .available(false) // Starts as offline until they explicitly go online
        .rating(5.0)
        .totalRides(0)
        .build();

    return DriverResponse.from(driverRepository.save(driver));
  }

  /**
   * Toggle driver availability (online/offline).
   * Location update is optional — drivers can provide their current location when
   * going online.
   **/
  @Transactional
  public DriverResponse toggleAvailability(Long userId, AvailabilityRequest request) {
    Driver driver = driverRepository.findByUserId(userId)
        .orElseThrow(() -> new ResourceNotFoundException("Driver profile not found for user: " + userId));

    // Going online requires a known location, otherwise the matching query
    // (which filters on current_latitude/longitude) can never find this driver.
    if (request.getAvailable()) {
      boolean hasLocation = (request.getLatitude() != null && request.getLongitude() != null)
          || (driver.getCurrentLatitude() != null && driver.getCurrentLongitude() != null);
      if (!hasLocation) {
        throw new InvalidOperationException(
            "Location is required to go online so nearby riders can be matched to you");
      }
    }

    driver.setAvailable(request.getAvailable());

    // update location if provided (typically when going online)
    if (request.getLatitude() != null && request.getLongitude() != null) {
      driver.setCurrentLatitude(request.getLatitude());
      driver.setCurrentLongitude(request.getLongitude());
      driver.setLastlocationUpdate(LocalDateTime.now());
    }

    return DriverResponse.from(driverRepository.save(driver));
  }

  /**
   * Update driver's current GPS coordinates (called frequently during active
   * rides).
   **/
  @Transactional
  public DriverResponse updateLocation(Long userId, Double latitude, Double longitude) {
    Driver driver = driverRepository.findByUserId(userId)
        .orElseThrow(() -> new ResourceNotFoundException("Driver profile not found for user: " + userId));

    driver.setCurrentLatitude(latitude);
    driver.setCurrentLongitude(longitude);
    driver.setLastlocationUpdate(LocalDateTime.now());

    return DriverResponse.from(driverRepository.save(driver));
  }

  // get driver profile by user ID
  @Transactional(readOnly = true)
  public DriverResponse getDriverByUserId(Long userId) {
    Driver driver = driverRepository.findByUserId(userId)
        .orElseThrow(() -> new ResourceNotFoundException("Driver profile not found for user: " + userId));
    return DriverResponse.from(driver);
  }

  // get driver profile by driver ID (own profile or admin only — avoids PII leak)
  @Transactional
  public DriverResponse getDriverById(Long driverId, User requester) {
    Driver driver = driverRepository.findById(driverId)
        .orElseThrow(() -> new ResourceNotFoundException("Driver not found: " + driverId));
    if (!driver.getUser().getId().equals(requester.getId()) && requester.getRole() != User.Role.ADMIN) {
      throw new UnauthorizedAccessException("You can only view your own driver profile");
    }
    return DriverResponse.from(driver);
  }

  // get all currently available drivers
  @Transactional(readOnly = true)
  public List<DriverResponse> getAvailableDrivers() {
    return driverRepository.findByAvailableTrue()
        .stream()
        .map(DriverResponse::from)
        .collect(Collectors.toList());
  }
}
