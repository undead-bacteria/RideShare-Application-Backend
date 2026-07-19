package com.rideshare_backend.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.rideshare_backend.entity.Payment;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Payment details response.
 **/

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaymentResponse {

  private Long paymentId;
  private Long rideId;
  private BigDecimal amount;
  private BigDecimal baseFare;
  private BigDecimal distanceFare;
  private Double distanceKm;
  private String status;
  private String transactionId;
  private String paymentMethod;
  private LocalDateTime createdAt;
  private LocalDateTime processedAt;

  public static PaymentResponse from(Payment payment) {
    return PaymentResponse.builder()
        .paymentId(payment.getId())
        .rideId(payment.getRide().getId())
        .amount(payment.getAmount())
        .baseFare(payment.getBaseFare())
        .distanceFare(payment.getDistanceFare())
        .distanceKm(payment.getDistanceKm())
        .status(payment.getStatus().name())
        .transactionId(payment.getTransactionId())
        .paymentMethod(payment.getPaymentMethod() != null ? payment.getPaymentMethod().name() : null)
        .createdAt(payment.getCreatedAt())
        .processedAt(payment.getProcessedAt())
        .build();
  }
}
