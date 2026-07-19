package com.rideshare_backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class DriverRegistrationRequest {

  @NotBlank(message = "Vehicle model is required")
  private String vehicleModel;

  @NotBlank(message = "Vehicle plate is required")
  private String vehiclePlate;

  @NotBlank(message = "Vehicle color is required")
  private String vehicleColor;

  @NotBlank(message = "License number is required")
  private String licenseNumber;
}
