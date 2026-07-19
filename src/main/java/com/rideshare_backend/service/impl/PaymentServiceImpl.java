package com.rideshare_backend.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.rideshare_backend.dto.request.PaymentRequest;
import com.rideshare_backend.dto.response.PaymentResponse;
import com.rideshare_backend.entity.Payment;
import com.rideshare_backend.entity.Ride;
import com.rideshare_backend.entity.Payment.PaymentStatus;
import com.rideshare_backend.entity.Ride.RideStatus;
import com.rideshare_backend.entity.User;
import com.rideshare_backend.exception.InvalidOperationException;
import com.rideshare_backend.exception.ResourceAlreadyExistsException;
import com.rideshare_backend.exception.ResourceNotFoundException;
import com.rideshare_backend.exception.UnauthorizedAccessException;
import com.rideshare_backend.repository.DriverRepository;
import com.rideshare_backend.repository.PaymentRepository;
import com.rideshare_backend.repository.RideRepository;
import com.rideshare_backend.repository.UserRepository;

/**
 * PaymentService - Mock payment processing for completed rides.
 *
 * Fare Calculation:
 * Total = BASE_FARE (NPR. 100) + (distanceKm × NPR.50/km)
 * Example: 5km ride = 100 + (5 × 50) = 350
 *
 * Mock logic:
 * - Generates a fake transaction ID
 * - Randomly simulates ~90% success rate (configurable)
 * - In future: replacing processPaymentGateway() with Esewa/Khalti SDK
 */

@Service
public class PaymentServiceImpl {

  private static final double BASE_FARE = 100.00; // fixed base charge in NPR

  private static final double PER_KM_RATE = 50.00; // NPR per kilometer

  private static final double SUCCESS_RATE = 0.90; // 90% mock success

  private final PaymentRepository paymentRepository;
  private final RideRepository rideRepository;

  public PaymentServiceImpl(PaymentRepository paymentRepository, RideRepository rideRepository) {
    this.paymentRepository = paymentRepository;
    this.rideRepository = rideRepository;
  }

  /**
   * Initiate payment for a completed ride.
   * Only COMPLETED rides can be charged. Only the ride's rider, assigned driver,
   * or an admin may pay.
   */
  @Transactional
  public PaymentResponse initiatePayment(PaymentRequest request, User requester) {
    Ride ride = rideRepository.findById(request.getRideId())
        .orElseThrow(() -> new ResourceNotFoundException("Ride not found: " + request.getRideId()));

    assertOwnsRide(ride, requester);

    // only allow payment for completed rides
    if (ride.getStatus() != RideStatus.COMPLETED) {
      throw new InvalidOperationException(
          "Payment can only be initiated for COMPLETED rides. " + "Current status: " + ride.getStatus());
    }

    // prevent duplicate payments
    if (paymentRepository.findByRide(ride).isPresent()) {
      throw new ResourceAlreadyExistsException("Payment already processed for ride: " + ride.getId());
    }

    BigDecimal distanceKm = BigDecimal.valueOf(ride.getDistanceKm() != null ? ride.getDistanceKm() : 0.0);
    BigDecimal baseFare = BigDecimal.valueOf(BASE_FARE);
    BigDecimal perKm = BigDecimal.valueOf(PER_KM_RATE);
    BigDecimal distanceFare = distanceKm.multiply(perKm).setScale(2, RoundingMode.HALF_UP);
    BigDecimal totalAmount = baseFare.add(distanceFare).setScale(2, RoundingMode.HALF_UP);

    // create payment record with PENDING status
    Payment payment = Payment.builder()
        .ride(ride)
        .amount(totalAmount)
        .baseFare(baseFare)
        .distanceFare(distanceFare)
        .distanceKm(distanceKm.doubleValue())
        .paymentMethod(request.getPaymentMethod())
        .status(PaymentStatus.PENDING)
        .build();

    Payment saved = paymentRepository.save(payment);

    // process via mock gateway (replace with real SDK in future)
    return processPaymentGateway(saved);
  }

  /**
   * Mock payment gateway — simulates success/failure.
   *
   * Future replacement:
   * Esewa
   * Khalti
   */
  @Transactional
  public PaymentResponse processPaymentGateway(Payment payment) {
    boolean isSuccess = Math.random() < SUCCESS_RATE;
    payment.setProcessedAt(LocalDateTime.now());

    if (isSuccess) {
      // generate a mock transaction ID (UUID-based like real gateways)
      payment.setTransactionId("TXN-" + UUID.randomUUID().toString().toUpperCase()
          .replace("-", "")
          .substring(0, 16));
      payment.setStatus(PaymentStatus.SUCCESS);
    } else {
      payment.setTransactionId(null);
      payment.setStatus(PaymentStatus.FAILED);
    }

    return PaymentResponse.from(paymentRepository.save(payment));
  }

  /**
   * Retry a failed payment.
   */
  @Transactional
  public PaymentResponse retryPayment(Long paymentId) {
    Payment payment = paymentRepository.findById(paymentId)
        .orElseThrow(() -> new ResourceNotFoundException("Payment not found: " + paymentId));

    if (payment.getStatus() != PaymentStatus.FAILED) {
      throw new InvalidOperationException("Only FAILED payments can be retried. Current: " + payment.getStatus());
    }

    // reset status and try again
    payment.setStatus(PaymentStatus.PENDING);
    payment.setTransactionId(null);
    payment.setProcessedAt(null);
    paymentRepository.save(payment);

    return processPaymentGateway(payment);
  }

  /**
   * Get payment details for a ride. Only the ride's rider, assigned driver, or
   * an admin may view it.
   */
  @Transactional(readOnly = true)
  public PaymentResponse getPaymentByRideId(Long rideId, User requester) {
    Ride ride = rideRepository.findById(rideId)
        .orElseThrow(() -> new ResourceNotFoundException("Ride not found: " + rideId));

    assertOwnsRide(ride, requester);

    Payment payment = paymentRepository.findByRide(ride)
        .orElseThrow(() -> new ResourceNotFoundException("No payment found for ride: " + rideId));

    return PaymentResponse.from(payment);
  }

  /**
   * Calculate and preview fare before payment is initiated.
   * Useful for showing riders the estimated cost on the ride screen.
   * Only the ride's rider, assigned driver, or an admin may view it.
   */
  @Transactional(readOnly = true)
  public PaymentResponse getFareEstimate(Long rideId, User requester) {
    Ride ride = rideRepository.findById(rideId)
        .orElseThrow(() -> new ResourceNotFoundException("Ride not found: " + rideId));

    assertOwnsRide(ride, requester);

    BigDecimal distanceKm = BigDecimal.valueOf(ride.getDistanceKm() != null ? ride.getDistanceKm() : 0.0);
    BigDecimal baseFare = BigDecimal.valueOf(BASE_FARE);
    BigDecimal perKm = BigDecimal.valueOf(PER_KM_RATE);
    BigDecimal distanceFare = distanceKm.multiply(perKm).setScale(2, RoundingMode.HALF_UP);
    BigDecimal totalAmount = baseFare.add(distanceFare).setScale(2, RoundingMode.HALF_UP);

    // return a preview object (not persisted)
    return PaymentResponse.builder()
        .rideId(rideId)
        .amount(totalAmount)
        .baseFare(baseFare)
        .distanceFare(distanceFare)
        .distanceKm(distanceKm.doubleValue())
        .status("ESTIMATED")
        .build();
  }

  /**
   * Allow a ride's rider, its assigned driver, or an admin to access its payment.
   */
  private void assertOwnsRide(Ride ride, User requester) {
    boolean isRider = ride.getRider() != null && ride.getRider().getId().equals(requester.getId());
    boolean isDriver = ride.getDriver() != null && ride.getDriver().getUser().getId().equals(requester.getId());
    boolean isAdmin = requester.getRole() == User.Role.ADMIN;
    if (!isRider && !isDriver && !isAdmin) {
      throw new UnauthorizedAccessException("You are not authorized to access this ride's payment");
    }
  }
}
