package com.rideshare_backend.service.impl;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rideshare_backend.entity.Driver;
import com.rideshare_backend.entity.Ride;
import com.rideshare_backend.entity.Ride.RideStatus;
import com.rideshare_backend.exception.InvalidOperationException;
import com.rideshare_backend.exception.ResourceNotFoundException;
import com.rideshare_backend.exception.UnauthorizedAccessException;
import com.rideshare_backend.repository.DriverRepository;
import com.rideshare_backend.repository.RideRepository;

/**
 * LocationService - Real-time driver location tracking.
 *
 * Architecture:
 * - Driver sends location updates via WebSocket or REST polling
 * - Server persists latest location to DB
 * - Server broadcasts update to rider via STOMP topic
 *
 * WebSocket flow:
 * Driver -> SEND /app/location.update -> Server -> BROADCAST
 * /topic/ride/{rideId}/location -> Rider
 *
 * REST polling fallback:
 * Driver -> POST /api/location/update
 * Rider -> GET /api/rides/{id}/driver-location (polls every N seconds)
 */
@Service
public class LocationServiceImpl {

  private final DriverRepository driverRepository;
  private final RideRepository rideRepository;
  private final SimpMessagingTemplate messagingTemplate;

  public LocationServiceImpl(DriverRepository driverRepository, RideRepository rideRepository,
      SimpMessagingTemplate messagingTemplate) {
    this.driverRepository = driverRepository;
    this.rideRepository = rideRepository;
    this.messagingTemplate = messagingTemplate;
  }

  /**
   * Update driver location and broadcast to subscribed riders.
   *
   * Called either by:
   * - WebSocket message handler (LocationWebSocketHandler)
   * - REST endpoint for polling clients
   *
   * @param driverUserId The user ID of the driver sending location
   * @param latitude     New latitude
   * @param longitude    New longitude
   * @param rideId       Active ride ID (null if not on a ride — just updating
   *                     availability location)
   */
  @Transactional
  public void updateDriverLocation(Long driverUserId, Double latitude, Double longitude, Long rideId) {
    Driver driver = driverRepository.findByUserId(driverUserId)
        .orElseThrow(() -> new ResourceNotFoundException("Driver profile not found for user: " + driverUserId));

    // persisit latest coordinates to DB
    driver.setCurrentLatitude(latitude);
    driver.setCurrentLongitude(longitude);
    driver.setLastlocationUpdate(LocalDateTime.now());
    driverRepository.save(driver);

    // if a rideId is provided, broadcast to the rider on that ride
    if (rideId != null) {
      broadcastLocationToRider(driver, rideId, latitude, longitude);
    }
  }

  /**
   * Push location update to the rider via WebSocket STOMP topic.
   * Rider subscribes to /topic/ride/{rideId}/location.
   */

  private void broadcastLocationToRider(Driver driver, Long rideId, Double latitude, Double longitude) {
    Ride ride = rideRepository.findById(rideId).orElse(null);

    // only broadcast during ACCEPTED or ONGOING rides
    if (ride == null || (ride.getStatus() != RideStatus.ACCEPTED && ride.getStatus() != RideStatus.ONGOING)) {
      return;
    }

    Map<String, Object> locationUpdate = new HashMap<>();
    locationUpdate.put("driverId", driver.getId());
    locationUpdate.put("driverName", driver.getUser().getFullName());
    locationUpdate.put("latitude", latitude);
    locationUpdate.put("longitude", longitude);
    locationUpdate.put("timestamp", LocalDateTime.now().toString());
    locationUpdate.put("rideStatus", ride.getStatus().name());
    locationUpdate.put("vehicleModel", driver.getVehicleModel());
    locationUpdate.put("vehiclePlate", driver.getVehiclePlate());
    locationUpdate.put("vehicleColor", driver.getVehicleColor());

    // broadcast to topic - all riders subscribed to this ride get the update
    messagingTemplate.convertAndSend("/topic/ride/" + rideId + "/location", locationUpdate);

  }

  /**
   * REST polling endpoint — rider fetches driver's latest known location.
   * Used as fallback when WebSocket is unavailable.
   */

  @Transactional(readOnly = true)
  public Map<String, Object> getDriverLocationForRide(Long rideId, Long requesterId) {
    Ride ride = rideRepository.findById(rideId)
        .orElseThrow(() -> new ResourceNotFoundException("Ride not found: " + rideId));

    if (!ride.getRider().getId().equals(requesterId)) {
      throw new UnauthorizedAccessException("You are not authorized to view driver location for this ride");
    }

    if (ride.getDriver() == null) {
      throw new InvalidOperationException("No driver assigned to this ride yet");
    }

    Driver driver = ride.getDriver();

    Map<String, Object> location = new HashMap<>();
    location.put("driverId", driver.getId());
    location.put("driverName", driver.getUser().getFullName());
    location.put("latitude", driver.getCurrentLatitude());
    location.put("longitude", driver.getCurrentLongitude());
    location.put("lastUpdated", driver.getLastlocationUpdate());
    location.put("rideStatus", ride.getStatus().name());
    location.put("vehicleModel", driver.getVehicleModel());
    location.put("vehiclePlate", driver.getVehiclePlate());
    location.put("vehicleColor", driver.getVehicleColor());

    return location;
  }
}
