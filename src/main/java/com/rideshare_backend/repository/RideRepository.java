package com.rideshare_backend.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.rideshare_backend.entity.Driver;
import com.rideshare_backend.entity.Ride;
import com.rideshare_backend.entity.User;

/**
 * RideRepository - Handles Ride database operations.
 **/

@Repository
public interface RideRepository extends JpaRepository<Ride, Long> {

  // get all rides for a rider (ride history)
  List<Ride> findByRiderOrderByRequestedAtDesc(User rider);

  // get all rides for a driver (driver history)
  List<Ride> findByDriverOrderByRequestedAtDesc(Driver driver);

  // find active ride for a rider (should only be one at a time)
  Optional<Ride> findByRiderAndStatusIn(User rider, List<Ride.RideStatus> statuses);

  // find active ride for a driver
  Optional<Ride> findByDriverAndStatusIn(Driver driver, List<Ride.RideStatus> statuses);

  // get rides by status (for admin monitoring)
  List<Ride> findByStatus(Ride.RideStatus status);
}
