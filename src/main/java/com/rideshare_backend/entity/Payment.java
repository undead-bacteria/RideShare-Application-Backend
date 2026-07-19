package com.rideshare_backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Payment Entity - Tracks fare and payment status per ride.
 *
 * <p>
 * Fare is calculated based on distance (base fare + per-km rate). Payment is
 * mocked (no real
 * payment gateway integration).
 */
@Entity
@Table(name = "payments")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Payment {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  // one ride -> one payment record
  @OneToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "ride_id", nullable = false, unique = true)
  private Ride ride;

  // calculated fare in local currency (e.g. NPR) — BigDecimal avoids float drift
  @Column(nullable = false, precision = 12, scale = 2)
  private BigDecimal amount;

  // breakdown for transparency
  private BigDecimal baseFare; // fixed base charge
  private BigDecimal distanceFare; // per-km charge
  private Double distanceKm; // distance used in calculation (measurement, not money)

  @Builder.Default
  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private PaymentStatus status = PaymentStatus.PENDING;

  // mock transaction id (would be from payment gateyway in production)
  private String transactionId;

  // payment method (cash, wallet - mocked)
  @Enumerated(EnumType.STRING)
  private PaymentMethod paymentMethod;

  private LocalDateTime createdAt;
  private LocalDateTime processedAt;

  @PrePersist
  protected void onCreate() {
    createdAt = LocalDateTime.now();
    status = PaymentStatus.PENDING;
  }

  /** Payment status values */
  public enum PaymentStatus {
    PENDING, // Payment initiated, not yet processed
    SUCCESS, // Payment successful
    FAILED // Payment failed (retry possible)
  }

  /** Supported payment methods (all mocked) */
  public enum PaymentMethod {
    CASH,
    WALLET,
    CARD
  }
}
