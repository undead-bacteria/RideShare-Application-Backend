package com.rideshare_backend.dto.request;

import com.rideshare_backend.entity.Payment;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class PaymentRequest {
  
  @NotNull(message = "Ride ID is required")
    private Long rideId;

  @NotNull(message = "Payment method is required")
    private Payment.PaymentMethod paymentMethod;
}
