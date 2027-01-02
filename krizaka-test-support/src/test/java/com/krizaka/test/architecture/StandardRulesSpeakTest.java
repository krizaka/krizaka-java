package com.krizaka.test.architecture;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.krizaka.test.architecture.KrizakaArchitecture.Rule;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

/**
 * Every rule of the standard fails on a class that breaks it, called as a module calls it ({@link
 * KrizakaArchitecture#assertStandard}): a rule proven alone can still stay silent in the set.
 */
class StandardRulesSpeakTest {

  private static final String FIXTURE = "com.krizaka.test.architecture.fixture.";
  private static final String CROWDED = FIXTURE + "standard.breaks.crowded";

  /** The package that breaks a rule; a rule added without one does not compile. */
  private static String brokenBy(Rule rule) {
    return FIXTURE
        + switch (rule) {
          case NO_PACKAGE_CYCLES -> "arch.cycle";
          case ONE_TOP_LEVEL_CLASS_PER_FILE, NO_FIELD_INJECTION -> "bad";
          case FIELDS_PRIVATE,
                  NO_STANDARD_STREAMS,
                  NO_RAW_HTTP_CLIENT_IN_ADAPTERS,
                  EVERY_PACKAGE_NULL_MARKED,
                  NO_ENVIRONMENT_OUTSIDE_CONFIG ->
              "standard.bad";
          case HTTP_EXCHANGE_PACKAGE_PRIVATE -> "exchange.bad";
          case MAX_TOP_LEVEL_CLASSES_PER_PACKAGE -> "standard.breaks.crowded";
          case NO_LOCAL_COPY_OF_LIBRARY_TYPE -> "standard.breaks.copy";
          case NO_BYPASS_OF_FACADE -> "standard.breaks.bypass";
          case LAYERS -> "layers.bad";
        };
  }

  private static JavaClasses classes(String pkg) {
    return new ClassFileImporter().importPackages(pkg);
  }

  @TestFactory
  Stream<DynamicTest> everyRuleOfTheStandardFailsOnAClassThatBreaksIt() {
    return Arrays.stream(Rule.values())
        .map(
            rule ->
                DynamicTest.dynamicTest(
                    rule.name(),
                    () -> {
                      String module = brokenBy(rule);
                      JavaClasses broken = classes(module);
                      assertThatThrownBy(
                              () ->
                                  KrizakaArchitecture.assertStandard(
                                      broken, module, Layers.usual(), Map.of()))
                          .hasMessageContaining("[" + rule + "]");
                    }));
  }

  @Test
  void aTestServerOnEveryInterfaceFailsTheStandard() {
    String module = FIXTURE + "loopback.bad";
    JavaClasses broken = classes(module);

    assertThatThrownBy(() -> KrizakaArchitecture.assertStandard(broken, module))
        .hasMessageContaining("[TEST_SERVERS_BIND_TO_LOOPBACK]");
  }

  @Test
  void aPackageOfEightClassesWithAnEnumFailsTheStandardAndIsNamed() {
    JavaClasses eight = crowdedWithout("Winch");

    assertThatThrownBy(() -> KrizakaArchitecture.assertStandard(eight, CROWDED))
        .hasMessageContaining("Package '" + CROWDED + "' holds 8 top-level classes (max 7)");
  }

  @Test
  void aCrowdedPackageIsFoundWhenItsFirstClassComesFromAnotherArtifact() {
    JavaClasses withoutTheFirst = crowdedWithout("Bolt");

    assertThatThrownBy(() -> KrizakaArchitecture.assertStandard(withoutTheFirst, CROWDED))
        .hasMessageContaining("Package '" + CROWDED + "' holds 9 top-level classes (max 7)");
  }

  @Test
  void theArrayTypeOfAnEnumIsNotAClassOfThePackage() {
    JavaClasses nine = classes(CROWDED);

    assertThatCode(() -> CodeRules.assertMaxTopLevelClassesPerPackage(nine, CROWDED, 9))
        .doesNotThrowAnyException();
  }

  /** The crowded package without one class file; a class that others use stays known by name. */
  private static JavaClasses crowdedWithout(String className) {
    return new ClassFileImporter()
        .withImportOption(location -> !location.contains(className))
        .importPackages(CROWDED);
  }
}
