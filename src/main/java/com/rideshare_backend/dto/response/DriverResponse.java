package com.rideshare_backend.dto.response;

import java.time.LocalDateTime;

import com.rideshare_backend.entity.Driver;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Driver profile response — never expose sensitive DB IDs unnecessarily.
 **/

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DriverResponse {
  private Long driverId;
  private Long userId;
  private String fullName;
  private String email;
  private String phone;
  private String vehicleModel;
  private String vehiclePlate;
  private String vehicleColor;
  private String licenseNumber;
  private boolean available;
  private Double currentLatitude;
  private Double currentLongitude;
  private Double rating;
  private Integer totalRides;
  private LocalDateTime createdAt;

  public static DriverResponse from(Driver driver) {
    return DriverResponse.builder()
        .driverId(driver.getId())
        .userId(driver.getUser().getId())
        .fullName(driver.getUser().getFullName())
        .email(driver.getUser().getEmail())
        .phone(driver.getUser().getPhone())
        .vehicleModel(driver.getVehicleModel())
        .vehiclePlate(driver.getVehiclePlate())
        .vehicleColor(driver.getVehicleColor())
        .licenseNumber(driver.getLicenseNumber())
        .available(driver.isAvailable())
        .currentLatitude(driver.getCurrentLatitude())
        .currentLongitude(driver.getCurrentLongitude())
        .rating(driver.getRating())
        .totalRides(driver.getTotalRides())
        .createdAt(driver.getCreatedAt())
        .build();

  }
}
