package com.rideshare_backend.dto.request;

import com.rideshare_backend.entity.Ride;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RideStatusUpdateRequest {

  @NotNull(message = "Status is required")
  private Ride.RideStatus status;
}
