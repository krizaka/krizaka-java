package com.krizaka.users.domain.ports.inbound;

import com.krizaka.users.domain.exception.InvalidRequestException;
import com.krizaka.users.domain.model.AdminActor;
import com.krizaka.users.domain.model.AdminAuditEntry;
import com.krizaka.users.domain.model.AdminUserPage;
import com.krizaka.users.domain.model.AdminUserView;
import com.krizaka.users.domain.model.RateLimitInfo;
import com.krizaka.users.domain.model.signin.RecentSignInPolicy;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The administration of accounts: list and search, suspend and restore, the administrator role, Law
 * 25 export and erasure of the identity context's data — every action audited. An administrator
 * never uses these powers on their own account; what a person does with their own ({@link
 * #exportOwn}, {@link #eraseOwn}) is the same export and the same erasure, with them as its author.
 */
public interface AdminUserService {

  AdminUserPage list(String query, int page, int size);

  AdminUserView get(String id);

  /** Disables the account: it can no longer sign in or use a key. */
  AdminUserView suspend(AdminActor actor, String id);

  AdminUserView restore(AdminActor actor, String id);

  /** Grants or withdraws the administrator role; the last administrator keeps it. */
  AdminUserView setAdmin(AdminActor actor, String id, boolean admin);

  /**
   * Law 25 portability of what the identity context holds: the account and the audit lines about
   * it.
   */
  Map<String, Object> export(AdminActor actor, String id);

  /**
   * Law 25 erasure of the identity context's data (the account, its authorities, tokens, profile
   * and keys). The records other contexts keep under the same opaque id (jobs, wallets) are theirs
   * to purge.
   */
  void erase(AdminActor actor, String id, String confirmEmail);

  /**
   * The same export, asked by the person the account belongs to; an administrator's label is not
   * theirs to read.
   */
  Map<String, Object> exportOwn(AdminActor person);

  /**
   * The same erasure, asked by the person the account belongs to. Refused for a product's service
   * account, the last administrator, another e-mail than the account's, or a sign-in older than
   * {@link #recentSignInPolicy()}.
   *
   * @param signedInAt when the person signed in, {@link Instant#EPOCH} when nothing proves it
   */
  void eraseOwn(AdminActor person, String confirmEmail, Instant signedInAt);

  /** How old a sign-in may be for {@link #eraseOwn}. */
  RecentSignInPolicy recentSignInPolicy();

  /** Replaces the policy; audited with the old and the new value. */
  RecentSignInPolicy updateRecentSignInPolicy(AdminActor actor, RecentSignInPolicy policy);

  /** The latest audit lines, newest first; {@code targetId} limits them to one account. */
  List<AdminAuditEntry> audit(String targetId, int limit);

  /** A rate-limit tier's row, empty when it does not exist. */
  Optional<RateLimitInfo> rateLimit(String tierKey);

  /**
   * Sets the tier's daily request quota, or clears it with {@code null} (the edge's default then
   * applies). Audited with the old and the new value.
   *
   * @return the updated row, empty when the tier does not exist
   * @throws InvalidRequestException when the quota is outside {@link
   *     RateLimitInfo#MIN_DAILY_REQUESTS}..{@link RateLimitInfo#MAX_DAILY_REQUESTS}
   */
  Optional<RateLimitInfo> setDailyRequests(AdminActor actor, String tierKey, Integer dailyRequests);
}
