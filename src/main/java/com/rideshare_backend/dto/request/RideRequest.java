package com.rideshare_backend.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RideRequest {

  @NotNull(message = "Pickup latitude is required")
  @DecimalMin(value = "-90.0")
  @DecimalMax(value = "90.0")
  private Double pickupLatitude;

  @NotNull(message = "Pickup longitude is required")
  @DecimalMin(value = "-180.0")
  @DecimalMax(value = "180.0")
  private Double pickupLongitude;

  private String pickupAddress;

  @NotNull(message = "Drop latitude is required")
  @DecimalMin(value = "-90.0")
  @DecimalMax(value = "90.0")
  private Double dropLatitude;

  @NotNull(message = "Drop longitude is required")
  @DecimalMin(value = "-180.0")
  @DecimalMax(value = "180.0")
  private Double dropLongitude;

  private String dropAddress;
}
