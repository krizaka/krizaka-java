package com.krizaka.test.architecture;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * What the repository's modules do with the ArchUnit standard, read from the files: which module
 * with production Java has no test that calls it, and how many violations are frozen in the {@code
 * archunit_store} folders.
 */
final class ArchitectureCoverage {

  private static final Set<String> SKIPPED_FOLDERS =
      Set.of("site", "node_modules", "target", ".git", "worktrees");

  private ArchitectureCoverage() {}

  /** The modules (paths relative to {@code root}) with a Java file under {@code src/main/java}. */
  static Set<String> modulesWithProductionJava(Path root) {
    Set<String> modules = new TreeSet<>();
    try (Stream<Path> paths = Files.walk(root)) {
      paths
          .filter(path -> isUnder(root, path))
          .filter(path -> path.toString().endsWith(".java"))
          .filter(path -> path.toString().contains("/src/main/java/"))
          .forEach(path -> modules.add(moduleOf(root, path)));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return modules;
  }

  /**
   * Whether a test of the module names {@code assertStandard} or {@code StandardArchitectureTest}.
   */
  static boolean callsTheStandard(Path root, String module) {
    Path tests = root.resolve(module).resolve("src/test/java");
    if (!Files.isDirectory(tests)) {
      return false;
    }
    try (Stream<Path> paths = Files.walk(tests)) {
      return paths
          .filter(path -> path.toString().endsWith(".java"))
          .anyMatch(ArchitectureCoverage::namesTheStandard);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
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

  /** The violation lines recorded in every {@code archunit_store} folder under {@code root}. */
  static long frozenLines(Path root) {
    try (Stream<Path> paths = Files.walk(root)) {
      return paths
          .filter(path -> isUnder(root, path))
          .filter(Files::isRegularFile)
          .filter(path -> "archunit_store".equals(path.getParent().getFileName().toString()))
          .filter(path -> !"stored.rules".equals(path.getFileName().toString()))
          .mapToLong(ArchitectureCoverage::nonBlankLines)
          .sum();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static boolean isUnder(Path root, Path path) {
    for (Path part : root.relativize(path)) {
      if (SKIPPED_FOLDERS.contains(part.toString())) {
        return false;
      }
    }
    return true;
  }

  private static String moduleOf(Path root, Path javaFile) {
    String relative = root.relativize(javaFile).toString();
    return relative.substring(0, relative.indexOf("/src/main/java/"));
  }

  private static boolean namesTheStandard(Path testFile) {
    String source = read(testFile);
    return source.contains("assertStandard") || source.contains("StandardArchitectureTest");
  }

  private static long nonBlankLines(Path file) {
    return read(file).lines().filter(line -> !line.isBlank()).count();
  }

  private static String read(Path file) {
    try {
      return Files.readString(file);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
