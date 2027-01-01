package com.krizaka.users.application.service.password;

import com.krizaka.users.domain.exception.AdminActionRefusedException;
import com.krizaka.users.domain.model.User;
import com.krizaka.users.domain.model.UserSecurityInfo;
import com.krizaka.users.domain.ports.inbound.LoginLockoutService;
import com.krizaka.users.domain.ports.inbound.PasswordPolicyService;
import com.krizaka.users.domain.ports.inbound.password.PasswordChangeService;
import com.krizaka.users.domain.ports.outbound.AdminUserRepositoryPort;
import com.krizaka.users.domain.ports.outbound.CryptographyPort;
import com.krizaka.users.domain.ports.outbound.PasswordResetTokenRepositoryPort;
import com.krizaka.users.domain.ports.outbound.UserRepositoryPort;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Implements {@link PasswordChangeService}. The hash and the breach lookup run outside any
 * transaction: they are slow, and a connection is not.
 */
@Service
class PasswordChangeServiceImpl implements PasswordChangeService {

  /**
   * Its own counter in the lockout: a wrong password here never locks the sign-in. The quote keeps
   * it out of reach of the sign-in, whose counters are the addresses read between two quotes.
   */
  private static final String COUNTER = "\"password-change:";

  private static final String WHERE = "session";

  private final UserRepositoryPort users;
  private final CryptographyPort cryptography;
  private final PasswordPolicyService policy;
  private final LoginLockoutService lockout;
  private final AdminUserRepositoryPort audit;
  private final PasswordResetTokenRepositoryPort resetLinks;
  private final TransactionTemplate transaction;

  PasswordChangeServiceImpl(
      UserRepositoryPort users,
      CryptographyPort cryptography,
      PasswordPolicyService policy,
      LoginLockoutService lockout,
      AdminUserRepositoryPort audit,
      PasswordResetTokenRepositoryPort resetLinks,
      PlatformTransactionManager transactions) {
    this.users = users;
    this.cryptography = cryptography;
    this.policy = policy;
    this.lockout = lockout;
    this.audit = audit;
    this.resetLinks = resetLinks;
    this.transaction = new TransactionTemplate(transactions);
  }

  @Override
  public void change(User person, String currentPassword, String newPassword) {
    String id = person.id().toString();
    String counter = COUNTER + id;
    String stored =
        users
            .findSecurityInfoByEmail(person.email())
            .map(UserSecurityInfo::passwordHash)
            .orElseThrow(
                () ->
                    new AdminActionRefusedException(
                        "NO_PASSWORD", "This account signs in without a password"));
    long wait = lockout.retryAfterSeconds(counter, WHERE);
    if (wait > 0) {
      throw new AdminActionRefusedException("TRY_LATER", "Try again in " + wait + " seconds");
    }
    if (!cryptography.matchesPassword(currentPassword, stored)) {
      lockout.recordFailure(counter, WHERE);
      throw wrongPassword();
    }
    String hash = cryptography.encodePassword(policy.accept(newPassword));
    transaction.executeWithoutResult(
        status -> {
          if (!users.replacePassword(id, stored, hash)) {
            throw wrongPassword();
          }
          resetLinks.deleteByEmail(person.email());
          audit.appendAudit(id, person.email(), "identity.password_changed", id, null);
        });
    lockout.recordSuccess(counter, WHERE);
  }

  /** A token says when it was issued to the second: one of the same second is the new session. */
  @Override
  public boolean endedSession(String userId, @Nullable Instant issuedAt) {
    return users
        .passwordChangedAt(userId)
        .map(changed -> changed.truncatedTo(ChronoUnit.SECONDS))
        .filter(changed -> issuedAt == null || issuedAt.isBefore(changed))
        .isPresent();
  }

  private static AdminActionRefusedException wrongPassword() {
    return new AdminActionRefusedException("WRONG_PASSWORD", "The current password is not right");
  }
}
