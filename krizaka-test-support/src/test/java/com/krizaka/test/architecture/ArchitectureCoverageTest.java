package com.krizaka.test.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Every module with production Java calls the ArchUnit standard, and the frozen debt only goes
 * down. The exemptions and the ceiling are in {@code archunit-coverage.properties}.
 */
class ArchitectureCoverageTest {

  private static final String DATA = "/archunit-coverage.properties";
  static final String LAYERS_UNSAID =
      "modules whose ArchitectureTest says nothing of its layers: give Layers.usual(), or"
          + " Layers.none(\"the reason it has none\")";
  private static final String EXEMPT_PREFIX = "exempt.";

  @TempDir Path root;

  private void file(String relative, String content) throws IOException {
    Path path = root.resolve(relative);
    Files.createDirectories(path.getParent());
    Files.writeString(path, content);
  }

  @Test
  void aModuleWithProductionJavaAndNoStandardTestIsReported() throws IOException {
    file("a/src/main/java/com/x/A.java", "class A {}");
    file("a/src/test/java/com/x/ATest.java", "class ATest {}");
    file("b/src/main/java/com/x/B.java", "class B {}");
    file(
        "b/src/test/java/com/x/ArchitectureTest.java", "KrizakaArchitecture.assertStandard(c, m);");
    file("c/src/main/java/com/x/C.java", "class C {}");
    file(
        "c/src/test/java/com/x/ArchitectureTest.java",
        "class A extends StandardArchitectureTest {}");

    assertThat(ArchitectureCoverage.uncovered(root, Set.of())).containsExactly("a");
  }

  @Test
  void aTestThatOnlySpeaksOfTheStandardOrRunsItOnAFixtureIsNoCall() throws IOException {
    file("a/src/main/java/com/x/A.java", "class A {}");
    file(
        "a/src/test/java/com/x/ArchitectureTest.java", "/** Not assertStandard yet. */ class T {}");
    file("b/src/main/java/com/x/B.java", "class B {}");
    file("b/src/test/java/com/x/RulesTest.java", "KrizakaArchitecture.assertStandard(FIXTURE, m);");

    assertThat(ArchitectureCoverage.uncovered(root, Set.of())).containsExactly("a", "b");
  }

  @Test
  void aNamedExemptionIsNotReported() throws IOException {
    file("a/src/main/java/com/x/A.java", "class A {}");

    assertThat(ArchitectureCoverage.uncovered(root, Set.of("a"))).isEmpty();
  }

  @Test
  void aModuleWithoutProductionJavaIsNotAModule() throws IOException {
    file("pom-only/pom.xml", "<project/>");
    file("site/x/src/main/java/A.java", "class A {}");

    assertThat(ArchitectureCoverage.modulesWithProductionJava(root)).isEmpty();
  }

  @Test
  void theFrozenLinesOfEveryStoreAreCounted() throws IOException {
    file("m/archunit_store/stored.rules", "rule=id\n");
    file("m/archunit_store/id", "violation one\n\nviolation two\n");
    file("n/archunit_store/id2", "violation three\n");

    assertThat(ArchitectureCoverage.frozenLines(root)).isEqualTo(3);
  }

  @Test
  void oneFrozenLineMoreFailsAndSoDoesARepaidOneUntilItIsWritten() {
    assertThat(ArchitectureCoverage.ratchet(5, 5)).isEmpty();
    assertThat(ArchitectureCoverage.ratchet(6, 5))
        .hasValueSatisfying(fix -> assertThat(fix).contains("fix the code"));
    assertThat(ArchitectureCoverage.ratchet(4, 5))
        .hasValueSatisfying(fix -> assertThat(fix).contains("frozenLines=4"));
  }

  private static Path repositoryRoot() {
    Path dir = Path.of("").toAbsolutePath();
    while (!Files.exists(dir.resolve("mvnw"))) {
      dir = dir.getParent();
    }
    return dir;
  }

  private static Properties data() throws IOException {
    Properties data = new Properties();
    try (InputStream in = ArchitectureCoverageTest.class.getResourceAsStream(DATA)) {
      data.load(in);
    }
    return data;
  }

  private static Set<String> exempt() throws IOException {
    Properties data = data();
    Set<String> exempt = new HashSet<>();
    for (String key : data.stringPropertyNames()) {
      if (key.startsWith(EXEMPT_PREFIX)) {
        assertThat(data.getProperty(key)).as("the reason of %s", key).isNotBlank();
        exempt.add(key.substring(EXEMPT_PREFIX.length()));
      }
    }
    return exempt;
  }

  @Test
  void aModuleThatOnlyImportsTheLayersSaysNothing() throws IOException {
    file("a/src/main/java/com/x/A.java", "class A {}");
    file("a/src/test/java/com/x/ArchitectureTest.java", "import com.x.Layers.Layer; /* Layers. */");

    assertThat(ArchitectureCoverage.layersUnsaid(root, Set.of())).containsExactly("a");
  }

  @Test
  void everyModuleOfTheRepositorySaysItsLayersOrWhyNot() throws IOException {
    assertThat(ArchitectureCoverage.layersUnsaid(repositoryRoot(), exempt()))
        .as(LAYERS_UNSAID)
        .isEmpty();
  }

  @Test
  void everyModuleOfTheRepositoryCallsTheStandardOrIsNamedWithItsReason() throws IOException {
    Set<String> exempt = exempt();

    assertThat(ArchitectureCoverage.uncovered(repositoryRoot(), exempt))
        .as(
            "modules with production Java and no test calling assertStandard: add one, or name"
                + " the module in archunit-coverage.properties with its reason")
        .isEmpty();
  }

  @Test
  void anExemptionOfAModuleThatCallsTheStandardIsStale() throws IOException {
    Path repository = repositoryRoot();
    for (String key : data().stringPropertyNames()) {
      if (key.startsWith(EXEMPT_PREFIX)) {
        String module = key.substring(EXEMPT_PREFIX.length());
        assertThat(ArchitectureCoverage.callsTheStandard(repository, module))
            .as("%s now calls the standard: remove its exemption", module)
            .isFalse();
      }
    }
  }

  @Test
  void theFrozenLinesOfTheRepositoryOnlyGoDown() throws IOException {
    long written = Long.parseLong(data().getProperty("frozenLines"));

    assertThat(
            ArchitectureCoverage.ratchet(
                ArchitectureCoverage.frozenLines(repositoryRoot()), written))
        .isEmpty();
  }
}
