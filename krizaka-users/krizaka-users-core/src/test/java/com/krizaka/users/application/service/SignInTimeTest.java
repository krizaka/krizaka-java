package com.krizaka.users.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.krizaka.users.domain.model.User;
import com.krizaka.users.infrastructure.config.JwtConfig;
import com.krizaka.users.infrastructure.config.JwtProperties;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** An API key, exchanged or not, never passes for a person who signed in. */
class SignInTimeTest {

  private static final User USER =
      new User(UUID.randomUUID(), "pat", "pat@example.test", true, Set.of("ROLE_USER"), Map.of());

  private final JwtProperties properties =
      new JwtProperties(
          "unit-test-identity-jwt-secret-256bit-key!", "krizaka-users", Duration.ofMinutes(30));
  private final JwtConfig config = new JwtConfig();
  private final TokenServiceImpl service =
      new TokenServiceImpl(
          config.identityJwtEncoder(properties, config.issuerKeys(properties)),
          config.identityJwtDecoder(properties, config.issuerKeys(properties)),
          properties);

  @Test
  void readsTheMomentOfTheSignIn() {
    assertThat(service.signedInAt(service.issueAtSignIn(USER)))
        .isCloseTo(Instant.now(), within(30, ChronoUnit.SECONDS));
  }

  @Test
  void anExchangedKeyIsNotASignIn() {
    assertThat(service.signedInAt(service.issue(USER))).isEqualTo(Instant.EPOCH);
  }

  @Test
  void anApiKeyIsNotASignIn() {
    assertThat(service.signedInAt("oz_live_abcd")).isEqualTo(Instant.EPOCH);
  }
}
