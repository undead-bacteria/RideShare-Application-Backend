package com.rideshare_backend.config;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

import com.rideshare_backend.websocket.RideSubscriptionInterceptor;

/**
 * WebSocketConfig - Configures STOMP over WebSocket for real-time tracking.
 *
 * Protocol: STOMP (Simple Text Oriented Messaging Protocol) over WebSocket
 *
 * Topics (subscribe):
 * /topic/ride/{rideId}/location — Rider subscribes to get live driver location
 *
 * Application destinations (send):
 * /app/location.update — Driver sends their location here
 *
 * Connection URL:
 * ws://localhost:8080/ws — WebSocket handshake endpoint
 * http://localhost:8080/ws — SockJS fallback (for browsers without WebSocket)
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

  private final RideSubscriptionInterceptor rideSubscriptionInterceptor;

  private final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(WebSocketConfig.class);

  @Value("${app.cors.allowed-origins:http://localhost:3000}")
  private String allowedOrigins;

  public WebSocketConfig(RideSubscriptionInterceptor rideSubscriptionInterceptor) {
    this.rideSubscriptionInterceptor = rideSubscriptionInterceptor;
  }

  @Override
  public void configureMessageBroker(MessageBrokerRegistry config) {
    // NOTE: the in-memory broker only works on a single app instance. If you run
    // more than one instance behind a load balancer, switch to an external STOMP
    // relay (RabbitMQ/Redis) via config.enableStompBrokerRelay(...) so location
    // updates propagate across instances.
    config.enableSimpleBroker("/topic", "/queue");
    config.setApplicationDestinationPrefixes("/app");
    config.setUserDestinationPrefix("/user");
  }

  @Override
  public void registerStompEndpoints(StompEndpointRegistry registry) {
    List<String> origins = Arrays.asList(allowedOrigins.split(","));
    if (origins.contains("*")) {
      log.warn("WebSocket CORS is configured with '*' — restrict ALLOWED_ORIGINS in production.");
    }

    registry.addEndpoint("/ws")
        .setAllowedOriginPatterns(origins)
        .withSockJS();

    registry.addEndpoint("/ws")
        .setAllowedOriginPatterns(origins);
  }

  /**
   * Enforce ownership on inbound SUBSCRIBE/SEND frames (e.g. a user may only
   * subscribe to their own ride's location topic).
   */
  @Override
  public void configureClientInboundChannel(ChannelRegistration registration) {
    registration.interceptors(rideSubscriptionInterceptor);
  }
}
