package com.krizaka.users.domain.ports.inbound.password;

import com.krizaka.users.domain.model.User;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** A signed-in person changes their password, which ends the sessions opened before. */
public interface PasswordChangeService {

  /**
   * Replaces the person's password.
   *
   * @throws com.krizaka.users.domain.exception.AdminActionRefusedException {@code WRONG_PASSWORD},
   *     {@code NO_PASSWORD} (an account of Google or GitHub) or {@code TRY_LATER} after too many
   *     wrong ones
   * @throws com.krizaka.users.domain.exception.InvalidRequestException when the new password is not
   *     accepted
   */
  void change(User person, String currentPassword, String newPassword);

  /**
   * Whether a session is from before the person's last password change.
   *
   * @param issuedAt when the session's token was issued, {@code null} when it does not say
   */
  boolean endedSession(String userId, @Nullable Instant issuedAt);
}
