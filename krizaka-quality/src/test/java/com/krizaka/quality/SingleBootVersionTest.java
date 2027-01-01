package com.krizaka.quality;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.w3c.dom.NodeList;

/**
 * The whole reactor is built on one Spring Boot, the one of krizaka-parent (krizaka-internal#916).
 *
 * <p>Since Boot 4.2, {@code spring-boot-starter-amqp} is the generic AMQP 1.0 starter: a module
 * left on it still resolves, to the wrong library, so the build alone does not say it.
 */
class SingleBootVersionTest {

  private static final Path ROOT = Path.of("").toAbsolutePath().getParent();
  private static final Path PARENT_POM = ROOT.resolve("krizaka-parent/pom.xml");
  private static final Set<String> NOT_SOURCES = Set.of("target", "node_modules", ".git", "site");
  private static final Set<String> GENERIC_AMQP =
      Set.of("spring-boot-starter-amqp", "spring-boot-amqp");

  @Test
  @DisplayName("no module overrides the Boot version")
  void noModuleOverridesTheBootVersion() throws Exception {
    List<Path> declaring = new ArrayList<>();
    for (Path pom : sources("pom.xml")) {
      if (!texts(pom, "spring-boot.version").isEmpty()) {
        declaring.add(ROOT.relativize(pom));
      }
    }
    assertThat(declaring).containsExactly(ROOT.relativize(PARENT_POM));
    assertThat(texts(PARENT_POM, "spring-boot.version"))
        .singleElement()
        .asString()
        .startsWith("4.2.");
  }

  @Test
  @DisplayName("RabbitMQ comes from its own starter")
  void rabbitComesFromItsOwnStarter() throws Exception {
    List<Path> generic = new ArrayList<>();
    for (Path pom : sources("pom.xml")) {
      if (texts(pom, "artifactId").stream().anyMatch(GENERIC_AMQP::contains)) {
        generic.add(ROOT.relativize(pom));
      }
    }
    assertThat(generic).as("poms on the generic AMQP 1.0 modules").isEmpty();

    String oldPackage = String.join(".", "org.springframework.boot", "amqp");
    List<Path> oldNames = new ArrayList<>();
    for (Path source : sources(".java")) {
      if (Files.readString(source).contains(oldPackage)) {
        oldNames.add(ROOT.relativize(source));
      }
    }
    assertThat(oldNames).as("Java files that name " + oldPackage).isEmpty();
  }

  @Test
  @DisplayName("dependabot lets Boot 4.x through")
  void dependabotLetsBootThrough() throws IOException {
    assertThat(Files.readString(ROOT.resolve(".github/dependabot.yml")))
        .doesNotContain("org.springframework.boot");
  }

  private static List<String> texts(Path pom, String element) throws Exception {
    NodeList nodes =
        DocumentBuilderFactory.newInstance()
            .newDocumentBuilder()
            .parse(pom.toFile())
            .getElementsByTagName(element);
    List<String> texts = new ArrayList<>();
    for (int i = 0; i < nodes.getLength(); i++) {
      texts.add(nodes.item(i).getTextContent().strip());
    }
    return texts;
  }

  private static List<Path> sources(String suffix) throws IOException {
    List<Path> found = new ArrayList<>();
    Files.walkFileTree(
        ROOT,
        new SimpleFileVisitor<>() {
          @Override
          public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attributes) {
            return NOT_SOURCES.contains(dir.getFileName().toString())
                ? FileVisitResult.SKIP_SUBTREE
                : FileVisitResult.CONTINUE;
          }

          @Override
          public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
            if (file.getFileName().toString().endsWith(suffix)) {
              found.add(file);
            }
            return FileVisitResult.CONTINUE;
          }
        });
    assertThat(found).as("files ending in " + suffix).isNotEmpty();
    return found;
  }
}
