package com.rideshare_backend.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import com.rideshare_backend.entity.User;
import com.rideshare_backend.entity.Driver;

/**
 * DriverRepository - Handles Driver database operations.
 *
 * Key query: findNearestAvailableDriver uses Haversine formula
 * via PostgreSQL to calculate real geographic distances.
 */

@Repository
public interface DriverRepository extends JpaRepository<Driver, Long> {

  Optional<Driver> findByUser(User user);

  Optional<Driver> findByUserId(Long userId);

  Optional<Driver> findByLicenseNumber(String licenseNumber);

  // get all currently available (online) drivers
  List<Driver> findByAvailableTrue();

  /**
   * Find available drivers ordered by distance from pickup point.
   * Uses Haversine formula: 6371 * acos(cos(r(lat1)) * cos(r(lat2)) *
   * cos(r(long2) - r(long1)) + sin(r(lat1)) * sin(r(lat2)))
   * This is the core of the matching algorithm.
   **/

  @Query(value = """
      SELECT d.* FROM drivers d
      WHERE d.available = true
        AND d.current_latitude IS NOT NULL
        AND d.current_longitude IS NOT NULL
      ORDER BY (
        6371 * acos(
            LEAST(1.0, GREATEST(-1.0,
              cos(radians(:latitude)) * cos(radians(d.current_latitude)) *
              cos(radians(d.current_longitude) - radians(:longitude)) +
              sin(radians(:latitude)) * sin(radians(d.current_latitude))
            ))
        )
      ) ASC
      LIMIT 1
      """, nativeQuery = true)
  Optional<Driver> findNearestAvailableDriver(Double latitude, Double longitude);
}
