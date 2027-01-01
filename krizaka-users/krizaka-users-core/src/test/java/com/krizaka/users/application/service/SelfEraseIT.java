package com.krizaka.users.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.krizaka.test.container.AbstractContainerIntegrationTest;
import com.krizaka.users.domain.exception.AdminActionRefusedException;
import com.krizaka.users.domain.exception.InvalidRequestException;
import com.krizaka.users.domain.exception.ServiceAccountProtectedException;
import com.krizaka.users.domain.exception.UserNotFoundException;
import com.krizaka.users.domain.model.AdminActor;
import com.krizaka.users.domain.model.AdminAuditEntry;
import com.krizaka.users.domain.model.signin.RecentSignInPolicy;
import com.krizaka.users.domain.ports.inbound.AdminUserService;
import java.sql.DriverManager;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;

/**
 * A person erases and exports their own account on the identity context's <b>real</b> tables, in a
 * schema of its own (krizaka-internal#8743).
 */
@SpringBootTest(
    classes = AdminUserEraseIT.Wiring.class,
    properties = {
      "krizaka.messaging.consumer.enabled=false",
      "krizaka.messaging.outbox.enabled=false",
      "spring.flyway.enabled=false",
      "spring.jpa.hibernate.ddl-auto=none",
      "spring.datasource.hikari.schema=self_erase",
      // The pool of the service (DataSourceConfig), with a short wait so a starved one fails fast.
      "spring.datasource.hikari.maximum-pool-size=5",
      "spring.datasource.hikari.connection-timeout=3000",
      "spring.autoconfigure.exclude=org.springframework.boot.rabbitmq.autoconfigure.RabbitAutoConfiguration"
    })
class SelfEraseIT extends AbstractContainerIntegrationTest {

  private static final AdminActor PAT = new AdminActor("p-1", "pat@example.test");

  @Autowired AdminUserService service;
  @Autowired JdbcTemplate jdbc;

  @BeforeAll
  static void createTheRealTables() throws Exception {
    try (var connection =
        DriverManager.getConnection(
            postgres().getJdbcUrl(), postgres().getUsername(), postgres().getPassword())) {
      try (var statement = connection.createStatement()) {
        statement.execute("DROP SCHEMA IF EXISTS self_erase CASCADE");
        statement.execute("CREATE SCHEMA self_erase");
      }
      connection.setSchema("self_erase");
      for (String script :
          List.of("V1__users_baseline.sql", "V6__login_lockout.sql", "V10__account_settings.sql")) {
        ScriptUtils.executeSqlScript(connection, new ClassPathResource("/db/migration/" + script));
      }
    }
  }

  @BeforeEach
  void startFromNobody() {
    jdbc.update("DELETE FROM users");
    jdbc.update("DELETE FROM password_resets");
    jdbc.update("DELETE FROM admin_audit");
    jdbc.update("UPDATE account_settings SET recent_sign_in_minutes = 10");
  }

  private void user(String id, String username, String email, String role) {
    jdbc.update(
        "INSERT INTO users (id, username, email, enabled) VALUES (?, ?, ?, TRUE)",
        id,
        username,
        email);
    jdbc.update("INSERT INTO authorities (user_id, authority_name) VALUES (?, ?)", id, role);
  }

  private long rows(String sql) {
    return jdbc.queryForObject("SELECT count(*) FROM " + sql, Long.class);
  }

  private static void assertRefused(Runnable erase, String code) {
    assertThatThrownBy(erase::run)
        .isInstanceOfSatisfying(
            AdminActionRefusedException.class, e -> assertThat(e.code()).isEqualTo(code));
  }

  @Test
  void erasesOwnAccount() {
    user("p-1", "pat", "pat@example.test", "ROLE_USER");
    user("q-1", "quinn", "quinn@example.test", "ROLE_USER");
    jdbc.update(
        "INSERT INTO api_keys (id, user_id, name, key_prefix, key_hash) VALUES"
            + " ('k1', 'p-1', 'mine', 'oz_live_abcd', 'hash-k1')");
    jdbc.update(
        "INSERT INTO password_resets (id, email, token_hash, expires_at) VALUES"
            + " ('r1', 'Pat@example.test', 'hash-r1', now()),"
            + " ('r2', 'quinn@example.test', 'hash-r2', now())");

    service.eraseOwn(PAT, " PAT@example.test ", Instant.now());

    assertThat(rows("users WHERE id = 'p-1'")).isZero();
    // A session is accepted only while its account is found, and the keys are gone with it.
    assertThat(rows("authorities WHERE user_id = 'p-1'")).isZero();
    assertThat(rows("api_keys WHERE user_id = 'p-1'")).isZero();
    assertThat(jdbc.queryForList("SELECT id FROM password_resets", String.class))
        .containsExactly("r2");
    assertThat(rows("users WHERE id = 'q-1'")).isEqualTo(1);
    assertThat(
            jdbc.queryForList(
                "SELECT actor_id || '|' || actor_label || '|' || target_id || '|' || outcome"
                    + " FROM admin_audit WHERE action = 'admin.account_deleted'",
                String.class))
        .containsExactly("p-1|deleted account|p-1|ok");
    assertThat(rows("admin_audit WHERE actor_label LIKE '%@%'")).isZero();
  }

  @Test
  void refusesWithoutProof() {
    user("p-1", "pat", "pat@example.test", "ROLE_USER");
    Instant now = Instant.now();

    assertRefused(() -> service.eraseOwn(PAT, "other@example.test", now), "CONFIRM_MISMATCH");
    assertRefused(
        () -> service.eraseOwn(PAT, "pat@example.test", now.minus(Duration.ofMinutes(11))),
        "SIGN_IN_AGAIN");
    assertRefused(() -> service.eraseOwn(PAT, "pat@example.test", Instant.EPOCH), "SIGN_IN_AGAIN");

    assertThat(rows("users WHERE id = 'p-1'")).isEqualTo(1);
    assertThat(rows("admin_audit WHERE outcome = 'refused'")).isEqualTo(3);
  }

  @Test
  void refusesLastAdministrator() {
    user("p-1", "pat", "pat@example.test", "ROLE_ADMIN");
    user("svc-1", "svc_folioviv", "svc@example.test", "ROLE_USER");
    AdminActor product = new AdminActor("svc-1", "svc@example.test");

    // Said at once: signing in again would change nothing.
    for (Instant signedInAt : List.of(Instant.now(), Instant.EPOCH)) {
      assertRefused(() -> service.eraseOwn(PAT, "pat@example.test", signedInAt), "LAST_ADMIN");
    }
    assertThatThrownBy(() -> service.eraseOwn(product, "svc@example.test", Instant.EPOCH))
        .isInstanceOfSatisfying(
            ServiceAccountProtectedException.class,
            e -> assertThat(e.code()).isEqualTo("SERVICE_ACCOUNT_PROTECTED"));

    assertThat(rows("users")).isEqualTo(2);
  }

  @Test
  void asManyRefusalsAtOnceAsTheServiceHasConnectionsAllAnswer() throws Exception {
    user("p-1", "pat", "pat@example.test", "ROLE_USER");
    int atOnce = 10;
    var start = new CyclicBarrier(atOnce);
    Callable<String> wrongEmail =
        () -> {
          start.await();
          try {
            service.eraseOwn(PAT, "other@example.test", Instant.now());
            return "erased";
          } catch (AdminActionRefusedException refused) {
            return refused.code();
          }
        };
    try (var clicks = Executors.newFixedThreadPool(atOnce)) {
      for (var answer : clicks.invokeAll(Collections.nCopies(atOnce, wrongEmail))) {
        assertThat(answer.get()).isEqualTo("CONFIRM_MISMATCH");
      }
    }
    assertThat(rows("admin_audit WHERE detail = 'CONFIRM_MISMATCH' AND outcome = 'refused'"))
        .isEqualTo(atOnce);
  }

  @Test
  void twoLastAdministratorsLeavingAtOnceKeepOne() throws Exception {
    AdminActor quinn = new AdminActor("q-1", "quinn@example.test");
    for (int round = 0; round < 10; round++) {
      startFromNobody();
      user("p-1", "pat", "pat@example.test", "ROLE_ADMIN");
      user("q-1", "quinn", "quinn@example.test", "ROLE_ADMIN");
      var start = new CyclicBarrier(2);
      try (var people = Executors.newFixedThreadPool(2)) {
        List<Callable<Boolean>> both =
            List.of(() -> leaves(PAT, start), () -> leaves(quinn, start));
        int left = 0;
        for (var outcome : people.invokeAll(both)) {
          left += Boolean.TRUE.equals(outcome.get()) ? 1 : 0;
        }
        assertThat(left).isEqualTo(1);
      }
      assertThat(rows("users")).isEqualTo(1);
    }
  }

  @Test
  void onePersonErasingTwiceAtOnceLeavesOneLineAndNoEmail() throws Exception {
    for (int round = 0; round < 10; round++) {
      startFromNobody();
      user("p-1", "pat", "pat@example.test", "ROLE_USER");
      var start = new CyclicBarrier(3);
      try (var clicks = Executors.newFixedThreadPool(3)) {
        List<Callable<Boolean>> all =
            List.of(
                () -> leaves(PAT, start),
                () -> leaves(PAT, start),
                () -> {
                  start.await();
                  try {
                    service.exportOwn(PAT);
                  } catch (UserNotFoundException alreadyGone) {
                    return false;
                  }
                  return false;
                });
        int erased = 0;
        for (var outcome : clicks.invokeAll(all)) {
          erased += Boolean.TRUE.equals(outcome.get()) ? 1 : 0;
        }
        assertThat(erased).isEqualTo(1);
      }
      assertThat(rows("admin_audit WHERE action = 'admin.account_deleted' AND outcome = 'ok'"))
          .isEqualTo(1);
      assertThat(rows("admin_audit WHERE actor_label LIKE '%@%'")).isZero();
    }
  }

  @Test
  @SuppressWarnings("unchecked")
  void theExportSignsEachLineByWhoDidIt() {
    user("p-1", "pat", "pat@example.test", "ROLE_USER");
    jdbc.update(
        "INSERT INTO admin_audit (actor_id, actor_label, action, target_id, outcome) VALUES"
            + " ('p-1', 'user', 'credential.grant.issued', 'p-1', 'ok'),"
            + " (NULL, 'studio', 'credential.used', 'p-1', 'ok'),"
            + " ('a-1', 'admin@example.test', 'admin.user_restored', 'p-1', 'ok')");

    var audit = (List<AdminAuditEntry>) service.exportOwn(PAT).get("audit");

    assertThat(audit)
        .extracting(line -> line.action() + " by " + line.actor())
        .containsExactlyInAnyOrder(
            "credential.grant.issued by user",
            "credential.used by studio",
            "admin.user_restored by someone else");
  }

  private boolean leaves(AdminActor person, CyclicBarrier start) throws Exception {
    start.await();
    try {
      service.eraseOwn(person, person.label(), Instant.now());
      return true;
    } catch (AdminActionRefusedException | UserNotFoundException tooLate) {
      return false;
    }
  }

  @Test
  @SuppressWarnings("unchecked")
  void exportsOwnDataWithoutTheAdministratorsEmail() {
    user("p-1", "pat", "pat@example.test", "ROLE_USER");
    service.suspend(new AdminActor("a-1", "admin@example.test"), "p-1");
    service.exportOwn(PAT);

    var export = service.exportOwn(PAT);

    assertThat(export.toString()).contains("pat@example.test").doesNotContain("admin@example.test");
    assertThat((List<AdminAuditEntry>) export.get("audit"))
        .extracting(AdminAuditEntry::actor)
        .contains("someone else", "pat@example.test");
  }

  @Test
  void anAdministratorChangesHowOldASignInMayBe() {
    user("p-1", "pat", "pat@example.test", "ROLE_USER");
    AdminActor admin = new AdminActor("a-1", "admin@example.test");
    assertThat(service.recentSignInPolicy().maxAge()).isEqualTo(Duration.ofMinutes(10));

    service.updateRecentSignInPolicy(admin, new RecentSignInPolicy(Duration.ofMinutes(60)));

    assertThat(
            jdbc.queryForList(
                "SELECT detail FROM admin_audit WHERE action = 'identity.recent_sign_in_changed'",
                String.class))
        .containsExactly("from=PT10M to=PT1H");
    service.eraseOwn(PAT, "pat@example.test", Instant.now().minus(Duration.ofMinutes(50)));
    assertThat(rows("users")).isZero();
    for (long minutes : new long[] {0, 61}) {
      Duration outside = Duration.ofMinutes(minutes);
      assertThatThrownBy(() -> new RecentSignInPolicy(outside))
          .isInstanceOf(InvalidRequestException.class);
    }
  }
}
