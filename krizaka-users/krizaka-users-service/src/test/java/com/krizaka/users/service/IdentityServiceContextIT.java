package com.krizaka.users.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import com.krizaka.test.container.AbstractContainerIntegrationTest;
import com.krizaka.users.domain.exception.ServiceAccountProtectedException;
import com.krizaka.users.domain.model.OrganizationActor;
import com.krizaka.users.domain.model.User;
import com.krizaka.users.domain.ports.inbound.ApiKeyService;
import com.krizaka.users.domain.ports.inbound.OrganizationService;
import com.krizaka.users.domain.ports.inbound.TokenService;
import com.krizaka.users.domain.ports.outbound.UserRepositoryPort;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The whole identity service, started the way it is deployed (its own {@code application.yml}, the
 * connection built by {@code DataSourceConfig}, JPA, schema untouched, on the real tables of {@code
 * db/migration/V1__users_baseline.sql}), and the administration through its real HTTP chain: an
 * administrator's token opens {@code /api/v1/admin/users}, a user's does not, and every action
 * leaves its audit line. A change of bean or filter that stops the service from starting fails
 * here, not in the deployment (krizaka-users#18, sovkora#users-context-load).
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "spring.jpa.hibernate.ddl-auto=none",
      "krizaka.messaging.outbox.enabled=false",
      "krizaka.messaging.consumer.enabled=false",
      "krizaka.users.crypto.key=test-crypto-key-0123456789abcdef!",
      "krizaka.users.crypto.salt=0123456789abcdef",
      "management.tracing.enabled=false",
      "AUTH_PASSWORD_BREACH_CHECK=false",
      "krizaka.users.jwt.secret=it-identity-jwt-secret-256bit-0123456789",
      "krizaka.users.vault.key=BwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwcHBwc=",
      "spring.security.oauth2.client.registration.github.client-id=gh-test-id",
      "spring.security.oauth2.client.registration.github.client-secret=gh-clear-value-0123"
    })
class IdentityServiceContextIT extends AbstractContainerIntegrationTest {

  private static final HttpClient HTTP = HttpClient.newHttpClient();

  private static final String HASH_OF = "SELECT password_hash FROM users WHERE id = ?";

  @LocalServerPort int port;
  @Autowired JdbcTemplate jdbc;
  @Autowired TokenService tokens;
  @Autowired UserRepositoryPort users;
  @Autowired PasswordEncoder passwords;
  @Autowired PlatformTransactionManager transactions;
  @Autowired ApiKeyService apiKeys;
  @Autowired OrganizationService organizations;

  @DynamicPropertySource
  static void connection(DynamicPropertyRegistry registry) {
    registry.add("krizaka.users-service.datasource.url", () -> postgres().getJdbcUrl());
    registry.add("krizaka.users-service.datasource.username", () -> postgres().getUsername());
    registry.add("krizaka.users-service.datasource.password", () -> postgres().getPassword());
  }

  @BeforeAll
  static void createTheRealTables() throws Exception {
    String sql =
        new String(
            java.util.Objects.requireNonNull(
                    IdentityServiceContextIT.class.getResourceAsStream(
                        "/db/migration/V1__users_baseline.sql"))
                .readAllBytes(),
            java.nio.charset.StandardCharsets.UTF_8);
    try (var connection =
            java.sql.DriverManager.getConnection(
                postgres().getJdbcUrl(), postgres().getUsername(), postgres().getPassword());
        var statement = connection.createStatement()) {
      Matcher tables =
          Pattern.compile("CREATE TABLE (\\w+) \\(.*?\\n\\);", Pattern.DOTALL).matcher(sql);
      while (tables.find()) {
        statement.execute("DROP TABLE IF EXISTS " + tables.group(1) + " CASCADE");
        statement.execute(tables.group());
      }
      statement.execute(
          "INSERT INTO rate_limit_tiers (id, capacity, refill_tokens, refill_seconds) VALUES ('free', 10, 10, 60) ON CONFLICT DO NOTHING");
      for (String later : List.of("V6__login_lockout.sql", "V10__account_settings.sql")) {
        ScriptUtils.executeSqlScript(connection, new ClassPathResource("/db/migration/" + later));
      }
    }
  }

  private UUID account(String name, boolean admin) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO users (id, username, email, enabled) VALUES (?, ?, ?, true)",
        id.toString(),
        name,
        name + "@example.test");
    jdbc.update(
        "INSERT INTO authorities (user_id, authority_name) VALUES (?, 'ROLE_USER')", id.toString());
    if (admin) {
      jdbc.update(
          "INSERT INTO authorities (user_id, authority_name) VALUES (?, 'ROLE_ADMIN')",
          id.toString());
    }
    return id;
  }

  private String token(UUID id, String name, boolean admin) {
    Set<String> authorities = admin ? Set.of("ROLE_USER", "ROLE_ADMIN") : Set.of("ROLE_USER");
    return tokens.issue(
        new User(id, name, name + "@example.test", true, authorities, null, null, null));
  }

  private HttpResponse<String> call(String method, String path, String token, String body)
      throws Exception {
    var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path));
    if (token != null) {
      builder.header("Authorization", "Bearer " + token);
    }
    builder.header("Content-Type", "application/json");
    builder.method(
        method,
        body == null
            ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(body));
    return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofString());
  }

  @Test
  void theServiceStartsAsDeployedAndTheAdministrationIsForAdministratorsOnly() throws Exception {
    UUID boss = account("boss", true);
    UUID spare = account("spare", true);
    UUID person = account("person", false);
    String bossToken = token(boss, "boss", true);
    String personToken = token(person, "person", false);

    assertThat(call("GET", "/api/v1/admin/users", null, null).statusCode()).isEqualTo(401);
    assertThat(call("GET", "/api/v1/admin/users", personToken, null).statusCode()).isEqualTo(403);

    var list = call("GET", "/api/v1/admin/users?q=person", bossToken, null);
    assertThat(list.statusCode()).isEqualTo(200);
    assertThat(list.body()).contains("person@example.test").doesNotContain("password");

    assertThat(
            call("POST", "/api/v1/admin/users/" + person + "/suspend", bossToken, null)
                .statusCode())
        .isEqualTo(200);
    assertThat(
            jdbc.queryForObject(
                "SELECT enabled FROM users WHERE id = ?", Boolean.class, person.toString()))
        .isFalse();
    assertThat(
            call("POST", "/api/v1/admin/users/" + boss + "/suspend", bossToken, null).statusCode())
        .isEqualTo(409);
    assertThat(
            call("POST", "/api/v1/admin/users/" + person + "/restore", bossToken, null)
                .statusCode())
        .isEqualTo(200);

    assertThat(
            call("PUT", "/api/v1/admin/users/" + person + "/admin", bossToken, "{\"admin\":true}")
                .statusCode())
        .isEqualTo(200);
    assertThat(
            call("PUT", "/api/v1/admin/users/" + person + "/admin", bossToken, "{\"admin\":false}")
                .statusCode())
        .isEqualTo(200);

    var export = call("GET", "/api/v1/admin/users/" + person + "/export", bossToken, null);
    assertThat(export.statusCode()).isEqualTo(200);
    assertThat(export.body())
        .contains("krizaka-identity-export/1")
        .doesNotContainIgnoringCase("password");

    var wrong =
        call(
            "DELETE",
            "/api/v1/admin/users/" + person,
            bossToken,
            "{\"confirmEmail\":\"nobody@example.test\"}");
    assertThat(wrong.statusCode()).isEqualTo(409);
    assertThat(wrong.body()).contains("CONFIRM_MISMATCH");
    assertThat(
            call(
                    "DELETE",
                    "/api/v1/admin/users/" + person,
                    bossToken,
                    "{\"confirmEmail\":\"person@example.test\"}")
                .statusCode())
        .isEqualTo(204);
    assertThat(call("GET", "/api/v1/admin/users/" + person, bossToken, null).statusCode())
        .isEqualTo(404);

    var audit = call("GET", "/api/v1/admin/users/audit?limit=50", bossToken, null);
    assertThat(audit.statusCode()).isEqualTo(200);
    assertThat(audit.body())
        .contains(
            "admin.user_suspended",
            "admin.user_restored",
            "admin.user_role_changed",
            "admin.account_exported",
            "admin.account_deleted");
    assertThat(spare).isNotNull();
  }

  @Test
  void theIdentitySecretsAreSealedInTheDatabaseAndTheAdminSeesSetOrNotSet() throws Exception {
    UUID boss = account("vault-boss", true);
    UUID person = account("vault-person", false);

    String dump =
        String.join(
            "|", jdbc.queryForList("SELECT t::text FROM social_connection t", String.class));
    assertThat(dump).contains("gh-test-id", "v2.k1.").doesNotContain("gh-clear-value-0123");
    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM admin_audit WHERE action = 'identity.social_connection_imported'"
                    + " AND target_id = 'github'",
                Integer.class))
        .isEqualTo(1);

    assertThat(call("GET", "/api/v1/admin/social-connections", null, null).statusCode())
        .isEqualTo(401);
    assertThat(
            call(
                    "GET",
                    "/api/v1/admin/social-connections",
                    token(person, "vault-person", false),
                    null)
                .statusCode())
        .isEqualTo(403);
    var list =
        call("GET", "/api/v1/admin/social-connections", token(boss, "vault-boss", true), null);
    assertThat(list.statusCode()).isEqualTo(200);
    assertThat(list.body())
        .contains("\"secretSet\":true", "github")
        .doesNotContain("gh-clear-value-0123", "v2.k1.", "sealed");
  }

  @Test
  void aBearerTokenIsReadFromTheAuthorizationHeaderOnly() throws Exception {
    UUID person = account("header-only", false);
    String token = token(person, "header-only", false);

    assertThat(call("GET", "/api/v1/profile", token, null).statusCode()).isEqualTo(200);
    // The same valid token in the query string authenticates nothing: URLs reach access logs,
    // proxies and browser history, a header does not.
    assertThat(call("GET", "/api/v1/profile?access_token=" + token, null, null).statusCode())
        .isEqualTo(401);
  }

  @Test
  void aPersonRunsTheirOwnAccountThroughARealSignIn() throws Exception {
    UUID person = account("own-account", false);
    account("name-taken", false);
    String password = "a long enough phrase " + person;
    jdbc.update(
        "UPDATE users SET password_hash = ? WHERE id = ?",
        passwords.encode(password),
        person.toString());
    var signIn =
        call(
            "POST",
            "/api/v1/auth/login",
            null,
            "{\"email\":\"own-account@example.test\",\"password\":\"" + password + "\"}");
    assertThat(signIn.statusCode()).isEqualTo(200);
    Matcher issued = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(signIn.body());
    assertThat(issued.find()).isTrue();
    String session = issued.group(1);

    assertThat(
            call("PATCH", "/api/v1/profile", session, "{\"username\":\"Own Name\"}").statusCode())
        .isEqualTo(200);
    assertThat(call("GET", "/api/v1/profile", session, null).body()).contains("Own Name");
    assertThat(
            call("PATCH", "/api/v1/profile", session, "{\"username\":\"name-taken\"}").statusCode())
        .isEqualTo(409);
    assertThat(call("GET", "/api/v1/profile/export", session, null).body())
        .contains("krizaka-identity-export/1", "own-account@example.test")
        .doesNotContainIgnoringCase("password");

    String confirm = "{\"confirmEmail\":\"own-account@example.test\"}";
    // What the edge gets for an API key: a valid session, and nobody signed in.
    var exchanged = call("DELETE", "/api/v1/profile", token(person, "own-account", false), confirm);
    assertThat(exchanged.statusCode()).isEqualTo(409);
    assertThat(exchanged.body()).contains("SIGN_IN_AGAIN");
    assertThat(call("DELETE", "/api/v1/profile", session, confirm).statusCode()).isEqualTo(204);
    assertThat(call("GET", "/api/v1/profile", session, null).statusCode()).isEqualTo(401);
  }

  private UUID accountWithPassword(String name, String password) {
    UUID person = account(name, false);
    jdbc.update(
        "UPDATE users SET password_hash = ? WHERE id = ?",
        passwords.encode(password),
        person.toString());
    return person;
  }

  private HttpResponse<String> signIn(String name, String password) throws Exception {
    return call(
        "POST",
        "/api/v1/auth/login",
        null,
        "{\"email\":\"" + name + "@example.test\",\"password\":\"" + password + "\"}");
  }

  private HttpResponse<String> changePassword(String session, String current, String next)
      throws Exception {
    return call(
        "PUT",
        "/api/v1/profile/password",
        session,
        "{\"currentPassword\":\"" + current + "\",\"newPassword\":\"" + next + "\"}");
  }

  private static String session(HttpResponse<String> answer) {
    assertThat(answer.statusCode()).isEqualTo(200);
    Matcher issued = Pattern.compile("\"token\":\"([^\"]+)\"").matcher(answer.body());
    assertThat(issued.find()).isTrue();
    return issued.group(1);
  }

  @Test
  void aPersonChangesTheirPassword() throws Exception {
    UUID person = accountWithPassword("changes-password", "the first long phrase");
    String session = session(signIn("changes-password", "the first long phrase"));

    assertThat(changePassword(session, "the first long phrase", "short").statusCode())
        .isEqualTo(400);
    session(changePassword(session, "the first long phrase", "the second long phrase"));

    assertThat(signIn("changes-password", "the first long phrase").statusCode()).isEqualTo(401);
    session(signIn("changes-password", "the second long phrase"));
    assertThat(
            jdbc.queryForList(
                "SELECT outcome FROM admin_audit WHERE action = 'identity.password_changed'"
                    + " AND actor_id = ? AND target_id = actor_id",
                String.class,
                person.toString()))
        .containsExactly("ok");
  }

  /** A session is dated to the second: what comes next is dated after what came before. */
  private static void nextSecond() {
    long second = Instant.now().getEpochSecond();
    await().until(() -> Instant.now().getEpochSecond() > second);
  }

  @Test
  void aPasswordChangeEndsTheOtherSessions() throws Exception {
    UUID person = accountWithPassword("ends-sessions", "the first long phrase");
    String elsewhere = session(signIn("ends-sessions", "the first long phrase"));
    String here = session(signIn("ends-sessions", "the first long phrase"));
    nextSecond();

    String renewed =
        session(changePassword(here, "the first long phrase", "the second long phrase"));

    assertThat(call("GET", "/api/v1/profile", renewed, null).statusCode()).isEqualTo(200);
    assertThat(call("GET", "/api/v1/profile", elsewhere, null).statusCode()).isEqualTo(401);
    assertThat(call("GET", "/api/v1/profile", here, null).statusCode()).isEqualTo(401);

    nextSecond();
    users.updatePasswordHashByEmail("ends-sessions@example.test", passwords.encode("a reset one"));
    assertThat(call("GET", "/api/v1/profile", renewed, null).statusCode())
        .as("the reset by e-mail ends them too: %s", person)
        .isEqualTo(401);
  }

  @Test
  void aPreferenceSavedMeanwhileDoesNotPutTheOldPasswordBack() throws Exception {
    String id = accountWithPassword("saves-meanwhile", "the first long phrase").toString();
    String old = jdbc.queryForObject(HASH_OF, String.class, id);
    var itself = new TransactionTemplate(transactions);
    itself.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

    new TransactionTemplate(transactions)
        .executeWithoutResult(
            saving -> {
              User read = users.findById(id).orElseThrow();
              assertThat(itself.<Boolean>execute(s -> users.replacePassword(id, old, "a new one")))
                  .isTrue();
              users.save(
                  new User(
                      read.id(),
                      read.username(),
                      read.email(),
                      read.enabled(),
                      read.authorities(),
                      Map.of("theme", "dark"),
                      read.activeInterceptions(),
                      read.rateLimitTier()));
            });

    assertThat(jdbc.queryForObject(HASH_OF, String.class, id)).isEqualTo("a new one");
    assertThat(users.passwordChangedAt(id)).isPresent();
    assertThat(users.findById(id).orElseThrow().preferences()).containsEntry("theme", "dark");
  }

  @Test
  void aPasswordIsReplacedOnlyOverTheOneThatWasChecked() {
    String id = accountWithPassword("replaced-once", "the first long phrase").toString();
    String checked = jdbc.queryForObject(HASH_OF, String.class, id);

    assertThat(users.replacePassword(id, checked, "the first change")).isTrue();
    assertThat(users.replacePassword(id, checked, "the second change")).isFalse();

    assertThat(jdbc.queryForObject(HASH_OF, String.class, id)).isEqualTo("the first change");
  }

  @Test
  void aPasswordChangeEndsTheResetLinksAskedBefore() throws Exception {
    accountWithPassword("asked-a-link", "the first long phrase");
    jdbc.update(
        "INSERT INTO password_resets (id, email, token_hash, expires_at) VALUES"
            + " ('asked-a-link', 'asked-a-link@example.test', 'hash', now() + interval '15 minutes')");
    String session = session(signIn("asked-a-link", "the first long phrase"));

    session(changePassword(session, "the first long phrase", "the second long phrase"));

    assertThat(
            jdbc.queryForObject(
                "SELECT count(*) FROM password_resets WHERE id = 'asked-a-link'", Long.class))
        .isZero();
  }

  @Test
  void wrongCurrentPasswordsWaitWithoutLockingTheSignIn() throws Exception {
    accountWithPassword("guessed-at", "the first long phrase");
    String session = session(signIn("guessed-at", "the first long phrase"));

    for (int tries = 0; tries < 5; tries++) {
      var wrong = changePassword(session, "not the phrase", "the second long phrase");
      assertThat(wrong.statusCode()).isEqualTo(409);
      assertThat(wrong.body()).contains("WRONG_PASSWORD");
    }

    var right = changePassword(session, "the first long phrase", "the second long phrase");
    assertThat(right.statusCode()).isEqualTo(409);
    assertThat(right.body()).contains("TRY_LATER");
    session(signIn("guessed-at", "the first long phrase"));
  }

  @Test
  void aProductsLastKeyStaysAndEachRefusalLeavesItsLine() {
    String product = account("svc_it-product", false).toString();
    String key = "last-key-" + product;
    String organization = "org-" + product;
    jdbc.update(
        "INSERT INTO api_keys (id, user_id, name, key_prefix, key_hash) VALUES (?, ?, 'k', 'oz_live_abcd', ?)",
        key,
        product,
        "hash-" + product);
    jdbc.update(
        "INSERT INTO organizations (id, slug, name) VALUES (?, 'it-product', 'Product')",
        organization);
    jdbc.update(
        "INSERT INTO organization_members (organization_id, user_id, role) VALUES (?, ?, 'SERVICE')",
        organization,
        product);
    var platform = new OrganizationActor(account("keys-boss", true).toString(), true);

    assertThatThrownBy(() -> apiKeys.revoke(product, key))
        .isInstanceOf(ServiceAccountProtectedException.class);
    assertThatThrownBy(() -> organizations.revokeServiceKey(platform, organization, key))
        .isInstanceOf(ServiceAccountProtectedException.class);

    assertThat(
            jdbc.queryForList(
                "SELECT actor_id FROM admin_audit WHERE action = 'service_account.key_revoked'"
                    + " AND outcome = 'refused' AND target_id = ? ORDER BY id",
                String.class,
                product))
        .containsExactly(product, platform.userId());
    assertThat(jdbc.queryForObject("SELECT count(*) FROM api_keys WHERE id = ?", Long.class, key))
        .isEqualTo(1);
  }

  @Test
  void aNameChangeNeverUndoesASuspensionMadeMeanwhile() {
    String person = account("renamed-meanwhile", false).toString();
    var elsewhere = new TransactionTemplate(transactions);
    elsewhere.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

    new TransactionTemplate(transactions)
        .executeWithoutResult(
            status -> {
              assertThat(users.findById(person).orElseThrow().enabled()).isTrue();
              elsewhere.executeWithoutResult(
                  other ->
                      jdbc.update(
                          "UPDATE users SET enabled = false, password_hash = 'new' WHERE id = ?",
                          person));
              users.rename(person, "another-name");
            });

    assertThat(
            jdbc.queryForObject(
                "SELECT username || '|' || enabled || '|' || password_hash FROM users WHERE id = ?",
                String.class,
                person))
        .isEqualTo("another-name|false|new");
  }
}
