package com.rideshare_backend.security;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.rideshare_backend.exception.AccountLockedException;

/**
 * Tracks failed login attempts per account and locks it for a short window once
 * the threshold is exceeded.
 */
@Component
public class LoginAttemptService {

  private static final int MAX_ATTEMPTS = 5;
  private static final Duration WINDOW = Duration.ofMinutes(15);

  private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

  /** Blocks the request if the account is currently locked. */
  public void check(String key) {
    Attempt a = attempts.get(key);
    if (a != null && !a.isExpired() && a.count >= MAX_ATTEMPTS) {
      throw new AccountLockedException(
          "Too many failed login attempts. Please try again in " + WINDOW.toMinutes() + " minutes.");
    }
  }

  /** Records a failed attempt (resets the window if it had already expired). */
  public void onFailure(String key) {
    attempts.compute(key, (k, v) -> (v == null || v.isExpired()) ? new Attempt(1) : v.increment());
  }

  /** Clears the failure counter after a successful login. */
  public void onSuccess(String key) {
    attempts.remove(key);
  }

  private static final class Attempt {
    private final int count;
    private final long firstTs;

    Attempt(int count) {
      this.count = count;
      this.firstTs = System.currentTimeMillis();
    }

    Attempt increment() {
      return new Attempt(count + 1);
    }

    boolean isExpired() {
      return System.currentTimeMillis() - firstTs > WINDOW.toMillis();
    }
  }
}
