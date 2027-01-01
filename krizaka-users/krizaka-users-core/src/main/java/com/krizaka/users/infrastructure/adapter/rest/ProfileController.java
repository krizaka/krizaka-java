package com.krizaka.users.infrastructure.adapter.rest;

import com.krizaka.users.domain.model.AdminActor;
import com.krizaka.users.domain.model.User;
import com.krizaka.users.domain.ports.inbound.AdminUserService;
import com.krizaka.users.domain.ports.inbound.IdentityService;
import com.krizaka.users.domain.ports.inbound.TokenService;
import com.krizaka.users.infrastructure.adapter.rest.dto.AdminEraseRequest;
import com.krizaka.users.infrastructure.adapter.rest.dto.UserDescriptor;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for the authenticated user's {@code profile} resource.
 *
 * <p>Replaces the former GraphQL {@code me} query and {@code updatePreferences} mutation (REST-only
 * transport consolidation, ADR-028). Identity domain models are mapped to {@link UserDescriptor}
 * DTOs at the boundary [ERR-102].
 */
@RestController
@RequestMapping("/api/v1/profile")
public class ProfileController {

  private final IdentityService identityService;
  private final AdminUserService accounts;
  private final TokenService tokens;

  public ProfileController(
      IdentityService identityService, AdminUserService accounts, TokenService tokens) {
    this.identityService =
        Objects.requireNonNull(identityService, "IdentityService must not be null");
    this.accounts = accounts;
    this.tokens = tokens;
  }

  /** Returns the authenticated user's profile. */
  @GetMapping
  public ResponseEntity<UserDescriptor> me(@AuthenticationPrincipal User user) {
    return ResponseEntity.ok(toDescriptor(user));
  }

  /** Updates the authenticated user's preference map and returns the refreshed profile. */
  @PutMapping("/preferences")
  public ResponseEntity<UserDescriptor> updatePreferences(
      @RequestBody Map<String, Object> preferences, @AuthenticationPrincipal User user) {
    User updated = identityService.updatePreferences(user.id().toString(), preferences);
    return ResponseEntity.ok(toDescriptor(updated));
  }

  /** The name the signed-in person wants to be shown under. */
  public record CorrectNameRequest(String username) {}

  /** Corrects the signed-in person's name: 400 out of bounds, 409 when another account has it. */
  @PatchMapping
  public ResponseEntity<UserDescriptor> correctName(
      @RequestBody CorrectNameRequest request, @AuthenticationPrincipal User user) {
    return ResponseEntity.ok(
        toDescriptor(identityService.correctName(user.id().toString(), request.username())));
  }

  /** What the identity context holds about the signed-in person (Law 25 portability). */
  @GetMapping("/export")
  public ResponseEntity<Map<String, Object>> export(@AuthenticationPrincipal User user) {
    return ResponseEntity.ok(accounts.exportOwn(person(user)));
  }

  /**
   * Erases the signed-in person's own account: 409 with a code when the e-mail typed is another
   * one, the sign-in is too old ({@code SIGN_IN_AGAIN}), or the account is protected.
   */
  @DeleteMapping
  public ResponseEntity<Void> erase(
      @RequestBody AdminEraseRequest request, Authentication authentication) {
    User user = (User) authentication.getPrincipal();
    accounts.eraseOwn(
        person(user),
        request.confirmEmail(),
        tokens.signedInAt(String.valueOf(authentication.getCredentials())));
    return ResponseEntity.noContent().build();
  }

  private static AdminActor person(User user) {
    return new AdminActor(user.id().toString(), user.email());
  }

  private static UserDescriptor toDescriptor(User user) {
    return new UserDescriptor(
        user.id().toString(),
        user.username(),
        user.email(),
        List.copyOf(user.authorities()),
        user.preferences());
  }
}
