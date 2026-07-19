package com.rideshare_backend.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.rideshare_backend.entity.Payment;
import com.rideshare_backend.entity.Ride;

/**
 * PaymentRepository - Handles Payment database operations.
 */

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

  Optional<Payment> findByRide(Ride ride);

  Optional<Payment> findByRideId(Long ride);

}
