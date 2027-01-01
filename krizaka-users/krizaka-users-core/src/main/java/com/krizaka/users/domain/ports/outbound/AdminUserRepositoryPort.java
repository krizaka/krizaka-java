package com.krizaka.users.domain.ports.outbound;

import com.krizaka.users.domain.model.AdminAuditEntry;
import com.krizaka.users.domain.model.AdminUserView;
import com.krizaka.users.domain.model.signin.RecentSignInPolicy;
import java.util.List;
import java.util.Optional;

/** Outbound port of the administration: account search and state, and the audit trail. */
public interface AdminUserRepositoryPort {

  List<AdminUserView> search(String query, int page, int size);

  long count(String query);

  Optional<AdminUserView> find(String id);

  /** Locks them until the end of the transaction, so a decision on the count stays true. */
  long countEnabledAdmins();

  /** Locks the account alone until the end of the transaction. */
  void lock(String id);

  /** Locks the account and the enabled administrators until the end of the transaction. */
  void lockForErasure(String id);

  void setEnabled(String id, boolean enabled);

  void setAdmin(String id, boolean admin);

  void delete(String id);

  void appendAudit(
      String actorId, String actorLabel, String action, String targetId, String detail);

  /**
   * An audit line for an action that did not happen: {@code outcome} is {@code refused} or {@code
   * failed}. It joins the caller's transaction, which must commit on that refusal.
   */
  void appendAuditOutcome(
      String actorId,
      String actorLabel,
      String action,
      String targetId,
      String detail,
      String outcome);

  List<AdminAuditEntry> recentAudit(String targetId, int limit);

  /**
   * The same lines as the person may read them: what another account did is signed {@code someone
   * else}, because its label is that account's e-mail or name.
   */
  List<AdminAuditEntry> recentAuditFor(String personId, int limit);

  void anonymiseAudit(String actorId);

  RecentSignInPolicy recentSignInPolicy();

  void saveRecentSignInPolicy(RecentSignInPolicy policy);
}
