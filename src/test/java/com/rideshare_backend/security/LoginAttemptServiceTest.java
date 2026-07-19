package com.rideshare_backend.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import com.rideshare_backend.exception.AccountLockedException;

class LoginAttemptServiceTest {

  private final LoginAttemptService service = new LoginAttemptService();

  @Test
  void locks_after_max_failures_and_clears_on_success() {
    String key = "attacker@x.com";
    for (int i = 0; i < 5; i++) {
      service.onFailure(key);
    }
    // 6th check (after 5 failures) should be blocked
    assertThrows(AccountLockedException.class, () -> service.check(key));

    // a successful login clears the counter
    service.onSuccess(key);
    assertDoesNotThrow(() -> service.check(key));
  }

  @Test
  void does_not_lock_before_threshold() {
    String key = "normal@x.com";
    service.onFailure(key);
    service.onFailure(key);
    assertDoesNotThrow(() -> service.check(key));
  }
}
