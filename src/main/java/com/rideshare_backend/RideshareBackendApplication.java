package com.rideshare_backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * RideShare Application - Main Entry Point
 *
 * <p>
 * Architecture: Controller → Service → Repository (Clean Architecture)
 * Features: - JWT
 * Authentication & Role-based Authorization - Driver Onboarding & Availability
 * Management - Ride
 * Request & Matching Algorithm - Ride Lifecycle Management - Mock Payment
 * Processing - Real-time
 * Location Tracking via WebSocket
 */
@SpringBootApplication
public class RideshareBackendApplication {

  public static void main(String[] args) {
    SpringApplication.run(RideshareBackendApplication.class, args);
  }
}
