package com.krizaka.users.persistence.domain.ports;

import com.krizaka.users.persistence.domain.model.AdminAuditRow;
import com.krizaka.users.persistence.domain.model.AdminUserRow;
import java.util.List;
import java.util.Optional;

/** Persistence port of the administration: account search and state, and its audit trail. */
public interface AdminUserPersistenceProvider {

  /**
   * A page of accounts whose username or e-mail contains {@code query} (blank = all), newest first.
   */
  List<AdminUserRow> search(String query, int page, int size);

  long count(String query);

  Optional<AdminUserRow> find(String id);

  /**
   * Enabled accounts holding {@code ROLE_ADMIN}, locked until the end of the transaction: what is
   * decided on the count stays true.
   */
  long countEnabledAdmins();

  /** Locks the account alone until the end of the transaction. */
  void lock(String id);

  /**
   * Locks the account and every enabled administrator until the end of the transaction, in one
   * order: what is read after it stays true, and two erasures at once cannot wait for each other.
   */
  void lockForErasure(String id);

  void setEnabled(String id, boolean enabled);

  /** Grants or withdraws {@code ROLE_ADMIN}. */
  void setAdmin(String id, boolean admin);

  /**
   * Deletes the account; the identity context's tables cascade (authorities, tokens, profile,
   * keys), and the password resets asked for its e-mail go with it.
   */
  void delete(String id);

  void appendAudit(
      String actorId, String actorLabel, String action, String targetId, String detail);

  /**
   * A line for an action that did not happen ({@code refused}, {@code failed}), written in the
   * transaction of the action: the caller commits on its refusals ({@code noRollbackFor}). A
   * transaction of its own would need a second connection while the first holds its locks, and a
   * few refusals at once would empty the pool.
   */
  void appendAuditOutcome(
      String actorId,
      String actorLabel,
      String action,
      String targetId,
      String detail,
      String outcome);

  /**
   * The latest lines of the trail, newest first; with {@code targetId}, only those about that
   * account.
   */
  List<AdminAuditRow> recentAudit(String targetId, int limit);

  /** Removes the person from the lines they acted in: the label becomes {@code deleted account}. */
  void anonymiseAudit(String actorId);

  /** How old a sign-in may be, in minutes, for an action that asks for a recent one. */
  int recentSignInMaxAgeMinutes();

  void saveRecentSignInMaxAgeMinutes(int minutes);
}
