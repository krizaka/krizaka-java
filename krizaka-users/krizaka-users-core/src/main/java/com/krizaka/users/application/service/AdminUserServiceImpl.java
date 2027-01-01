package com.krizaka.users.application.service;

import com.krizaka.users.domain.exception.AdminActionRefusedException;
import com.krizaka.users.domain.exception.InvalidRequestException;
import com.krizaka.users.domain.exception.ServiceAccountProtectedException;
import com.krizaka.users.domain.exception.UserNotFoundException;
import com.krizaka.users.domain.model.AdminActor;
import com.krizaka.users.domain.model.AdminAuditEntry;
import com.krizaka.users.domain.model.AdminUserPage;
import com.krizaka.users.domain.model.AdminUserView;
import com.krizaka.users.domain.model.RateLimitInfo;
import com.krizaka.users.domain.model.signin.RecentSignInPolicy;
import com.krizaka.users.domain.ports.inbound.AdminUserService;
import com.krizaka.users.domain.ports.inbound.OrganizationService;
import com.krizaka.users.domain.ports.outbound.AdminUserRepositoryPort;
import com.krizaka.users.persistence.domain.model.RateLimitDto;
import com.krizaka.users.persistence.domain.ports.RateLimitPersistenceProvider;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implements {@link AdminUserService}: the rules, then the audit line. A refusal is thrown before
 * any « ok » line and commits, so its own audit line stays.
 */
@Service
@Transactional(noRollbackFor = {AdminActionRefusedException.class, UserNotFoundException.class})
class AdminUserServiceImpl implements AdminUserService {

  private static final int MAX_PAGE_SIZE = 100;
  private static final int MAX_AUDIT = 500;
  private static final String EXPORTED = "admin.account_exported";
  private static final String DELETED = "admin.account_deleted";

  /** What the trail calls a person who is gone ({@code anonymiseAudit} writes the same words). */
  private static final String DELETED_ACCOUNT = "deleted account";

  private final AdminUserRepositoryPort repository;
  private final RateLimitPersistenceProvider rateLimits;
  private final Clock clock;

  @Autowired
  AdminUserServiceImpl(
      AdminUserRepositoryPort repository, RateLimitPersistenceProvider rateLimits) {
    this(repository, rateLimits, Clock.systemUTC());
  }

  AdminUserServiceImpl(
      AdminUserRepositoryPort repository, RateLimitPersistenceProvider rateLimits, Clock clock) {
    this.repository = Objects.requireNonNull(repository, "AdminUserRepositoryPort");
    this.rateLimits = Objects.requireNonNull(rateLimits, "RateLimitPersistenceProvider");
    this.clock = clock;
  }

  @Override
  @Transactional(readOnly = true)
  public AdminUserPage list(String query, int page, int size) {
    int safePage = Math.max(0, page);
    int safeSize = Math.min(MAX_PAGE_SIZE, Math.max(1, size));
    return new AdminUserPage(
        repository.search(query, safePage, safeSize), repository.count(query), safePage, safeSize);
  }

  @Override
  @Transactional(readOnly = true)
  public AdminUserView get(String id) {
    return repository.find(id).orElseThrow(() -> new UserNotFoundException(id));
  }

  private AdminUserView doSuspend(AdminActor actor, String id) {
    AdminUserView user = get(id);
    refuseSelf(actor, id);
    if (user.admin() && user.enabled() && repository.countEnabledAdmins() <= 1) {
      throw new AdminActionRefusedException("LAST_ADMIN", "The last administrator keeps the role");
    }
    repository.setEnabled(id, false);
    AdminUserView suspended = get(id);
    repository.appendAudit(actor.id(), actor.label(), "admin.user_suspended", id, null);
    return suspended;
  }

  private AdminUserView doRestore(AdminActor actor, String id) {
    get(id);
    repository.setEnabled(id, true);
    AdminUserView restored = get(id);
    repository.appendAudit(actor.id(), actor.label(), "admin.user_restored", id, null);
    return restored;
  }

  private AdminUserView doSetAdmin(AdminActor actor, String id, boolean admin) {
    AdminUserView user = get(id);
    if (user.admin() == admin) {
      return user;
    }
    refuseSelf(actor, id);
    if (!admin && user.enabled() && repository.countEnabledAdmins() <= 1) {
      throw new AdminActionRefusedException("LAST_ADMIN", "The last administrator keeps the role");
    }
    repository.setAdmin(id, admin);
    AdminUserView changed = get(id);
    repository.appendAudit(
        actor.id(),
        actor.label(),
        "admin.user_role_changed",
        id,
        admin ? "ADMIN granted" : "ADMIN withdrawn");
    return changed;
  }

  private Map<String, Object> doExport(
      AdminActor actor, String id, java.util.function.Supplier<List<AdminAuditEntry>> audit) {
    AdminUserView user = get(id);
    List<AdminAuditEntry> trail = audit.get();
    repository.appendAudit(actor.id(), actor.label(), EXPORTED, id, null);
    Map<String, Object> out = new LinkedHashMap<>();
    out.put("format", "krizaka-identity-export/1");
    out.put("exportedAt", Instant.now().toString());
    Map<String, Object> account = new LinkedHashMap<>();
    account.put("id", user.id());
    account.put("username", user.username());
    account.put("email", user.email());
    account.put("enabled", user.enabled());
    account.put("provider", user.provider());
    account.put("authorities", user.authorities().stream().sorted().toList());
    account.put("createdAt", user.createdAt() == null ? null : user.createdAt().toString());
    out.put("account", account);
    out.put("audit", trail);
    return out;
  }

  /** The account to erase, held until the end: an erasure already under way is waited for. */
  private AdminUserView lockedForErasure(String id) {
    repository.lockForErasure(id);
    return get(id);
  }

  private void refuseProtected(AdminUserView user) {
    // A product's service account holds the key it calls Sovkora with; erasing it (and, by cascade,
    // its keys) is not an admin action (krizaka-internal#3214). No override exists: nobody needs
    // one.
    if (user.username() != null
        && user.username().startsWith(OrganizationService.SERVICE_ACCOUNT_PREFIX)) {
      throw new ServiceAccountProtectedException(
          ServiceAccountProtectedException.ACCOUNT_PROTECTED,
          "The service account of a product is not erased");
    }
    if (user.admin() && user.enabled() && repository.countEnabledAdmins() <= 1) {
      throw new AdminActionRefusedException("LAST_ADMIN", "The last administrator keeps the role");
    }
  }

  /** The one erasure, whoever asks for it: {@code author} signs the line that stays. */
  private void doErase(AdminActor author, AdminUserView user, String confirmEmail) {
    String id = user.id();
    String typed = confirmEmail == null ? "" : confirmEmail.trim().toLowerCase(Locale.ROOT);
    if (!typed.equals(user.email().toLowerCase(Locale.ROOT))) {
      throw new AdminActionRefusedException(
          "CONFIRM_MISMATCH", "The e-mail typed does not match the account");
    }
    repository.anonymiseAudit(id);
    repository.delete(id);
    repository.appendAudit(author.id(), author.label(), DELETED, id, null);
  }

  @Override
  public AdminUserView suspend(AdminActor actor, String id) {
    return audited(actor, "admin.user_suspended", id, () -> doSuspend(actor, id));
  }

  @Override
  public AdminUserView restore(AdminActor actor, String id) {
    return audited(actor, "admin.user_restored", id, () -> doRestore(actor, id));
  }

  @Override
  public AdminUserView setAdmin(AdminActor actor, String id, boolean admin) {
    return audited(actor, "admin.user_role_changed", id, () -> doSetAdmin(actor, id, admin));
  }

  @Override
  public Map<String, Object> export(AdminActor actor, String id) {
    return audited(
        actor,
        EXPORTED,
        id,
        () -> doExport(actor, id, () -> repository.recentAudit(id, MAX_AUDIT)));
  }

  @Override
  public void erase(AdminActor actor, String id, String confirmEmail) {
    audited(
        actor,
        DELETED,
        id,
        () -> {
          AdminUserView user = lockedForErasure(id);
          refuseSelf(actor, id);
          refuseProtected(user);
          doErase(actor, user, confirmEmail);
          return null;
        });
  }

  @Override
  public Map<String, Object> exportOwn(AdminActor person) {
    return audited(
        person,
        EXPORTED,
        person.id(),
        () -> {
          // Held, so an erasure at the same moment cannot pass between the read and the audit line.
          repository.lock(person.id());
          return doExport(
              person, person.id(), () -> repository.recentAuditFor(person.id(), MAX_AUDIT));
        });
  }

  @Override
  public void eraseOwn(AdminActor person, String confirmEmail, Instant signedInAt) {
    audited(
        person,
        DELETED,
        person.id(),
        () -> {
          AdminUserView user = lockedForErasure(person.id());
          refuseProtected(user);
          if (!repository.recentSignInPolicy().accepts(signedInAt, clock.instant())) {
            throw new AdminActionRefusedException(
                "SIGN_IN_AGAIN", "Sign in again to erase your account");
          }
          doErase(new AdminActor(person.id(), DELETED_ACCOUNT), user, confirmEmail);
          return null;
        });
  }

  @Override
  @Transactional(readOnly = true)
  public RecentSignInPolicy recentSignInPolicy() {
    return repository.recentSignInPolicy();
  }

  @Override
  public RecentSignInPolicy updateRecentSignInPolicy(AdminActor actor, RecentSignInPolicy policy) {
    RecentSignInPolicy old = repository.recentSignInPolicy();
    repository.saveRecentSignInPolicy(policy);
    repository.appendAudit(
        actor.id(),
        actor.label(),
        "identity.recent_sign_in_changed",
        "recent-sign-in",
        "from=" + old.maxAge() + " to=" + policy.maxAge());
    return policy;
  }

  /**
   * Runs an administration action and audits what did not happen as well as what did (ADR-085): a
   * refusal (the last administrator, one's own account, a wrong confirmation) is a {@code refused}
   * line, an unknown account a {@code failed} one, both committed with the refusal.
   */
  private <T> T audited(
      AdminActor actor, String action, String id, java.util.function.Supplier<T> body) {
    try {
      return body.get();
    } catch (AdminActionRefusedException refused) {
      repository.appendAuditOutcome(
          actor.id(), actor.label(), action, id, refused.code(), "refused");
      throw refused;
    } catch (UserNotFoundException missing) {
      // One's own account is missing because it was just erased: nothing would anonymise this line.
      String label = actor.id().equals(id) ? DELETED_ACCOUNT : actor.label();
      repository.appendAuditOutcome(actor.id(), label, action, id, "not_found", "failed");
      throw missing;
    }
  }

  @Override
  @Transactional(readOnly = true)
  public List<AdminAuditEntry> audit(String targetId, int limit) {
    return repository.recentAudit(
        targetId == null || targetId.isBlank() ? null : targetId,
        Math.min(MAX_AUDIT, Math.max(1, limit)));
  }

  private static void refuseSelf(AdminActor actor, String id) {
    if (actor.id().equals(id)) {
      throw new AdminActionRefusedException("SELF", "You cannot do this to your own account");
    }
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<RateLimitInfo> rateLimit(String tierKey) {
    return rateLimits.findById(tierKey).map(AdminUserServiceImpl::toInfo);
  }

  @Override
  public Optional<RateLimitInfo> setDailyRequests(
      AdminActor actor, String tierKey, Integer dailyRequests) {
    if (dailyRequests != null
        && (dailyRequests < RateLimitInfo.MIN_DAILY_REQUESTS
            || dailyRequests > RateLimitInfo.MAX_DAILY_REQUESTS)) {
      throw new InvalidRequestException(
          "dailyRequests must be between "
              + RateLimitInfo.MIN_DAILY_REQUESTS
              + " and "
              + RateLimitInfo.MAX_DAILY_REQUESTS);
    }
    return rateLimits
        .findById(tierKey)
        .map(
            before -> {
              RateLimitDto after = rateLimits.updateDailyRequests(tierKey, dailyRequests);
              repository.appendAudit(
                  actor.id(),
                  actor.label(),
                  "identity.rate_limit_daily_requests_changed",
                  tierKey,
                  "from=" + quota(before.dailyRequests()) + " to=" + quota(dailyRequests));
              return toInfo(after);
            });
  }

  private static String quota(Integer dailyRequests) {
    return dailyRequests == null ? "default" : dailyRequests.toString();
  }

  private static RateLimitInfo toInfo(RateLimitDto dto) {
    return new RateLimitInfo(
        dto.tierKey(), dto.requestsPerMinute(), dto.concurrentJobs(), dto.dailyRequests());
  }
}
