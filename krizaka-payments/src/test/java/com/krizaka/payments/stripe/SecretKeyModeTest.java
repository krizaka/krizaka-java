package com.krizaka.payments.stripe;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** One function tells the mode of a processor's key, for every module of the repository. */
class SecretKeyModeTest {

  @ParameterizedTest
  @ValueSource(strings = {"sk_test_fake", "rk_test_fake"})
  void aTestPrefixIsTestMode(String key) {
    assertThat(SecretKeyMode.of(key)).isEqualTo(SecretKeyMode.TEST);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "sk_live_fake",
        "rk_live_fake",
        "pk_test_fake",
        "sk_org_fake",
        "SK_TEST_fake",
        " sk_test_fake",
        "fake_sk_test_",
        "sk_test",
        ""
      })
  void everythingElseIsLiveMode(String key) {
    assertThat(SecretKeyMode.of(key)).isEqualTo(SecretKeyMode.LIVE);
  }

  @Test
  void noOtherSourceOfTheRepositoryTestsThePrefixOfAKey() throws IOException {
    List<String> readers = new ArrayList<>();
    try (Stream<Path> files = Files.walk(Path.of("..").toAbsolutePath().normalize())) {
      for (Path file : files.filter(SecretKeyModeTest::isProductionJava).toList()) {
        String source = Files.readString(file);
        if (source.contains("\"sk_") || source.contains("\"rk_")) {
          readers.add(file.getFileName().toString());
        }
      }
    }
    assertThat(readers).containsExactly("SecretKeyMode.java");
  }

  private static boolean isProductionJava(Path file) {
    String path = file.toString();
    return path.contains("/src/main/java/") && path.endsWith(".java");
  }
}
