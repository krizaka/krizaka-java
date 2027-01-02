package com.krizaka.test.architecture;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * What the repository's modules do with the ArchUnit standard, read from the files: which module
 * with production Java has no test that calls it, and how many violations are frozen in the {@code
 * archunit_store} folders.
 */
final class ArchitectureCoverage {

  private static final Set<String> SKIPPED_FOLDERS =
      Set.of("site", "node_modules", "target", ".git", "worktrees");
  private static final Pattern LAYERS_SAID = Pattern.compile("Layers\\.(usual|none)\\(");
  private static final String MAIN_SOURCES = "/src/main/java/";

  private ArchitectureCoverage() {}

  /** The modules (paths relative to {@code root}) with a Java file under {@code src/main/java}. */
  static Set<String> modulesWithProductionJava(Path root) {
    Set<String> modules = new TreeSet<>();
    for (Path file : files(root, path -> path.toString().contains(MAIN_SOURCES))) {
      String relative = root.relativize(file).toString();
      if (relative.endsWith(".java")) {
        modules.add(relative.substring(0, relative.indexOf(MAIN_SOURCES)));
      }
    }
    return modules;
  }

  /**
   * Whether the module's {@code ArchitectureTest} calls {@code assertStandard} or extends {@code
   * StandardArchitectureTest}. Another test that runs the standard on a fixture judges no module.
   */
  static boolean callsTheStandard(Path root, String module) {
    String source = architectureTest(root, module);
    return source.contains("KrizakaArchitecture.assertStandard(")
        || source.contains("extends StandardArchitectureTest");
  }

  /** The modules with production Java that neither call the standard nor are exempt. */
  static Set<String> uncovered(Path root, Set<String> exempt) {
    Set<String> missing = new TreeSet<>();
    for (String module : modulesWithProductionJava(root)) {
      if (!exempt.contains(module) && !callsTheStandard(root, module)) {
        missing.add(module);
      }
    }
    return missing;
  }

  /** The modules that call the standard without giving their layers, nor why they have none. */
  static Set<String> layersUnsaid(Path root, Set<String> exempt) {
    Set<String> unsaid = new TreeSet<>();
    for (String module : modulesWithProductionJava(root)) {
      if (!exempt.contains(module) && !LAYERS_SAID.matcher(architectureTest(root, module)).find()) {
        unsaid.add(module);
      }
    }
    return unsaid;
  }

  private static String architectureTest(Path root, String module) {
    Path tests = root.resolve(module).resolve("src/test/java");
    return Files.isDirectory(tests)
        ? files(tests, path -> path.endsWith("ArchitectureTest.java")).stream()
            .map(ArchitectureCoverage::read)
            .collect(Collectors.joining())
        : "";
  }

  /** The violation lines recorded in every {@code archunit_store} folder under {@code root}. */
  static long frozenLines(Path root) {
    return files(root, path -> path.getParent().endsWith("archunit_store")).stream()
        .filter(path -> !path.endsWith("stored.rules"))
        .flatMap(path -> read(path).lines())
        .filter(line -> !line.isBlank())
        .count();
  }

  /**
   * What to do when the frozen lines differ from the number written down; empty when they agree.
   */
  static Optional<String> ratchet(long frozen, long written) {
    if (frozen > written) {
      return Optional.of(
          frozen
              + " frozen violations for "
              + written
              + " written: fix the code, never freeze more");
    }
    if (frozen < written) {
      return Optional.of(
          "debt was paid: write frozenLines=" + frozen + " in archunit-coverage.properties");
    }
    return Optional.empty();
  }

  private static List<Path> files(Path root, Predicate<Path> wanted) {
    List<Path> found = new ArrayList<>();
    try {
      Files.walkFileTree(
          root,
          new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path folder, BasicFileAttributes attributes) {
              boolean skipped =
                  !folder.equals(root) && SKIPPED_FOLDERS.contains(folder.getFileName().toString());
              return skipped ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
              if (wanted.test(file)) {
                found.add(file);
              }
              return FileVisitResult.CONTINUE;
            }
          });
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return found;
  }

  private static String read(Path file) {
    try {
      return Files.readString(file);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
