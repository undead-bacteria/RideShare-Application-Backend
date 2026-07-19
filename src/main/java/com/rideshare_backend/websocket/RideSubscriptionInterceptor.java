package com.rideshare_backend.websocket;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import com.rideshare_backend.entity.Ride;
import com.rideshare_backend.repository.RideRepository;

/**
 * Enforces ownership on STOMP subscriptions so a client can only listen to a
 * ride's location topic if they are that ride's rider or assigned driver.
 *
 * The userId comes from the validated JWT that the WebSocketEventListener
 * stores in the session on CONNECT, so it is trustworthy.
 */
@Component
public class RideSubscriptionInterceptor implements ChannelInterceptor {

  private static final Pattern RIDE_TOPIC = Pattern.compile("/topic/ride/(\\d+)/location");

  private final RideRepository rideRepository;

  public RideSubscriptionInterceptor(RideRepository rideRepository) {
    this.rideRepository = rideRepository;
  }

  @Override
  public Message<?> preSend(Message<?> message, MessageChannel channel) {
    StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
    if (accessor == null) {
      return message;
    }

    StompCommand command = accessor.getCommand();
    if (command != StompCommand.SUBSCRIBE && command != StompCommand.SEND) {
      return message;
    }

    Long userId = accessor.getSessionAttributes() == null
        ? null
        : (Long) accessor.getSessionAttributes().get("userId");

    if (userId == null) {
      throw new MessageDeliveryException("Authentication required for this destination");
    }

    String destination = accessor.getDestination();
    if (destination == null) {
      return message;
    }

    if (command == StompCommand.SUBSCRIBE) {
      Matcher matcher = RIDE_TOPIC.matcher(destination);
      if (matcher.matches()) {
        Long rideId = Long.parseLong(matcher.group(1));
        Ride ride = rideRepository.findById(rideId).orElse(null);
        if (ride == null) {
          throw new MessageDeliveryException("Ride not found");
        }
        boolean isRider = ride.getRider() != null && ride.getRider().getId().equals(userId);
        boolean isDriver = ride.getDriver() != null && ride.getDriver().getUser().getId().equals(userId);
        if (!isRider && !isDriver) {
          throw new MessageDeliveryException("Not authorized to view this ride's location");
        }
      }
    }

    return message;
  }
}
