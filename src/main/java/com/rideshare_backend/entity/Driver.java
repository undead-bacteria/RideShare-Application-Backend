package com.rideshare_backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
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
 * Driver Entity - Extends User with driver-specific details. Tracks vehicle
 * info, license,
 * availability, and current location.
 *
 * <p>
 * A User with role=DRIVER will have an associated Driver profile.
 **/

@Entity
@Table(name = "drivers")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Driver {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  // Optimistic lock: prevents two concurrent rides from grabbing the same driver
  @Version
  private Long version;

  // One user -> one driver profile
  @OneToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false, unique = true)
  private User user;

  @Column(nullable = false)
  private String vehicleModel; // e.g. "Toyato, Pulsar"

  @Column(nullable = false)
  private String vehiclePlate; // e.g. "ABC-1234"

  @Column(nullable = false)
  private String vehicleColor;

  @Column(nullable = false)
  private String licenseNumber;

  // Availability toggle (online = can accept rides)
  @Builder.Default
  @Column(nullable = false)
  private boolean available = false;

  // Current GPS coordinates (updated via WebSocket)
  private Double currentLatitude;
  private Double currentLongitude;

  // Last time location was updated
  private LocalDateTime lastlocationUpdate;

  // Driver rating (average, updated after each ride)
  @Builder.Default
  private Double rating = 5.0;

  @Builder.Default
  private Integer totalRides = 0;

  @Column(updatable = false)
  private LocalDateTime createdAt;

  @PrePersist
  protected void onCreate() {
    createdAt = LocalDateTime.now();
  }
}
