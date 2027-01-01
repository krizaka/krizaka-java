package com.krizaka.users.application.service.password;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.krizaka.users.domain.exception.AdminActionRefusedException;
import com.krizaka.users.domain.exception.InvalidRequestException;
import com.krizaka.users.domain.model.Persona;
import com.krizaka.users.domain.model.User;
import com.krizaka.users.domain.model.UserSecurityInfo;
import com.krizaka.users.domain.ports.inbound.LoginLockoutService;
import com.krizaka.users.domain.ports.inbound.PasswordPolicyService;
import com.krizaka.users.domain.ports.outbound.AdminUserRepositoryPort;
import com.krizaka.users.domain.ports.outbound.CryptographyPort;
import com.krizaka.users.domain.ports.outbound.PasswordResetTokenRepositoryPort;
import com.krizaka.users.domain.ports.outbound.UserRepositoryPort;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;

class PasswordChangeServiceImplTest {

  private static final User PAT = Persona.freeUser();
  private static final String ID = PAT.id().toString();

  private final UserRepositoryPort users = mock(UserRepositoryPort.class);
  private final CryptographyPort cryptography = mock(CryptographyPort.class);
  private final PasswordPolicyService policy = mock(PasswordPolicyService.class);
  private final LoginLockoutService lockout = mock(LoginLockoutService.class);
  private final AdminUserRepositoryPort audit = mock(AdminUserRepositoryPort.class);
  private final PasswordChangeServiceImpl service =
      new PasswordChangeServiceImpl(
          users,
          cryptography,
          policy,
          lockout,
          audit,
          mock(PasswordResetTokenRepositoryPort.class),
          mock(PlatformTransactionManager.class));

  @BeforeEach
  void patHasAPassword() {
    when(users.findSecurityInfoByEmail(PAT.email()))
        .thenReturn(Optional.of(new UserSecurityInfo(PAT, "stored")));
    when(cryptography.matchesPassword("current", "stored")).thenReturn(true);
    when(policy.accept(anyString())).thenAnswer(call -> call.getArgument(0));
    when(cryptography.encodePassword("next")).thenReturn("hash");
  }

  private void assertRefused(String current, String code) {
    assertThatThrownBy(() -> service.change(PAT, current, "next"))
        .isInstanceOfSatisfying(
            AdminActionRefusedException.class, e -> assertThat(e.code()).isEqualTo(code));
    verifyNoInteractions(audit);
  }

  @Test
  void refusesAnAccountWithoutPassword() {
    when(users.findSecurityInfoByEmail(PAT.email()))
        .thenReturn(Optional.of(new UserSecurityInfo(PAT, null)));

    assertRefused("current", "NO_PASSWORD");
    verifyNoInteractions(cryptography, lockout);
  }

  @Test
  void aWaitingPersonIsNotCheckedEvenWithTheRightPassword() {
    when(lockout.retryAfterSeconds(anyString(), anyString())).thenReturn(30L);

    assertRefused("current", "TRY_LATER");
    verifyNoInteractions(cryptography);
  }

  /** A sign-in counts under the address it reads between two quotes: never under this counter. */
  @Test
  void itsCounterIsOneNoSignInCanRaise() {
    assertRefused("wrong", "WRONG_PASSWORD");

    verify(lockout).recordFailure(contains("\""), anyString());
    verify(lockout, never()).recordFailure(eq(PAT.email()), anyString());
  }

  /** Two changes at once: the second checked a password that is no longer there. */
  @Test
  void refusesWhenThePasswordChangedMeanwhile() {
    when(users.replacePassword(ID, "stored", "hash")).thenReturn(false);

    assertRefused("current", "WRONG_PASSWORD");
  }

  @Test
  void aNewPasswordThePolicyRefusesChangesNothing() {
    when(policy.accept("next")).thenThrow(new InvalidRequestException("too short"));

    assertThatThrownBy(() -> service.change(PAT, "current", "next"))
        .isInstanceOf(InvalidRequestException.class);
    verify(users, never()).replacePassword(any(), any(), any());
  }

  @Test
  void endsTheSessionsIssuedBeforeTheChange() {
    Instant changed = Instant.parse("2027-01-01T10:00:00.700Z");
    assertThat(service.endedSession(ID, Instant.EPOCH)).isFalse();
    when(users.passwordChangedAt(ID)).thenReturn(Optional.of(changed));

    assertThat(service.endedSession(ID, Instant.parse("2027-01-01T09:59:59Z"))).isTrue();
    assertThat(service.endedSession(ID, null)).isTrue();
    assertThat(service.endedSession(ID, Instant.parse("2027-01-01T10:00:00Z"))).isFalse();
  }
}
