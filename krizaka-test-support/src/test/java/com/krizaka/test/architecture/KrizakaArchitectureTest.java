package com.krizaka.test.architecture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.krizaka.test.architecture.KrizakaArchitecture.Rule;
import com.krizaka.test.architecture.Layers.Layer;
import com.tngtech.archunit.ArchConfiguration;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The standard passes a well-formed module, names every defect of a bad one, and freezes debt. */
class KrizakaArchitectureTest {

  private static final String GOOD = "com.krizaka.test.architecture.fixture.standard.good";
  private static final String BAD = "com.krizaka.test.architecture.fixture.standard.bad";
  private static final String LAYERED = "com.krizaka.test.architecture.fixture.layers.good";
  private static final String UNLAYERED = "com.krizaka.test.architecture.fixture.layers.bad";
  private static final JavaClasses GOOD_CLASSES = new ClassFileImporter().importPackages(GOOD);
  private static final JavaClasses BAD_CLASSES = new ClassFileImporter().importPackages(BAD);

  @TempDir Path store;

  @BeforeEach
  void pointTheStoreAtATempDirectory() {
    ArchConfiguration.get().reset();
    ArchConfiguration.get().setProperty("freeze.store.default.path", store.toString());
  }

  @AfterEach
  void restoreTheConfiguration() {
    ArchConfiguration.get().reset();
  }

  @Test
  void aModuleOfRecordsOnlyPassesTheStandard() {
    String records = "com.krizaka.test.architecture.fixture.standard.records";

    assertThatCode(
            () ->
                KrizakaArchitecture.assertStandard(
                    new ClassFileImporter().importPackages(records), records))
        .doesNotThrowAnyException();
  }

  @Test
  void aWellFormedModulePassesTheStandard() {
    assertThatCode(() -> KrizakaArchitecture.assertStandard(GOOD_CLASSES, GOOD))
        .doesNotThrowAnyException();
  }

  @Test
  void everyViolatedRuleIsReportedNotOnlyTheFirst() {
    assertThatThrownBy(() -> KrizakaArchitecture.assertStandard(BAD_CLASSES, BAD))
        .hasMessageContaining("[NO_RAW_HTTP_CLIENT_IN_ADAPTERS]")
        .hasMessageContaining("[FIELDS_PRIVATE]")
        .hasMessageContaining("[NO_STANDARD_STREAMS]")
        .hasMessageContaining("[NO_ENVIRONMENT_OUTSIDE_CONFIG]")
        .hasMessageContaining("[EVERY_PACKAGE_NULL_MARKED]");
  }

  @Test
  void theStandardCoversEveryRuleOfTheEnum() {
    assertThat(KrizakaArchitecture.standardRules(GOOD, Layers.usual()))
        .containsOnlyKeys(Rule.values());
  }

  private static void layers(String module, Layers layers) {
    KrizakaArchitecture.assertStandard(
        new ClassFileImporter().importPackages(module), module, layers, Map.of());
  }

  @Test
  void aModuleThatKeepsToItsLayersPasses() {
    assertThatCode(() -> layers(LAYERED, Layers.usual())).doesNotThrowAnyException();
  }

  @Test
  void thePersistenceIsOneAdapterWhereverItsPlacesAre() {
    Layers twoPlaces =
        Layers.usual().at(Layer.PERSISTENCE, "..jpa..", "..infrastructure.adapter.persistence..");

    assertThatCode(() -> layers(LAYERED, twoPlaces)).doesNotThrowAnyException();
  }

  private static String brokenInMail(String... adapters) {
    String module = "com.krizaka.test.architecture.fixture.layers.mail";
    Layers layers =
        Layers.usual()
            .at(Layer.PERSISTENCE, "..jpa..")
            .at(Layer.ADAPTERS, adapters)
            .without("not here", Layer.DOMAIN, Layer.APPLICATION, Layer.PORTS, Layer.ENTRY);
    JavaClasses classes = new ClassFileImporter().importPackages(module);
    return KrizakaArchitecture.standardRules(module, layers)
        .get(Rule.LAYERS)
        .evaluate(classes)
        .getFailureReport()
        .toString();
  }

  @Test
  void theInsideOfThePersistenceIsItsOwnWhereverItIs() {
    assertThat(brokenInMail("..infrastructure.adapter.(*)..")).contains("RowReader");
  }

  @Test
  void anAdapterPlaceWithoutAFolderNameIsOneAdapter() {
    assertThat(brokenInMail("..infrastructure.adapter.(*)..", "..outbound.."))
        .contains("PushClient");
    assertThat(brokenInMail("..infrastructure.adapter.mail..", "..outbound.push.."))
        .contains("PushClient");
  }

  @Test
  void anAdapterIsFoundByItsPlaceNotByAFolderOfTheSameNameAboveIt() {
    assertThat(brokenInMail("..infrastructure.adapter.(*)..")).doesNotContain("SmsClient");
  }

  @Test
  void anApplicationServiceWithSqlIsRefused() {
    assertThatThrownBy(() -> layers(UNLAYERED, Layers.usual()))
        .hasMessageContaining("[LAYERS]")
        .hasMessageContaining("application.service.SqlService.")
        .hasMessageContaining("application.service.ClientService.")
        .hasMessageContaining("application.service.AdapterService.");
  }

  @Test
  void everyOtherRowOfTheTableIsRefusedToo() {
    assertThatThrownBy(() -> layers(UNLAYERED, Layers.usual()))
        .hasMessageContaining("application.service.WebService.")
        .hasMessageContaining("domain.model.ImpureOrder.")
        .hasMessageContaining("domain.ports.LeakingPort.")
        .hasMessageContaining("adapter.persistence.RouteStore.")
        .hasMessageContaining("adapter.amqp.NosyEvents.")
        .hasMessageContaining("adapter.rest.SqlController.")
        .hasMessageContaining("adapter.rest.StoreController.");
  }

  @Test
  void aLayerThatMatchesNothingFails() {
    assertThatThrownBy(() -> layers(LAYERED, Layers.usual().at(Layer.ENTRY, "..web..")))
        .hasMessageContaining("[LAYERS] no class in ENTRY ..web..");
    assertThatThrownBy(() -> layers(GOOD, Layers.usual().without("a library", Layer.ENTRY)))
        .hasMessageContaining("DOMAIN ..domain..")
        .hasMessageNotContaining("ENTRY");
    Map<Rule, String> frozen = Map.of(Rule.LAYERS, "krizaka-internal#1");
    ArchConfiguration.get().setProperty("freeze.store.default.allowStoreCreation", "true");
    assertThatThrownBy(
            () -> KrizakaArchitecture.assertStandard(GOOD_CLASSES, GOOD, Layers.usual(), frozen))
        .as("a silent layer is never frozen")
        .hasMessageContaining("[LAYERS] no class in");
  }

  @Test
  void aLayerSaidEmptyStaysWatched() {
    assertThatThrownBy(
            () -> layers(UNLAYERED, Layers.usual().without("it moved away", Layer.APPLICATION)))
        .hasMessageContaining("application.service.SqlService.");
  }

  @Test
  void aModuleSaysItsLayersOrWhyNot() throws IOException {
    for (String module : List.of("silent", "layered", "plain")) {
      Files.createDirectories(store.resolve(module + "/src/main/java/x"));
      Files.writeString(store.resolve(module + "/src/main/java/x/A.java"), "class A {}");
      Files.createDirectories(store.resolve(module + "/src/test/java/x"));
      Files.writeString(
          store.resolve(module + "/src/test/java/x/ArchitectureTest.java"),
          switch (module) {
            case "layered" -> "return Layers.usual();";
            case "plain" -> "return Layers.none(\"records only\");";
            default -> "class ArchitectureTest extends StandardArchitectureTest {}";
          });
    }

    assertThat(ArchitectureCoverage.layersUnsaid(store, Set.of())).containsExactly("silent");
    assertThat(ArchitectureCoverageTest.LAYERS_UNSAID).contains("Layers.usual()", "Layers.none(");
    assertThatThrownBy(() -> Layers.none(" ")).isInstanceOf(IllegalArgumentException.class);
    Layers usual = Layers.usual();
    assertThatThrownBy(() -> usual.without("", Layer.ENTRY))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> usual.at(Layer.ENTRY)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aModuleThatImportedNothingFailsInsteadOfPassing() {
    JavaClasses nothing = new ClassFileImporter().importPackages("com.krizaka.test.nowhere");

    assertThatThrownBy(() -> KrizakaArchitecture.assertStandard(nothing, GOOD))
        .hasMessageContaining("no production class under " + GOOD);
  }

  @Test
  void aFrozenRuleNeedsAnIssue() {
    assertThatThrownBy(
            () ->
                KrizakaArchitecture.assertStandard(
                    BAD_CLASSES, BAD, Map.of(Rule.FIELDS_PRIVATE, "later")))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("FIELDS_PRIVATE");
  }

  @Test
  void frozenDebtIsToleratedWhileEveryOtherRuleStaysStrict() {
    Map<Rule, String> everyDefect =
        Map.of(
            Rule.NO_RAW_HTTP_CLIENT_IN_ADAPTERS, "krizaka-internal#1",
            Rule.FIELDS_PRIVATE, "krizaka-internal#1",
            Rule.NO_STANDARD_STREAMS, "krizaka-internal#1",
            Rule.NO_ENVIRONMENT_OUTSIDE_CONFIG, "krizaka-internal#1");
    ArchConfiguration.get().setProperty("freeze.store.default.allowStoreCreation", "true");

    assertThatThrownBy(() -> KrizakaArchitecture.assertStandard(BAD_CLASSES, BAD, everyDefect))
        .as("the null-marking debt is not frozen, so it still fails")
        .hasMessageContaining("[EVERY_PACKAGE_NULL_MARKED]")
        .hasMessageNotContaining("[FIELDS_PRIVATE]")
        .hasMessageNotContaining("[NO_ENVIRONMENT_OUTSIDE_CONFIG]")
        .hasMessageNotContaining("[NO_RAW_HTTP_CLIENT_IN_ADAPTERS]");

    ArchConfiguration.get().setProperty("freeze.store.default.allowStoreCreation", "false");
    Map<Rule, String> allFrozen = new java.util.EnumMap<>(Rule.class);
    everyDefect.forEach(allFrozen::put);
    allFrozen.put(Rule.EVERY_PACKAGE_NULL_MARKED, "krizaka-internal#1");
    ArchConfiguration.get().setProperty("freeze.store.default.allowStoreCreation", "true");
    assertThatCode(() -> KrizakaArchitecture.assertStandard(BAD_CLASSES, BAD, allFrozen))
        .doesNotThrowAnyException();
    ArchConfiguration.get().setProperty("freeze.store.default.allowStoreCreation", "false");
    assertThatCode(() -> KrizakaArchitecture.assertStandard(BAD_CLASSES, BAD, allFrozen))
        .doesNotThrowAnyException();
  }
}
