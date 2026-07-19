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
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Ride Entity - Core entity representing a ride request and its lifecycle.
 *
 * <p>
 * Lifecycle: REQUESTED -> ACCEPTED -> ONGOING -> COMPLETED -> CANCELLED
 *
 * <p>
 * Stores pickup/drop coordinates for distance-based fare calculation.
 */

@Entity
@Table(name = "rides")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Ride {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  // Optimistic lock: prevents two concurrent status updates from clobbering
  // each other (e.g. rider cancels while driver accepts).
  @Version
  private Long version;

  // the rider who requested the ride
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "rider_id")
  private User rider;

  // the driver assigned to this ride (null until matched)
  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "driver_id")
  private Driver driver;

  @Column(nullable = false)
  private Double pickupLatitude;

  @Column(nullable = false)
  private Double pickupLongitude;

  @Column
  private String pickupAddress;

  @Column(nullable = false)
  private Double dropLatitude;

  @Column(nullable = false)
  private Double dropLongitude;

  @Column(nullable = false)
  private String dropAddress;

  // estimated distance in kilometers (calculated on request)
  private Double distanceKm;

  // current status of the ride
  @Builder.Default
  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private RideStatus status = RideStatus.REQUESTED;

  // timestamps for each lifecycle stage (for analytics and SLA tracking)
  @Column(updatable = false)
  private LocalDateTime requestedAt;

  private LocalDateTime acceptedAt;
  private LocalDateTime startedAt; // ONGOING
  private LocalDateTime completedAt;
  private LocalDateTime cancelledAt;

  @PrePersist
  protected void onCreate() {
    requestedAt = LocalDateTime.now();
    status = RideStatus.REQUESTED;
  }

  public enum RideStatus {
    REQUESTED, // Rider submitted request, waiting for driver
    ACCEPTED, // Driver accepted, heading to pickup
    ONGOING, // Ride in progress
    COMPLETED, // Ride finished, payment processed
    CANCELLED // Cancelled by rider or driver
  }
}
