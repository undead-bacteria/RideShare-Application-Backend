package com.rideshare_backend.dto.response;

import java.time.LocalDateTime;

import com.rideshare_backend.entity.Ride;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Ride details response — includes full lifecycle timestamps.
 */

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RideResponse {

  private Long rideId;

  // Rider info
  private Long riderId;
  private String riderName;

  // Driver info (null until matched)
  private Long driverId;
  private String driverName;
  private String vehiclePlate;
  private String vehicleModel;

  // Locations
  private Double pickupLatitude;
  private Double pickupLongitude;
  private String pickupAddress;
  private Double dropLatitude;
  private Double dropLongitude;
  private String dropAddress;

  private Double distanceKm;
  private Double estimatedFare; // Pre-calculated for rides

  // Status
  private String status;

  // Lifecycle timestamps
  private LocalDateTime requestedAt;
  private LocalDateTime acceptedAt;
  private LocalDateTime startedAt;
  private LocalDateTime completedAt;
  private LocalDateTime cancelledAt;

  public static RideResponse from(Ride ride) {
    RideResponseBuilder builder = RideResponse.builder()
        .rideId(ride.getId())
        .riderId(ride.getRider().getId())
        .riderName(ride.getRider().getFullName())
        .pickupLatitude(ride.getPickupLatitude())
        .pickupLongitude(ride.getPickupLongitude())
        .pickupAddress(ride.getPickupAddress())
        .dropLatitude(ride.getDropLatitude())
        .dropLongitude(ride.getDropLongitude())
        .dropAddress(ride.getDropAddress())
        .distanceKm(ride.getDistanceKm())
        .status(ride.getStatus().name())
        .requestedAt(ride.getRequestedAt())
        .acceptedAt(ride.getAcceptedAt())
        .startedAt(ride.getStartedAt())
        .completedAt(ride.getCompletedAt())
        .cancelledAt(ride.getCancelledAt());

    // Driver info only available after matching
    if (ride.getDriver() != null) {
      builder.driverId(ride.getDriver().getId())
          .driverName(ride.getDriver().getUser().getFullName())
          .vehiclePlate(ride.getDriver().getVehiclePlate())
          .vehicleModel(ride.getDriver().getVehicleModel());
    }

    return builder.build();
  }
}
