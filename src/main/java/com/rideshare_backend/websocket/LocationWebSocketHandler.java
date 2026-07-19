package com.rideshare_backend.websocket;

import java.util.Map;

import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Controller;

import com.rideshare_backend.security.JwtUtils;
import com.rideshare_backend.service.impl.LocationServiceImpl;

/**
 * LocationWebSocketHandler - Handles incoming WebSocket messages from drivers.
 *
 * Drivers send their GPS location via WebSocket as they move.
 * This handler receives, validates, and delegates to LocationService
 * which persists the location and broadcasts it to subscribed riders.
 *
 * Message flow:
 * Driver App → SEND /app/location.update → This handler → LocationService
 * → BROADCAST /topic/ride/{id}/location
 * → Rider App
 *
 * Expected message body:
 * {
 * "latitude": 27.7172,
 * "longitude": 85.3240,
 * "rideId": 42 // Optional — only needed during an active ride
 * }
 */

@Controller
public class LocationWebSocketHandler {

  private final LocationServiceImpl locationService;
  private final JwtUtils jwtUtils;

  public LocationWebSocketHandler(LocationServiceImpl locationService, JwtUtils jwtUtils) {
    this.locationService = locationService;
    this.jwtUtils = jwtUtils;
  }

  /**
   * Handles driver location updates sent to /app/location.update
   *
   * @param payload        Map containing: latitude, longitude, rideId (optional)
   * @param headerAccessor Used to extract JWT from WebSocket session attributes
   */
  @MessageMapping("/location.update")
  public void handleLocationUpdate(@Payload Map<String, Object> payload, SimpMessageHeaderAccessor headerAccessor) {
    try {
      // Extract driver's user ID from JWT stored in WebSocket session
      // (JWT is passed during STOMP CONNECT headers)

      Long driverUserId = extractUserIdFromSession(headerAccessor);

      if (driverUserId == null)
        return;

      Double latitude = parseDouble(payload.get("latitude"));
      Double longitude = parseDouble(payload.get("longitude"));
      Long rideId = parseLong(payload.get("rideId"));

      if (latitude == null || longitude == null) {
        return; // Ignore malformed message
      }

      // Delegate to service: persists to DB + broadcasts via STOMP
      locationService.updateDriverLocation(driverUserId, latitude, longitude, rideId);
    } catch (Exception e) {
      // Swallow exceptions in WebSocket handler to avoid disconnecting the driver
      // In production: log to monitoring system
    }
  }

  /**
   * Extract user ID from JWT stored in WebSocket session attributes.
   * JWT is passed in STOMP CONNECT frame headers by the client.
   *
   * Client example:
   * stompClient.connect({'Authorization': 'Bearer <token>'}, callback);
   */
  private Long extractUserIdFromSession(SimpMessageHeaderAccessor headerAccessor) {
    try {
      Map<String, Object> sessionAttrs = headerAccessor.getSessionAttributes();

      if (sessionAttrs != null) {
        Object userIdObj = sessionAttrs.get("userId");
        if (userIdObj != null) {
          return Long.parseLong(userIdObj.toString());
        }
      }

    } catch (Exception ignored) {
    }

    return null;
  }

  private Double parseDouble(Object value) {
    if (value == null)
      return null;

    try {
      return Double.parseDouble(value.toString());
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private Long parseLong(Object value) {
    if (value == null)
      return null;

    try {
      return Long.parseLong(value.toString());
    } catch (NumberFormatException e) {
      return null;
    }
  }
}
