package com.krizaka.users.infrastructure.adapter.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.krizaka.users.domain.model.AdminActor;
import com.krizaka.users.domain.model.User;
import com.krizaka.users.domain.ports.inbound.AdminUserService;
import com.krizaka.users.domain.ports.inbound.IdentityService;
import com.krizaka.users.domain.ports.inbound.TokenService;
import com.krizaka.users.domain.ports.inbound.password.PasswordChangeService;
import com.krizaka.users.infrastructure.adapter.rest.dto.AdminEraseRequest;
import com.krizaka.users.infrastructure.adapter.rest.dto.UserDescriptor;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

class ProfileControllerTest {

  private final IdentityService identityService = mock(IdentityService.class);
  private final AdminUserService accounts = mock(AdminUserService.class);
  private final TokenService tokens = mock(TokenService.class);
  private final PasswordChangeService passwords = mock(PasswordChangeService.class);
  private final ProfileController controller =
      new ProfileController(identityService, accounts, tokens, passwords);

  private static User user(UUID id) {
    return new User(
        id, "alice", "alice@sovkora.com", true, Set.of("ROLE_USER"), Map.of("lang", "en"));
  }

  @Test
  void me_mapsPrincipalToDescriptor() {
    UUID id = UUID.randomUUID();
    var response = controller.me(user(id));
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    UserDescriptor body = response.getBody();
    assertThat(body.id()).isEqualTo(id.toString());
    assertThat(body.username()).isEqualTo("alice");
    assertThat(body.email()).isEqualTo("alice@sovkora.com");
    assertThat(body.authorities()).containsExactly("ROLE_USER");
    assertThat(body.preferences()).containsEntry("lang", "en");
    verifyNoInteractions(identityService);
  }

  @Test
  void updatePreferences_delegatesAndReturnsRefreshedProfile() {
    UUID id = UUID.randomUUID();
    Map<String, Object> prefs = Map.of("theme", "dark");
    User updated = new User(id, "alice", "alice@sovkora.com", true, Set.of("ROLE_USER"), prefs);
    when(identityService.updatePreferences(id.toString(), prefs)).thenReturn(updated);

    var response = controller.updatePreferences(prefs, user(id));

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody().preferences()).containsEntry("theme", "dark");
    verify(identityService).updatePreferences(id.toString(), prefs);
  }

  @Test
  void correctsOwnName() {
    UUID id = UUID.randomUUID();
    User renamed =
        new User(id, "Alice B.", "alice@sovkora.com", true, Set.of("ROLE_USER"), Map.of());
    when(identityService.correctName(id.toString(), "Alice B.")).thenReturn(renamed);

    var response =
        controller.correctName(new ProfileController.CorrectNameRequest("Alice B."), user(id));

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody().username()).isEqualTo("Alice B.");
    // The account is the session's: the request has no field that could name another one.
    verify(identityService).correctName(id.toString(), "Alice B.");
    verifyNoMoreInteractions(identityService);
  }

  @Test
  void exportsAndErasesTheSessionsOwnAccount() {
    UUID id = UUID.randomUUID();
    AdminActor person = new AdminActor(id.toString(), "alice@sovkora.com");
    Instant signedIn = Instant.parse("2027-01-01T10:00:00Z");
    when(accounts.exportOwn(person)).thenReturn(Map.of("format", "x"));
    when(tokens.signedInAt("session")).thenReturn(signedIn);

    assertThat(controller.export(user(id)).getBody()).containsEntry("format", "x");
    var erased =
        controller.erase(
            new AdminEraseRequest("alice@sovkora.com"),
            new UsernamePasswordAuthenticationToken(user(id), "session", List.of()));

    assertThat(erased.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    verify(accounts).eraseOwn(person, "alice@sovkora.com", signedIn);
  }
}
