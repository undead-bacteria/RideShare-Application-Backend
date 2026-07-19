package com.rideshare_backend.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.rideshare_backend.dto.request.RideStatusUpdateRequest;
import com.rideshare_backend.entity.Driver;
import com.rideshare_backend.entity.Ride;
import com.rideshare_backend.entity.Ride.RideStatus;
import com.rideshare_backend.entity.User;
import com.rideshare_backend.exception.InvalidOperationException;
import com.rideshare_backend.exception.ResourceNotFoundException;
import com.rideshare_backend.exception.UnauthorizedAccessException;
import com.rideshare_backend.repository.DriverRepository;
import com.rideshare_backend.repository.RideRepository;
import com.rideshare_backend.repository.UserRepository;

@ExtendWith(MockitoExtension.class)
class RideServiceImplTest {

  @Mock
  private RideRepository rideRepository;
  @Mock
  private UserRepository userRepository;
  @Mock
  private DriverRepository driverRepository;

  @InjectMocks
  private RideServiceImpl rideService;

  private User rider;
  private User driverUser;
  private Driver driver;

  @BeforeEach
  void setUp() {
    rider = User.builder().id(1L).email("rider@x.com").role(User.Role.RIDER).password("").phone("").fullName("R")
        .build();
    driverUser = User.builder().id(2L).email("driver@x.com").role(User.Role.DRIVER).password("").phone("")
        .fullName("D").build();
    driver = Driver.builder().id(5L).user(driverUser).available(true).currentLatitude(27.7).currentLongitude(85.3)
        .vehicleModel("Prius").vehiclePlate("BA-1").vehicleColor("White").licenseNumber("L1").totalRides(0).build();
  }

  @Test
  void requestRide_rejects_second_active_ride() {
    Ride active = Ride.builder().id(99L).rider(rider).status(RideStatus.REQUESTED).build();
    when(userRepository.findById(rider.getId())).thenReturn(Optional.of(rider));
    when(rideRepository.findByRiderAndStatusIn(any(), any())).thenReturn(Optional.of(active));

    var req = new com.rideshare_backend.dto.request.RideRequest();
    req.setPickupLatitude(27.7);
    req.setPickupLongitude(85.3);
    req.setDropLatitude(27.6);
    req.setDropLongitude(85.4);

    assertThrows(InvalidOperationException.class, () -> rideService.requestRide(rider.getId(), req));
    verify(rideRepository, never()).save(any());
  }

  @Test
  void matchAndAssignDriver_assigns_nearest_and_marks_unavailable() {
    Ride ride = Ride.builder().id(10L).rider(rider).status(RideStatus.REQUESTED)
        .pickupLatitude(27.7).pickupLongitude(85.3).dropLatitude(27.6).dropLongitude(85.4).build();
    when(driverRepository.findNearestAvailableDriver(any(), any())).thenReturn(Optional.of(driver));
    when(rideRepository.save(any(Ride.class))).thenAnswer(inv -> inv.getArgument(0));
    when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));

    var resp = rideService.matchAndAssignDriver(ride);

    assertThat(resp.getStatus()).isEqualTo("ACCEPTED");
    assertThat(ride.getDriver()).isEqualTo(driver);
    assertThat(ride.getAcceptedAt()).isNotNull();
    assertThat(driver.isAvailable()).isFalse();
    verify(driverRepository).save(driver);
  }

  @Test
  void matchAndAssignDriver_keeps_requested_when_no_driver() {
    Ride ride = Ride.builder().id(11L).rider(rider).status(RideStatus.REQUESTED)
        .pickupLatitude(27.7).pickupLongitude(85.3).dropLatitude(27.6).dropLongitude(85.4).build();
    when(driverRepository.findNearestAvailableDriver(any(), any())).thenReturn(Optional.empty());

    var resp = rideService.matchAndAssignDriver(ride);

    assertThat(resp.getStatus()).isEqualTo("REQUESTED");
    assertThat(ride.getDriver()).isNull();
    verify(driverRepository, never()).save(any());
  }

  @Test
  void updateRideStatus_rider_cannot_accept_without_driver() {
    Ride ride = Ride.builder().id(12L).rider(rider).status(RideStatus.REQUESTED).build();
    when(rideRepository.findById(12L)).thenReturn(Optional.of(ride));
    when(userRepository.findById(1L)).thenReturn(Optional.of(rider));

    var req = new RideStatusUpdateRequest();
    req.setStatus(RideStatus.ACCEPTED);

    assertThrows(UnauthorizedAccessException.class,
        () -> rideService.updateRideStatus(12L, rider.getId(), req));
  }

  @Test
  void updateRideStatus_driver_completes_reenables_and_counts() {
    Ride ride = Ride.builder().id(13L).rider(rider).driver(driver).status(RideStatus.ONGOING).build();
    when(rideRepository.findById(13L)).thenReturn(Optional.of(ride));
    when(userRepository.findById(2L)).thenReturn(Optional.of(driverUser));
    when(rideRepository.save(any(Ride.class))).thenAnswer(inv -> inv.getArgument(0));
    when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));

    var req = new RideStatusUpdateRequest();
    req.setStatus(RideStatus.COMPLETED);
    rideService.updateRideStatus(13L, driverUser.getId(), req);

    assertThat(ride.getStatus()).isEqualTo(RideStatus.COMPLETED);
    assertThat(ride.getCompletedAt()).isNotNull();
    assertThat(driver.isAvailable()).isTrue();
    assertThat(driver.getTotalRides()).isEqualTo(1);
  }

  @Test
  void updateRideStatus_rejects_invalid_transition() {
    Ride ride = Ride.builder().id(14L).rider(rider).status(RideStatus.COMPLETED).build();
    when(rideRepository.findById(14L)).thenReturn(Optional.of(ride));
    when(userRepository.findById(1L)).thenReturn(Optional.of(rider));

    var req = new RideStatusUpdateRequest();
    req.setStatus(RideStatus.ACCEPTED);

    assertThrows(InvalidOperationException.class,
        () -> rideService.updateRideStatus(14L, rider.getId(), req));
  }

  @Test
  void getRideById_404_when_missing() {
    when(rideRepository.findById(999L)).thenReturn(Optional.empty());
    assertThrows(ResourceNotFoundException.class,
        () -> rideService.getRideById(999L, rider));
  }

  @Test
  void rateRide_updates_driver_rating() {
    Driver d = Driver.builder().id(5L).user(driverUser).available(true).rating(4.0).totalRides(3)
        .vehicleModel("P").vehiclePlate("BA").vehicleColor("W").licenseNumber("L").build();
    Ride ride = Ride.builder().id(20L).rider(rider).driver(d).status(RideStatus.COMPLETED).build();
    when(rideRepository.findById(20L)).thenReturn(Optional.of(ride));
    when(driverRepository.save(any(Driver.class))).thenAnswer(inv -> inv.getArgument(0));

    rideService.rateRide(20L, rider.getId(), 5);

    // rolling average: (4.0 * 2 + 5) / 3 = 4.33
    assertThat(d.getRating()).isEqualTo(4.33);
  }

  @Test
  void rateRide_rejected_before_completion() {
    Ride ride = Ride.builder().id(21L).rider(rider).driver(driver).status(RideStatus.ONGOING).build();
    when(rideRepository.findById(21L)).thenReturn(Optional.of(ride));

    var req = new com.rideshare_backend.dto.request.RatingRequest();
    req.setStars(5);
    assertThrows(InvalidOperationException.class, () -> rideService.rateRide(21L, rider.getId(), 5));
  }

  // silence unused-warning for collections helper used by the service
  @SuppressWarnings("unused")
  private List<RideStatus> statuses() {
    return List.of(RideStatus.REQUESTED, RideStatus.ACCEPTED, RideStatus.ONGOING);
  }
}
