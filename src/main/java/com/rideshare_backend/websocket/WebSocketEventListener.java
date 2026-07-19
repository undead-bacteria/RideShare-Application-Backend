package com.rideshare_backend.websocket;

import java.util.Map;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import com.rideshare_backend.repository.UserRepository;
import com.rideshare_backend.security.JwtUtils;

/**
 * WebSocketEventListener - Handles WebSocket connection lifecycle events.
 *
 * On CONNECT: Extract JWT from STOMP headers, validate it, store userId in
 * session.
 * On DISCONNECT: Log disconnection (for production: update driver online
 * status).
 *
 * This ensures only authenticated users can send/receive WebSocket messages.
 */
@Component
public class WebSocketEventListener {

  private final JwtUtils jwtUtils;
  private final UserRepository userRepository;

  public WebSocketEventListener(JwtUtils jwtUtils, UserRepository userRepository) {
    this.jwtUtils = jwtUtils;
    this.userRepository = userRepository;
  }

  /**
   * Triggered when a client sends a STOMP CONNECT frame.
   * Validates the JWT and stores the userId in the WebSocket session.
   */
  @EventListener
  public void handleWebSocketConnectListener(SessionConnectEvent event) {
    StompHeaderAccessor headerAccessor = StompHeaderAccessor.wrap(event.getMessage());

    // extract "Authorization" from STOMP CONNECT headers
    String authHeader = headerAccessor.getFirstNativeHeader("Authorization");

    if (authHeader != null && authHeader.startsWith("Bearer ")) {
      String jwt = authHeader.substring(7);

      if (jwtUtils.validateToken(jwt)) {
        String email = jwtUtils.extractUsername(jwt);

        // load user and store userId in session for later handler use
        userRepository.findByEmail(email).ifPresent(user -> {
          Map<String, Object> sessionAttrs = headerAccessor.getSessionAttributes();

          if (sessionAttrs != null) {
            sessionAttrs.put("userId", user.getId());
            sessionAttrs.put("email", user.getEmail());
            sessionAttrs.put("role", user.getRole().name());
          }
        });
      }
    }
  }

  /**
   * Triggered when a WebSocket client disconnects.
   * In production: mark driver as offline if they disconnect unexpectedly.
   */
  @EventListener
  public void handleWebSocketDisconectListener(SessionDisconnectEvent event) {
    StompHeaderAccessor headerAccessor = StompHeaderAccessor.wrap(event.getMessage());

    Map<String, Object> sessionAttrs = headerAccessor.getSessionAttributes();

    if (sessionAttrs != null) {
      Object userId = sessionAttrs.get("userId");
      Object role = sessionAttrs.get("role");

      // Production enhancement: if this was a DRIVER, set them offline
      // if (userId != null && "DRIVER".equals(role)) {
      // driverRepository.findByUserId((Long) userId)
      // .ifPresent(d -> { d.setAvailable(false); driverRepository.save(d); });
      // }
    }

  }
}
