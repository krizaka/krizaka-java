package com.krizaka.users.domain.ports.inbound;

import com.krizaka.users.domain.model.User;
import java.time.Instant;

/**
 * Issues claims-enriched session JWTs (MICROSERVICES_TARGET_ARCHITECTURE Phase 2): downstream
 * services authorize locally from the claims ({@code sub}, roles, tier) — the hot path never makes
 * a synchronous identity hop.
 */
public interface TokenService {

  /**
   * Issues the session of a person who has just proved who they are (password, identity provider):
   * it carries the moment of the sign-in ({@code auth_time}).
   *
   * @param user the person who signed in
   * @return the compact JWT
   */
  String issueAtSignIn(User user);

  /**
   * Issues a signed session token for an authenticated user who did not sign in for it (an API key
   * exchanged by the edge): it never counts as a recent sign-in.
   *
   * @param user the authenticated user
   * @return the compact JWT (treated as an opaque bearer token by every client)
   */
  String issue(User user);

  /**
   * The moment of the sign-in a session comes from.
   *
   * @param token what authenticated the request
   * @return {@link Instant#EPOCH} when nobody signed in for it: an API key, or the session the edge
   *     exchanged one for
   */
  Instant signedInAt(String token);
}
