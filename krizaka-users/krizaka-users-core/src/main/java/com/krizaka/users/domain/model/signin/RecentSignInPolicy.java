package com.krizaka.users.domain.model.signin;

import com.krizaka.users.domain.exception.InvalidRequestException;
import java.time.Duration;
import java.time.Instant;

/**
 * How old a sign-in may be for an action that cannot be undone, kept in the database and changed by
 * an administrator (audited).
 *
 * @param maxAge between {@link #MIN} and {@link #MAX}
 */
public record RecentSignInPolicy(Duration maxAge) {

  public static final Duration MIN = Duration.ofMinutes(1);
  public static final Duration MAX = Duration.ofMinutes(60);

  public RecentSignInPolicy {
    if (maxAge.compareTo(MIN) < 0 || maxAge.compareTo(MAX) > 0) {
      throw new InvalidRequestException(
          "A recent sign-in is between "
              + MIN.toMinutes()
              + " and "
              + MAX.toMinutes()
              + " minutes");
    }
  }

  /** Whether a sign-in made at {@code signedInAt} still counts as recent at {@code now}. */
  public boolean accepts(Instant signedInAt, Instant now) {
    return !signedInAt.plus(maxAge).isBefore(now);
  }
}
