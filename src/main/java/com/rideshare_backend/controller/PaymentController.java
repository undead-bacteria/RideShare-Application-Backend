package com.rideshare_backend.controller;

import com.rideshare_backend.dto.request.PaymentRequest;
import com.rideshare_backend.dto.response.ApiResponse;
import com.rideshare_backend.dto.response.PaymentResponse;
import com.rideshare_backend.entity.User;
import com.rideshare_backend.service.impl.PaymentServiceImpl;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * PaymentController - Mock payment processing endpoints.
 *
 * POST /api/payments/initiate — Initiate payment for a completed ride
 * POST /api/payments/{id}/retry — Retry a failed payment
 * GET /api/payments/ride/{rideId} — Get payment details for a ride
 * GET /api/payments/estimate/{rideId} — Get fare estimate (no payment
 * initiated)
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

  private final PaymentServiceImpl paymentService;

  public PaymentController(PaymentServiceImpl paymentService) {
    this.paymentService = paymentService;
  }

  /**
   * Initiate payment for a completed ride.
   *
   * Request:
   * POST /api/payments/initiate
   * Authorization: Bearer <token>
   * {
   * "rideId": 42,
   * "paymentMethod": "CARD"
   * }
   *
   * Response 201 (success):
   * {
   * "paymentId": 7,
   * "rideId": 42,
   * "amount": 13.71,
   * "baseFare": 2.50,
   * "distanceFare": 11.21,
   * "distanceKm": 9.34,
   * "status": "SUCCESS",
   * "transactionId": "TXN-A1B2C3D4E5F6G7H8",
   * "paymentMethod": "CARD"
   * }
   *
   * Response 201 (failed — 10% mock failure rate):
   * { "status": "FAILED", "transactionId": null }
   */
  @PostMapping("/initiate")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<ApiResponse<PaymentResponse>> initiatePayment(
      @Valid @RequestBody PaymentRequest request,
      @AuthenticationPrincipal User currentUser) {

    PaymentResponse response = paymentService.initiatePayment(request, currentUser);
    String message = "SUCCESS".equals(response.getStatus())
        ? "Payment successful! Transaction ID: " + response.getTransactionId()
        : "Payment failed. Please retry.";

    return ResponseEntity.status(HttpStatus.CREATED)
        .body(ApiResponse.success(message, response));
  }

  /**
   * Retry a failed payment.
   * POST /api/payments/{id}/retry
   */
  @PostMapping("/{id}/retry")
  public ResponseEntity<ApiResponse<PaymentResponse>> retryPayment(@PathVariable Long id) {
    PaymentResponse response = paymentService.retryPayment(id);
    String message = "SUCCESS".equals(response.getStatus())
        ? "Payment retry successful!"
        : "Payment retry failed. Please try again.";
    return ResponseEntity.ok(ApiResponse.success(message, response));
  }

  /**
   * Get payment details for a ride.
   * GET /api/payments/ride/{rideId}
   */
  @GetMapping("/ride/{rideId}")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<ApiResponse<PaymentResponse>> getPaymentByRide(
      @PathVariable Long rideId,
      @AuthenticationPrincipal User currentUser) {

    PaymentResponse response = paymentService.getPaymentByRideId(rideId, currentUser);
    return ResponseEntity.ok(ApiResponse.success(response));
  }

  /**
   * Get fare estimate for a ride (no payment initiated).
   * Useful for showing cost to the rider before they pay.
   * GET /api/payments/estimate/{rideId}
   */
  @GetMapping("/estimate/{rideId}")
  @PreAuthorize("isAuthenticated()")
  public ResponseEntity<ApiResponse<PaymentResponse>> getFareEstimate(
      @PathVariable Long rideId,
      @AuthenticationPrincipal User currentUser) {

    PaymentResponse response = paymentService.getFareEstimate(rideId, currentUser);
    return ResponseEntity.ok(ApiResponse.success("Fare estimate calculated", response));
  }
}
